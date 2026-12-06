package com.rescue.service;

import static com.rescue.service.RescueArchiveService.number;
import static com.rescue.service.RescueArchiveService.one;
import static com.rescue.service.RescueArchiveService.require;

import com.rescue.common.Input;
import com.rescue.common.Page;
import com.rescue.common.Problem;
import com.rescue.dto.DonationRequests.*;
import com.rescue.dto.InventoryRequests;
import com.rescue.mapper.DonationMapper;
import com.rescue.mapper.InventoryMapper;
import com.rescue.mapper.SystemMapper;
import com.rescue.security.Principal;
import com.rescue.vo.DonationViews;
import com.rescue.vo.DonationViews.Entry;
import com.rescue.vo.DonationViews.File;
import com.rescue.vo.DonationViews.History;
import com.rescue.vo.DonationViews.InboundTask;
import com.rescue.vo.DonationViews.Stats;
import com.rescue.vo.InventoryViews.Choice;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

@Service
@Transactional(isolation=Isolation.READ_COMMITTED)
public class DonationService {
    static final int PENDING=0, ACCEPTED=1, RECEIVED=2, COMPLETE=3, REJECTED=4, WITHDRAWN=5;
    static final int FUNDS=1, GOODS=2;
    static final String SUBMIT="donation:submit", OWN="donation:own:read", ADMIN="donation:admin:read",
        REVIEW="donation:review", CONFIRM="donation:confirm", PUBLISH="donation:publish",
        STATS="donation:stats", LINK="donation:inbound:create";
    private final DonationMapper db;
    private final InventoryMapper stock;
    private final SystemMapper users;
    private final InventoryService inventory;
    private final ControlledFiles files;
    private final AuditService audit;
    private final Clock clock;

    public DonationService(DonationMapper db,InventoryMapper stock,SystemMapper users,InventoryService inventory,
                           ControlledFiles files,AuditService audit,Clock inventoryClock) {
        this.db=db;
        this.stock=stock;
        this.users=users;
        this.inventory=inventory;
        this.files=files;
        this.audit=audit;
        this.clock=inventoryClock;
    }

    public long register(Principal actor,Register request,List<MultipartFile> uploads) {
        Entry old=request.previousId()==null ? null : locked(request.previousId());
        verifyLock(actor,SUBMIT,false);
        Register data=valid(request);
        if (old!=null) {
            if (old.donorId()!=actor.id() || old.kind()!=data.kind()) throw Problem.missing("原捐赠记录不存在");
            if (old.status()!=REJECTED || db.resubmitted(old.id())) throw Problem.conflict("只能重提未重提过的已驳回捐赠");
        }
        if (uploads.size()>4) throw Problem.invalid("最多上传 4 张凭证");
        try {
            one(db.insert(number("DON"),actor.id(),data));
        } catch (DuplicateKeyException issue) {
            throw Problem.conflict("捐赠编号或重提记录已存在");
        }
        long id=users.lastId();
        for (MultipartFile file:uploads) one(db.addFile(id,files.store(ControlledFiles.Area.DONATION,file)));
        event(id,actor.id(),old==null ? "REGISTER" : "RESUBMIT",null,PENDING,null,null);
        return id;
    }

    public void withdraw(Principal actor,long id) {
        Entry item=locked(id);
        verifyLock(actor,SUBMIT,false);
        owner(item,actor);
        requireState(item,PENDING);
        one(db.move(id,WITHDRAWN,null));
        event(id,actor.id(),"WITHDRAW",PENDING,WITHDRAWN,null,null);
    }

    public void review(Principal actor,long id,Review value) {
        Entry item=locked(id);
        verifyLock(actor,REVIEW,true);
        ReviewPolicy.pending(actor.id(),item.donorId(),item.status());
        String reason=ReviewPolicy.reason(value.approved(),value.reason());
        int next=value.approved() ? ACCEPTED : REJECTED;
        one(db.review(id,actor.id(),next,reason,now()));
        event(id,actor.id(),value.approved() ? "APPROVE" : "REJECT",PENDING,next,reason,null);
    }

