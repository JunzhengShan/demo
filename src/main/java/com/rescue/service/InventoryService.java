package com.rescue.service;

import static com.rescue.service.RescueArchiveService.*;

import com.rescue.common.Input;
import com.rescue.common.Page;
import com.rescue.common.Problem;
import com.rescue.dto.InventoryRequests;
import com.rescue.entity.InventoryRows.MaterialLock;
import com.rescue.mapper.DonationMapper;
import com.rescue.mapper.InventoryMapper;
import com.rescue.mapper.SystemMapper;
import com.rescue.security.Principal;
import com.rescue.vo.InventoryViews.*;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(isolation=Isolation.READ_COMMITTED)
public class InventoryService {
    static final String READ="inventory:read";
    static final String OWN="inventory:own:read";
    static final String MATERIAL="inventory:material:manage";
    static final String IN_APPLY="inventory:inbound:apply";
    static final String OUT_APPLY="inventory:outbound:apply";
    static final String IN_REVIEW="inventory:inbound:review";
    static final String OUT_REVIEW="inventory:outbound:review";
    static final String LEDGER="inventory:ledger:read";
    private static final String MODULE="INVENTORY";
    private static final int NORMAL=1, DISPOSAL=2;
    private static final BigDecimal ZERO=BigDecimal.ZERO.setScale(3);
    private static final Comparator<Batch> PICK_ORDER=Comparator
            .comparing(Batch::expiryDate,Comparator.nullsLast(Comparator.naturalOrder()))
            .thenComparing(Batch::inboundAt).thenComparingLong(Batch::id);
    private final InventoryMapper db;
    private final SystemMapper users;
    private final AuditService audit;
    private final DonationMapper donations;
    private final Clock clock;

    public InventoryService(InventoryMapper db,SystemMapper users,AuditService audit,Clock inventoryClock,DonationMapper donations) {
        this.db=db;
        this.users=users;
        this.audit=audit;
        this.donations=donations;
        this.clock=inventoryClock;
    }

    @Transactional(readOnly=true)
    public List<Choice> choices(Principal actor,String type) {
        read(actor,READ,false);
        if (!Set.of("MATERIAL_CATEGORY","MATERIAL_UNIT").contains(type)) throw Problem.invalid("物资字典类型无效");
        return db.choices(type);
    }

    @Transactional(readOnly=true)
    public List<Choice> recipients(Principal actor) {
        read(actor,OUT_APPLY,true);
        return db.recipients();
    }

    @Transactional(readOnly=true)
    public Page<Material> materials(Principal actor,String query,Long category,Integer status,Page.Request page) {
        read(actor,READ,false);
        domain(status,1);
        LocalDate day=LocalDate.now(clock);
        String search=Input.search(query);
        return new Page<>(db.materials(search,category,status,day,page.offset(),page.size()),db.materialCount(search,category,status),
                          page.page(),page.size());
    }

    @Transactional(readOnly=true)
    public Material material(Principal actor,long id) {
        read(actor,READ,false);
        return require(db.material(id,LocalDate.now(clock)),"物资不存在");
    }

    public long createMaterial(Principal actor,InventoryRequests.Material request) {
        authorize(lockAccounts(actor.id()),actor.id(),MATERIAL,true);
        one(db.addMaterial(number("MAT"),actor.id(),validMaterial(request)));
        long id=users.lastId();
        event(actor.id(),"CREATE_MATERIAL","INV_MATERIAL",id);
        return id;
    }

    public void updateMaterial(Principal actor,long id,InventoryRequests.Material request) {
        authorize(lockAccounts(actor.id()),actor.id(),MATERIAL,true);
        var before=lockMaterial(id);
        var value=validMaterial(request);
        if (before.unitId()!=value.unitId() && (db.hasHistory(id) || donations.hasReceipt(id))) throw Problem.conflict("已有单据的物资不可更换计量单位");
        one(db.updateMaterial(id,value));
        event(actor.id(),"UPDATE_MATERIAL","INV_MATERIAL",id);
    }

    @Transactional(readOnly=true)
    public Page<Batch> batches(Principal actor,Long material,String query,Boolean expired,Page.Request page) {
        read(actor,READ,false);
        LocalDate day=LocalDate.now(clock);
        String search=Input.search(query);
        return new Page<>(db.batches(material,search,expired,day,page.offset(),page.size()),db.batchCount(material,search,expired,day),
                          page.page(),page.size());
    }