    public void funds(Principal actor,long id,Funds value) {
        Entry item=locked(id);
        verifyLock(actor,CONFIRM,true);
        requireState(item,ACCEPTED);
        if (item.kind()!=FUNDS) throw Problem.conflict("仅资金捐赠可办理到账");
        Funds data=new Funds(money(value.amount()),received(value.receivedAt()),
                Input.text(value.note(),500,"凭证编号或到账备注"));
        one(db.funds(id,actor.id(),data,now()));
        event(id,actor.id(),"CONFIRM_FUNDS",ACCEPTED,COMPLETE,data.note(),null);
    }

    public void goods(Principal actor,long id,Goods value) {
        Entry item=locked(id);
        verifyLock(actor,CONFIRM,true);
        requireState(item,ACCEPTED);
        if (item.kind()!=GOODS) throw Problem.conflict("仅物资捐赠可办理收货");
        var material=require(stock.lockMaterial(value.materialId()),"库存物资不存在");
        if (material.status()!=1) throw Problem.conflict("请选择启用的库存物资档案");
        LocalDateTime acceptedAt=received(value.receivedAt());
        verifyDates(value.productionDate(),value.expiryDate());
        if (material.shelfLifeDays()!=null && value.expiryDate()==null) throw Problem.invalid("物资有保质期，须填写实际到期日期");
        if (value.productionDate()!=null && value.productionDate().isAfter(acceptedAt.toLocalDate())) {
            throw Problem.invalid("生产日期不能晚于实际接收日期");
        }
        Goods data=new Goods(material.id(),InventoryService.quantity(value.quantity(),false),
                Input.text(value.specification(),100,"实际物资规格"),value.productionDate(),value.expiryDate(),
                Input.text(value.storageLocation(),200,"存放位置"),acceptedAt,Input.optional(value.note(),500,"收货备注"));
        one(db.goods(id,actor.id(),data));
        event(id,actor.id(),"CONFIRM_GOODS",ACCEPTED,RECEIVED,data.note(),null);
    }

    public long createInbound(Principal actor,long id) {
        Entry item=locked(id);
        check(actor,LINK,false);
        requireState(item,RECEIVED);
        Long latest=stock.latestDonationInbound(id);
        if (latest!=null && stock.inbound(latest).status()!=2) throw Problem.conflict("该捐赠已有待审或已生效的入库单");
        InventoryRequests.Inbound data=new InventoryRequests.Inbound(item.actualMaterialId(),2,
                "捐赠接收 "+item.donationNo(),item.actualQuantity(),item.actualProductionDate(),
                item.actualExpiryDate(),item.storageLocation(),latest);
        long inbound=inventory.submitDonationInbound(actor,data,id);
        event(id,actor.id(),"REQUEST_INBOUND",RECEIVED,RECEIVED,null,inbound);
        return inbound;
    }

    public void publish(Principal actor,long id,Publication value) {
        Entry item=locked(id);
        verifyLock(actor,PUBLISH,true);
        requireState(item,COMPLETE);
        boolean publish=value.published();
        String name=publish ? (item.anonymous() ? "匿名" : publicText(value.publicName(),50,"公开名称")) : item.publicName();
        String purpose=publish ? publicText(value.purpose(),255,"公开用途") : item.publicPurpose();
        if (item.published()==publish && Objects.equals(name,item.publicName()) && Objects.equals(purpose,item.publicPurpose())) {
            throw Problem.conflict("公示状态和内容没有变化");
        }
        one(db.publish(id,publish,name,purpose));
        event(id,actor.id(),publish ? "PUBLISH" : "UNPUBLISH",COMPLETE,COMPLETE,null,null);
    }