    @Transactional(readOnly=true)
    public Batch batch(Principal actor,long id) {
        read(actor,READ,false);
        return require(db.batch(id,LocalDate.now(clock)),"库存批次不存在");
    }

    public long submitInbound(Principal actor,InventoryRequests.Inbound request) {
        return submitInbound(actor,request,null);
    }

    long submitDonationInbound(Principal actor,InventoryRequests.Inbound request,long donation) {
        return submitInbound(actor,request,donation);
    }

    private long submitInbound(Principal actor,InventoryRequests.Inbound request,Long donation) {
        var accounts=lockAccounts(actor.id());
        authorize(accounts,actor.id(),IN_APPLY,false);
        if (donation!=null) {
            authorize(accounts,actor.id(),DonationService.LINK,false);
            if (!accounts.get(actor.id()).admin() && !users.hasVolunteerProfile(actor.id())) {
                throw Problem.forbidden("志愿资格无效");
            }
        }
        var material=lockMaterial(request.materialId());
        requireEnabled(material);
        var data=validInbound(request,material,LocalDate.now(clock));
        if (data.previousId()!=null) {
            var old=rawInbound(data.previousId());
            if (!Objects.equals(donation,db.linkedDonation(old.id()))) {
                if (old.applicantId()!=actor.id()) throw Problem.missing("原申请不存在");
                throw Problem.conflict("关联入库单须通过捐赠交接页面重提");
            }
            retry(actor.id(),old.applicantId(),material.id(),old.materialId(),old.status(),db.inboundRetried(old.id()));
        }
        try {
            one(db.addInbound(number("IN"),actor.id(),data));
            if (donation!=null) one(db.linkDonation(users.lastId(),donation));
        } catch (DuplicateKeyException conflict) {
            throw Problem.conflict("入库申请编号或重提关联冲突");
        }
        long id=users.lastId();
        event(actor.id(),"SUBMIT_INBOUND","INV_INBOUND",id);
        return id;
    }

    public long submitOutbound(Principal actor,InventoryRequests.Outbound request) {
        long recipient=request.recipientId()==null ? actor.id() : request.recipientId();
        read(actor,OUT_APPLY,recipient!=actor.id());
        var locked=lockAccounts(actor.id(),recipient);
        authorize(locked,actor.id(),OUT_APPLY,false);
        if (recipient!=actor.id()) {
            authorize(locked,actor.id(),OUT_APPLY,true);
            requireRecipient(locked,recipient);
        }
        var material=lockMaterial(request.materialId());
        var data=validOutbound(request,material,recipient,LocalDate.now(clock));
        if (data.previousId()!=null) {
            var old=rawOutbound(data.previousId());
            retry(actor.id(),old.applicantId(),material.id(),old.materialId(),old.status(),db.outboundRetried(old.id()));
        }
        try {
            one(db.addOutbound(number("OUT"),actor.id(),data));
        } catch (DuplicateKeyException conflict) {
            throw Problem.conflict("出库申请编号或重提关联冲突");
        }
        long id=users.lastId();
        event(actor.id(),"SUBMIT_OUTBOUND","INV_OUTBOUND",id);
        return id;
    }

    public Long reviewInbound(Principal actor,long id,InventoryRequests.Review request) {
        read(actor,IN_REVIEW,true);
        var initial=rawInbound(id);
        Long donation=db.linkedDonation(id);
        if (donation!=null) {
            require(donations.lock(donation),"关联捐赠不存在");
        }
        var locked=lockAccounts(actor.id(),initial.applicantId());
        authorize(locked,actor.id(),IN_REVIEW,true);
        var material=lockMaterial(initial.materialId());
        int status=require(db.lockInbound(id),"入库单不存在");
        var item=rawInbound(id);
        ReviewPolicy.pending(actor.id(),item.applicantId(),status);
        boolean approved=request.approved();
        String reason=ReviewPolicy.reason(approved,request.reason());
        LocalDateTime now=LocalDateTime.now(clock);
        if (donation!=null && donations.entry(donation).status()!=DonationService.RECEIVED) {
            throw Problem.conflict("关联捐赠不在待正式入库状态");
        }
        if (donation!=null && approved && !locked.get(item.applicantId()).admin() && !users.hasVolunteerProfile(item.applicantId())) {
            throw Problem.conflict("原申请人志愿资格无效，请驳回单据");
        }
        Long batch=null;
        if (approved) {
            requireEnabled(material);
            requireApplicant(locked,item.applicantId(),IN_APPLY);
            validInbound(new InventoryRequests.Inbound(item.materialId(),item.sourceType(),item.sourceDescription(),item.quantity(),
                    item.productionDate(),item.expiryDate(),item.storageLocation(),item.previousId()),material,now.toLocalDate());
            if (item.batchId()!=null) throw Problem.conflict("入库单已有生效批次");
            one(db.addBatch(number("BAT"),item.id(),now));
            batch=users.lastId();
            one(db.addMovement(material.id(),batch,"INBOUND",id,item.quantity(),ZERO,item.quantity(),actor.id(),now,id,null));
        }
        one(db.reviewInbound(id,actor.id(),approved ? 1 : 2,reason,now));
        event(actor.id(),approved ? "APPROVE_INBOUND" : "REJECT_INBOUND","INV_INBOUND",id);
        if (donation!=null) {
            int next=approved ? DonationService.COMPLETE : DonationService.RECEIVED;
            if (approved) one(donations.move(donation,next,now));
            String operation=approved ? "INBOUND_COMPLETE" : "INBOUND_REJECT";
            one(donations.addHistory(donation,actor.id(),operation,DonationService.RECEIVED,next,reason,id));
            audit.success(actor.id(),"DONATION",operation,"DONATION",donation);
        }
        return batch;
    }

    public void reviewOutbound(Principal actor,long id,InventoryRequests.Review request) {
        read(actor,OUT_REVIEW,true);
        var initial=rawOutbound(id);
        var locked=lockAccounts(actor.id(),initial.applicantId(),initial.recipientId());
        authorize(locked,actor.id(),OUT_REVIEW,true);
        var material=lockMaterial(initial.materialId());
        int status=require(db.lockOutbound(id),"出库单不存在");
        var item=rawOutbound(id);
        ReviewPolicy.pending(actor.id(),item.applicantId(),status);
        boolean approved=request.approved();
        String reason=ReviewPolicy.reason(approved,request.reason());
        LocalDateTime now=LocalDateTime.now(clock);
        if (approved) {
            requireApplicant(locked,item.applicantId(),OUT_APPLY);
            requireRecipient(locked,item.recipientId());
            quantity(item.quantity(),false);
            Input.text(item.purpose(),4000,"出库用途或处置原因");
            if (db.hasAllocation(id)) throw Problem.conflict("出库单已有生效批次分配");
            if (item.outboundType()==NORMAL) requireEnabled(material);
            var sorted=db.stockCandidates(material.id(),item.targetBatchId(),now.toLocalDate(),true).stream().sorted(PICK_ORDER).toList();
            var plan=calculate(now.toLocalDate(),item.quantity(),sorted);
            if (!plan.sufficient()) throw Problem.conflict("库存不足，出库单保持待审核。当前可用 "+plan.available().toPlainString());
            for (int i=0;i<plan.allocations().size();i++) {
                var pick=plan.allocations().get(i);
                var batch=sorted.get(i);
                var before=batch.remainingQuantity();
                var after=before.subtract(pick.quantity());
                one(db.decrease(batch.id(),material.id(),pick.quantity(),before));
                one(db.addAllocation(id,batch.id(),material.id(),pick.quantity(),now));
                one(db.addMovement(material.id(),batch.id(),"OUTBOUND",id,pick.quantity().negate(),before,after,actor.id(),now,null,id));
            }
        }
        one(db.reviewOutbound(id,actor.id(),approved ? 1 : 2,reason,now));
        event(actor.id(),approved ? (item.outboundType()==DISPOSAL ? "APPROVE_EXPIRED_DISPOSAL" : "APPROVE_OUTBOUND")
                : "REJECT_OUTBOUND","INV_OUTBOUND",id);
    }

    @Transactional(readOnly=true)
    public Preview preview(Principal actor,long id,boolean mine) {
        var item=outbound(actor,id,mine);
        if (item.status()!=0) throw Problem.conflict("仅待审出库单可预览分配");
        return makePreview(item.materialId(),item.quantity(),item.outboundType(),item.targetBatchId());
    }