    @Transactional(readOnly=true)
    public Page<Entry> entries(Principal actor,boolean admin,Integer kind,Integer status,String q,
                               LocalDate from,LocalDate to,Page.Request page) {
        check(actor,admin ? ADMIN : OWN,admin);
        if (kind!=null && !Set.of(FUNDS,GOODS).contains(kind)) throw Problem.invalid("捐赠类型无效");
        if (status!=null && (status<PENDING || status>WITHDRAWN)) throw Problem.invalid("捐赠状态无效");
        var range=window(from,to);
        Long owner=admin ? null : actor.id();
        String search=Input.search(q);
        return new Page<>(db.entries(owner,kind,status,search,range.from(),range.until(),page.offset(),page.size()),
                db.count(owner,kind,status,search,range.from(),range.until()),page.page(),page.size());
    }

    @Transactional(readOnly=true)
    public Entry detail(Principal actor,boolean admin,long id) {
        check(actor,admin ? ADMIN : OWN,admin);
        Entry item=require(db.entry(id),"捐赠记录不存在");
        if (!admin) owner(item,actor);
        return item;
    }

    @Transactional(readOnly=true)
    public List<History> history(Principal actor,boolean admin,long id) {
        detail(actor,admin,id);
        return db.history(id);
    }

    @Transactional(readOnly=true)
    public List<File> attachments(Principal actor,boolean admin,long id) {
        detail(actor,admin,id);
        return db.files(id);
    }

    @Transactional(readOnly=true)
    public ControlledFiles.Download download(Principal actor,boolean admin,long id) {
        var file=require(db.file(id),"凭证不存在");
        detail(actor,admin,file.donationId());
        return files.open(ControlledFiles.Area.DONATION,file.filePath(),file.fileName());
    }

    @Transactional(readOnly=true)
    public List<Choice> choices(Principal actor,String kind) {
        check(actor,SUBMIT,false);
        if (!Set.of("MATERIAL_CATEGORY","MATERIAL_UNIT").contains(kind)) throw Problem.invalid("捐赠物资字典无效");
        return stock.choices(kind);
    }

    @Transactional(readOnly=true)
    public Page<InboundTask> inboundTasks(Principal actor,Page.Request page) {
        check(actor,LINK,false);
        if (!actor.permissions().contains(InventoryService.IN_APPLY)) throw Problem.forbidden("需要库存入库申请权限");
        if (actor.roles().contains("VOLUNTEER") && !actor.roles().contains("ADMIN") && !users.hasVolunteerProfile(actor.id())) {
            throw Problem.forbidden("志愿资格无效");
        }
        if (!actor.roles().contains("VOLUNTEER") && !actor.roles().contains("ADMIN")) throw Problem.forbidden("需要站内工作资格");
        return new Page<>(db.inboundTasks(page.offset(),page.size()),db.queueCount(GOODS,RECEIVED),page.page(),page.size());
    }

    @Transactional(readOnly=true)
    public Page<DonationViews.Publication> publications(String month,Page.Request page) {
        LocalDate from=null,to=null;
        if (month!=null && !month.isBlank()) {
            try {
                YearMonth period=YearMonth.parse(month);
                from=period.atDay(1);
                to=period.atEndOfMonth();
            } catch (DateTimeParseException bad) {
                throw Problem.invalid("月份需使用 YYYY-MM 格式");
            }
        }
        var range=window(from,to);
        return new Page<>(db.publications(range.from(),range.until(),page.offset(),page.size()),
                db.publicationCount(range.from(),range.until()),page.page(),page.size());
    }

    @Transactional(readOnly=true,isolation=Isolation.REPEATABLE_READ)
    public Stats stats(Principal actor,LocalDate from,LocalDate to) {
        check(actor,STATS,true);
        var range=window(from,to);
        return new Stats(db.totals(range.from(),range.until()),db.itemTotals(range.from(),range.until()));
    }