    @Transactional(readOnly=true)
    public Preview suggest(Principal actor,long material,BigDecimal amount,int type,Long target) {
        read(actor,OUT_APPLY,false);
        if ((type!=NORMAL && type!=DISPOSAL) || ((type==DISPOSAL)!=(target!=null))) throw Problem.invalid("出库类型与指定批次不匹配");
        return makePreview(material,quantity(amount,false),type,target);
    }

    @Transactional(readOnly=true)
    public Page<Inbound> inbounds(Principal actor,boolean mine,Integer status,Long material,String q,
                                  LocalDate since,LocalDate to,Page.Request page) {
        readDocs(actor,mine,IN_REVIEW);
        domain(status,2);
        var range=range(since,to);
        String query=Input.search(q);
        Long owner=mine ? actor.id() : null;
        return new Page<>(db.inbounds(owner,status,material,query,range.from(),range.until(),page.offset(),page.size()),
                          db.inboundCount(owner,status,material,query,range.from(),range.until()),page.page(),page.size());
    }

    @Transactional(readOnly=true)
    public Page<Outbound> outbounds(Principal actor,boolean mine,Integer status,Long material,String q,
                                    LocalDate since,LocalDate to,Integer type,Page.Request page) {
        readDocs(actor,mine,OUT_REVIEW);
        domain(status,2);
        if (type!=null && type!=NORMAL && type!=DISPOSAL) throw Problem.invalid("出库类型无效");
        var range=range(since,to);
        String query=Input.search(q);
        Long owner=mine ? actor.id() : null;
        return new Page<>(db.outbounds(owner,status,material,query,range.from(),range.until(),type,page.offset(),page.size()),
                          db.outboundCount(owner,status,material,query,range.from(),range.until(),type),page.page(),page.size());
    }

    @Transactional(readOnly=true)
    public Inbound inbound(Principal actor,long id,boolean mine) {
        readDocs(actor,mine,IN_REVIEW);
        var item=rawInbound(id);
        if (mine && item.applicantId()!=actor.id()) throw Problem.missing("入库单不存在");
        return item;
    }

    @Transactional(readOnly=true)
    public Outbound outbound(Principal actor,long id,boolean mine) {
        readDocs(actor,mine,OUT_REVIEW);
        var item=rawOutbound(id);
        if (mine && item.applicantId()!=actor.id()) throw Problem.missing("出库单不存在");
        return item;
    }

    @Transactional(readOnly=true)
    public List<Allocation> allocations(Principal actor,long id,boolean mine) {
        outbound(actor,id,mine);
        return db.allocations(id);
    }

    @Transactional(readOnly=true)
    public Page<Movement> movements(Principal actor,Long material,Long batch,String kind,String q,
                                    LocalDate since,LocalDate to,Page.Request page) {
        read(actor,LEDGER,true);
        String business=kind==null || kind.isBlank() ? null : Input.code(kind);
        if (business!=null && !Set.of("INBOUND","OUTBOUND","DISPOSAL","STOCKTAKE").contains(business)) throw Problem.invalid("流水类型无效");
        String search=Input.search(q);
        var range=range(since,to);
        return new Page<>(db.movements(material,batch,business,search,range.from(),range.until(),page.offset(),page.size()),
                          db.movementCount(material,batch,business,search,range.from(),range.until()),page.page(),page.size());
    }

    @Transactional(readOnly=true)
    public Reconciliation reconcile(Principal actor) {
        read(actor,LEDGER,true);
        return db.reconciliation();
    }

    @Transactional(readOnly=true)
    public Queue queue(Principal actor) {
        boolean reviewIn=admin(actor) && actor.permissions().contains(IN_REVIEW);
        boolean reviewOut=admin(actor) && actor.permissions().contains(OUT_REVIEW);
        if (!reviewIn && !reviewOut) throw Problem.forbidden("当前账号没有库存审核权限");
        return new Queue(reviewIn ? db.inboundCount(null,0,null,null,null,null) : 0,
                reviewOut ? db.outboundCount(null,0,null,null,null,null,null) : 0);
    }