    private Register valid(Register value) {
        if (!Set.of(FUNDS,GOODS).contains(value.kind())) throw Problem.invalid("捐赠类型无效");
        String contact=Input.text(value.contact(),100,"联系方式");
        String intent=Input.optional(value.intent(),255,"捐赠意向");
        String note=Input.optional(value.remarks(),500,"备注");
        if (value.kind()==FUNDS) {
            return new Register(FUNDS,value.anonymous(),contact,intent,note,money(value.declaredAmount()),null,
                    null,null,null,null,null,null,null,value.previousId());
        }
        if (value.categoryId()==null || value.unitId()==null
                || !stock.dictionaryItem("MATERIAL_CATEGORY",value.categoryId()) || !stock.dictionaryItem("MATERIAL_UNIT",value.unitId())) {
            throw Problem.invalid("请选择启用的物资分类及单位");
        }
        verifyDates(value.productionDate(),value.expiryDate());
        return new Register(GOODS,value.anonymous(),contact,intent,note,null,Input.text(value.materialName(),100,"物资名称"),
                value.categoryId(),InventoryService.quantity(value.declaredQuantity(),false),value.unitId(),
                Input.text(value.specification(),100,"物资规格"),value.productionDate(),value.expiryDate(),
                Input.text(value.handoff(),255,"交接方式"),value.previousId());
    }

    static BigDecimal money(BigDecimal value) {
        if (value==null || value.signum()<=0 || (long)value.precision()-value.scale()>10 || value.scale()>2) {
            throw Problem.invalid("金额须为正数，最多十位整数及两位小数");
        }
        return value.setScale(2);
    }

    private LocalDateTime received(LocalDateTime value) {
        if (value.getYear()<1000 || value.isAfter(now())) throw Problem.invalid("确认时间超出有效范围");
        return value;
    }

    private LocalDateTime now() { return LocalDateTime.now(clock); }

    private static String publicText(String value,int limit,String label) {
        String normalized=Input.text(value,limit,label);
        if (normalized.matches("(?s).*(?:@|[0-9０-９][0-9０-９ .()-]{6,}[0-9０-９]).*")) {
            throw Problem.invalid(label+"含疑似联系方式或证件号码");
        }
        return normalized;
    }

    private static void verifyDates(LocalDate from,LocalDate to) { window(from,to); }

    private record Window(LocalDateTime from, LocalDateTime until) {}
    private static Window window(LocalDate from, LocalDate to) {
        if ((from!=null && (from.getYear()<1000 || from.getYear()>9998))
                || (to!=null && (to.getYear()<1000 || to.getYear()>9998))
                || (from!=null && to!=null && from.isAfter(to))) throw Problem.invalid("日期范围无效");
        return new Window(from==null ? null : from.atStartOfDay(),to==null ? null : to.plusDays(1).atStartOfDay());
    }

    private Entry locked(long id) {
        require(db.lock(id),"捐赠记录不存在");
        return require(db.entry(id),"捐赠记录不存在");
    }

    private static void owner(Entry item,Principal actor) {
        if (item.donorId()!=actor.id()) throw Problem.missing("捐赠记录不存在");
    }

    private static void check(Principal actor,String permission,boolean admin) {
        if (!actor.permissions().contains(permission) || (admin && !actor.roles().contains("ADMIN"))) {
            throw Problem.forbidden("当前账号没有对应捐赠权限");
        }
    }

    private void verifyLock(Principal actor,String permission,boolean admin) {
        Accounts.requireUser(users.lockUser(actor.id()));
        var user=Accounts.requireUser(users.findUser(actor.id()));
        if (user.status()!=1) throw Problem.forbidden("账号已停用");
        var auth=users.authorities(actor.id());
        if ((admin && auth.stream().noneMatch(a->"ADMIN".equals(a.roleCode()))) ||
                auth.stream().noneMatch(a->permission.equals(a.permissionCode()))) throw Problem.forbidden("当前账号没有对应捐赠权限");
    }

    private static void requireState(Entry item,int status) {
        if (item.status()!=status) throw Problem.conflict("当前捐赠状态不可执行此操作");
    }

    private void event(long id,long actor,String event,Integer old,int status,String note,Long inbound) {
        one(db.addHistory(id,actor,event,old,status,note,inbound));
        audit.success(actor,"DONATION",event,"DONATION",id);
    }
}