    private Preview makePreview(long id,BigDecimal amount,int type,Long target) {
        LocalDate day=LocalDate.now(clock);
        var material=require(db.material(id,day),"物资不存在");
        if (type==NORMAL && material.status()!=1) return new Preview(day,amount,ZERO,false,List.of(),"物资已停用，正常单据暂停");
        if (type==DISPOSAL) {
            var batch=require(db.batch(target,day),"指定批次不存在");
            if (batch.materialId()!=id || !batch.expired()) throw Problem.invalid("只能处置该物资的过期批次");
        }
        return calculate(day,amount,db.stockCandidates(id,target,day,false).stream().sorted(PICK_ORDER).toList());
    }

    private static Preview calculate(LocalDate day,BigDecimal required,List<Batch> candidates) {
        BigDecimal available=candidates.stream().map(Batch::remainingQuantity).reduce(ZERO,BigDecimal::add);
        if (available.compareTo(required)<0) return new Preview(day,required,available,false,List.of(),"可用库存不足");
        var picks=new ArrayList<Pick>();
        BigDecimal left=required;
        for (Batch batch:candidates) {
            if (left.signum()==0) break;
            BigDecimal amount=left.min(batch.remainingQuantity());
            picks.add(new Pick(batch.id(),batch.batchNo(),batch.expiryDate(),amount));
            left=left.subtract(amount);
        }
        return new Preview(day,required,available,true,List.copyOf(picks),"审核时重新锁定并计算");
    }

    private InventoryRequests.Material validMaterial(InventoryRequests.Material value) {
        if (!db.dictionaryItem("MATERIAL_CATEGORY",value.categoryId()) || !db.dictionaryItem("MATERIAL_UNIT",value.unitId())) {
            throw Problem.invalid("分类或计量单位未启用，或字典类别不匹配");
        }
        return new InventoryRequests.Material(Input.text(value.name(),100,"物资名称"),value.categoryId(),value.unitId(),
            Input.text(value.specification(),100,"物资规格"),value.shelfLifeDays(),Input.text(value.storageLocation(),200,"存放位置"),
            quantity(value.safetyStock(),true),Input.optional(value.description(),4000,"物资说明"),value.status());
    }

    private static InventoryRequests.Inbound validInbound(InventoryRequests.Inbound item,MaterialLock material,LocalDate day) {
        LocalDate made=item.productionDate(), expiry=item.expiryDate();
        dates(made,expiry);
        if (made!=null && (made.isAfter(day) || (expiry!=null && expiry.isBefore(made)))) {
            throw Problem.invalid("生产日期不能在未来，到期日期不能早于生产日期");
        }
        if (material.shelfLifeDays()!=null && expiry==null) throw Problem.invalid("有保质期的物资必须填写实际到期日期");
        return new InventoryRequests.Inbound(item.materialId(),item.sourceType(),Input.text(item.sourceDescription(),255,"来源说明"),
                quantity(item.quantity(),false),made,expiry,Input.text(item.storageLocation(),200,"存放位置"),item.previousId());
    }

    private InventoryRequests.Outbound validOutbound(InventoryRequests.Outbound item,MaterialLock material,long recipient,LocalDate day) {
        BigDecimal amount=quantity(item.quantity(),false);
        if (item.outboundType()==NORMAL) {
            requireEnabled(material);
            if (item.targetBatchId()!=null) throw Problem.invalid("正常领用由审核时分配批次");
        } else {
            if (item.targetBatchId()==null) throw Problem.invalid("过期处置必须指定库存批次");
            var batch=require(db.batch(item.targetBatchId(),day),"指定批次不存在");
            if (batch.materialId()!=material.id() || !batch.expired()) throw Problem.invalid("不能处置未过期或其他物资的批次");
            if (amount.compareTo(batch.remainingQuantity())>0) throw Problem.conflict("处置数量超过批次余额");
        }
        return new InventoryRequests.Outbound(item.materialId(),amount,Input.text(item.purpose(),4000,"领用用途或处置原因"),recipient,
                item.outboundType(),item.targetBatchId(),item.previousId());
    }

    static BigDecimal quantity(BigDecimal amount,boolean allowZero) {
        if (amount==null || amount.signum()<0 || (!allowZero && amount.signum()==0)
            || (long) amount.precision()-amount.scale()>9 || amount.scale()>3) {
            throw Problem.invalid("数量须符合 DECIMAL(12,3) 且在允许范围内");
        }
        return amount.setScale(3);
    }

    private void retry(long actor,long owner,long material,long previousMaterial,int status,boolean consumed) {
        if (actor!=owner || material!=previousMaterial) throw Problem.missing("原申请不存在");
        if (status!=2 || consumed) throw Problem.conflict("仅本人尚未重提的驳回单可重新提交");
    }

    private static void requireEnabled(MaterialLock material) {
        if (material.status()!=1) throw Problem.conflict("物资已停用，可拒绝待审单或经确认重新启用");
    }

    private record Account(boolean enabled,boolean admin,boolean staff,Set<String> permissions) {}
    private Map<Long,Account> lockAccounts(long... ids) {
        var ordered=new TreeSet<Long>();
        for (long id:ids) ordered.add(id);
        var states=new HashMap<Long,Account>();
        for (long id:ordered) Accounts.requireUser(users.lockUser(id));
        for (long id:ordered) {
            var user=Accounts.requireUser(users.findUser(id));
            var roles=users.authorities(id);
            boolean isAdmin=roles.stream().anyMatch(auth->"ADMIN".equals(auth.roleCode()));
            boolean staff=isAdmin || roles.stream().anyMatch(auth->"VOLUNTEER".equals(auth.roleCode()));
            var permissions=roles.stream().map(auth->auth.permissionCode()).filter(Objects::nonNull)
                    .collect(java.util.stream.Collectors.toUnmodifiableSet());
            states.put(id,new Account(user.status()==1,isAdmin,staff,permissions));
        }
        return states;
    }

    private static void authorize(Map<Long,Account> states,long user,String permission,boolean admin) {
        Account state=states.get(user);
        if (!state.enabled() || !state.staff() || (admin && !state.admin()) || !state.permissions().contains(permission)) {
            throw Problem.forbidden("账号状态、资格或库存权限不满足操作条件");
        }
    }

    private static void requireApplicant(Map<Long,Account> states,long user,String permission) {
        Account state=states.get(user);
        if (!state.enabled() || !state.staff() || !state.permissions().contains(permission)) {
            throw Problem.conflict("原申请人已经失去提交资格，可驳回并由具备资格的人员重新申请");
        }
    }

    private static void requireRecipient(Map<Long,Account> states,long user) {
        var state=states.get(user);
        if (!state.enabled() || !state.staff()) throw Problem.conflict("请选择启用且有有效站内资格的领用人");
    }

    private static boolean admin(Principal actor) { return actor.roles().contains("ADMIN"); }
    private static void read(Principal actor,String permission,boolean adminOnly) {
        if ((!admin(actor) && !actor.roles().contains("VOLUNTEER")) || (adminOnly && !admin(actor))
                || !actor.permissions().contains(permission)) throw Problem.forbidden("没有对应的库存权限");
    }

    private static void readDocs(Principal actor,boolean mine,String reviewer) {
        if (mine) read(actor,OWN,false);
        else read(actor,actor.permissions().contains(LEDGER) ? LEDGER : reviewer,true);
    }

    private record Window(LocalDateTime from,LocalDateTime until) {}
    private static Window range(LocalDate since,LocalDate to) {
        dates(since,to);
        if (since!=null && to!=null && since.isAfter(to)) throw Problem.invalid("开始日期不能晚于结束日期");
        return new Window(since==null ? null : since.atStartOfDay(),to==null ? null : to.plusDays(1).atStartOfDay());
    }

    private static void dates(LocalDate from,LocalDate to) {
        if ((from!=null && (from.getYear()<1000 || from.getYear()>9998)) || (to!=null && (to.getYear()<1000 || to.getYear()>9998))) {
            throw Problem.invalid("日期超出数据库支持范围");
        }
    }

    private MaterialLock lockMaterial(long id) { return require(db.lockMaterial(id),"物资不存在"); }
    private Inbound rawInbound(long id) { return require(db.inbound(id),"入库单不存在"); }
    private Outbound rawOutbound(long id) { return require(db.outbound(id),"出库单不存在"); }
    private void event(long actor,String name,String resource,long id) { audit.success(actor,MODULE,name,resource,id); }
}
