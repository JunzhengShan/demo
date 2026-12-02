package com.rescue.service;

import static com.rescue.service.RescueArchiveService.*;

import com.rescue.common.Input;
import com.rescue.common.Page;
import com.rescue.common.Problem;
import com.rescue.dto.AdoptionRequests;
import com.rescue.mapper.AdoptionMapper;
import com.rescue.mapper.AnimalMapper;
import com.rescue.mapper.SystemMapper;
import com.rescue.security.Principal;
import com.rescue.vo.AdoptionViews.*;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import tools.jackson.databind.json.JsonMapper;

@Service
@Transactional(isolation=Isolation.READ_COMMITTED)
public class AdoptionService {
    public static final String APPLY="adoption:apply";
    public static final String OWN="adoption:own:read";
    public static final String WITHDRAW="adoption:withdraw";
    public static final String REVIEW="adoption:review";
    public static final String CASE="adoption:case:read";
    public static final String ASSIGN_HOME="adoption:home-visit:assign";
    public static final String DO_HOME="adoption:home-visit:execute";
    public static final String MANAGE_FOLLOW="adoption:followup:manage";
    public static final String DO_FOLLOW="adoption:followup:execute";
    public static final String RELATION="adoption:relation:manage";
    public static final String BLACKLIST="adoption:blacklist:manage";
    private static final String MODULE="ADOPTION";
    private static final ControlledFiles.Area MATERIAL=ControlledFiles.Area.ADOPTION;
    private final AdoptionMapper db;
    private final SystemMapper users;
    private final AnimalMapper animals;
    private final AuditService audit;
    private final ControlledFiles files;
    private final JsonMapper json;

    public AdoptionService(AdoptionMapper db,SystemMapper users,AnimalMapper animals,AuditService audit,ControlledFiles files,JsonMapper json) {
        this.db=db;
        this.users=users;
        this.animals=animals;
        this.audit=audit;
        this.files=files;
        this.json=json;
    }

    public void lockWrites() {
        if (db.lockWrites()==null) throw Problem.conflict("领养事务配置缺失");
    }

    public long apply(Principal actor,AdoptionRequests.Apply raw,List<MultipartFile> uploads) {
        write(actor,APPLY,false);
        String name=eligible(actor.id());
        requireAwaiting(raw.animalId());
        if (db.occupied(raw.animalId())) throw Problem.conflict("该动物已有有效领养申请");
        if (raw.previousId()!=null) {
            Application previous=owner(actor,raw.previousId());
            if (previous.animalId()!=raw.animalId() || previous.status()!=5) throw Problem.conflict("只可重新提交本人同一动物的驳回申请");
        }
        var data=new AdoptionRequests.Apply(raw.animalId(),raw.previousId(),Input.text(raw.phone(),20,"联系方式"),
            Input.text(raw.address(),500,"居住地址"),Input.text(raw.environment(),4000,"居住环境"),
            Input.text(raw.experience(),4000,"养宠经验"),Input.text(raw.reason(),4000,"领养原因"),
            Input.text(raw.commitment(),4000,"领养承诺"));
        try {
            one(db.apply(actor.id(),number("ADP"),name,data));
        } catch (DuplicateKeyException duplicate) {
            throw Problem.conflict("该动物已有有效申请，请刷新");
        }
        long id=users.lastId();
        save(actor.id(),id,null,null,null,uploads,0);
        success(actor.id(),"SUBMIT_ADOPTION","ADP_APPLICATION",id);
        return id;
    }

    public void withdraw(Principal actor,long id,AdoptionRequests.Reason request) {
        write(actor,WITHDRAW,false);
        Application application=owner(actor,id);
        lockAnimal(application.animalId());
        if (!active(application)) throw Problem.conflict("仅有效申请可以撤回");
        finish(application,6,Input.text(request.reason(),500,"撤回原因"),actor.id(),"WITHDRAW_ADOPTION");
    }

    public Long review(Principal actor,long id,int stage,AdoptionRequests.Review request,List<MultipartFile> uploads) {
        write(actor,REVIEW,true);
        Application item=application(id);
        requireAwaiting(item.animalId());
        if (item.applicantId()==actor.id()) throw Problem.forbidden("申请人不得审核本人事项");
        int expected=switch(stage) {
            case 1 -> 0;
            case 2 -> 2;
            case 3 -> 3;
            default -> throw Problem.invalid("审批节点不正确");
        };
        if (item.status()!=expected) throw Problem.conflict("当前申请不能执行该审批节点");
        var current=db.activeForAnimal(item.animalId());
        if (current==null || current.id()!=id) throw Problem.conflict("该申请已失去领养占用");
        boolean approved=request.approved();
        String memo=ReviewPolicy.reason(approved,request.reason());
        if (memo==null) memo="人工审核通过";
        var previous=db.reviews(id);
        if (stage>=2 && !passed(previous,1)) throw Problem.conflict("缺少已通过的资质初审");
        if (stage==3 && !passed(previous,2)) throw Problem.conflict("缺少已通过的家访复核");
        Home home=null;
        if (stage==2) {
            home=require(db.homeForApplication(id),"未找到对应家访任务");
            if (home.status()!=2 || home.executedBy()==null) throw Problem.conflict("家访记录尚未提交");
            if (home.executedBy()==actor.id()) throw Problem.forbidden("家访记录提交人不得复核本人记录");
        }
        if (approved) {
            eligible(item.applicantId());
            complete(item);
            if (home!=null) {
                if (blank(home.content()) || blank(home.environment()) || home.recommendation()==null || home.visitAt()==null) {
                    throw Problem.conflict("家访材料不完整");
                }
                var media=db.attachments(null,home.id(),null,null);
                if (media.isEmpty()) throw Problem.conflict("缺少家访照片");
                media.forEach(file->files.requireStored(MATERIAL,file.filePath()));
            }
        }
        if ((!approved || stage!=3) && !uploads.isEmpty()) throw Problem.invalid("仅最终审核通过可登记协议附件");
        if (home!=null) {
            one(db.homeState(home.id(),approved ? 3 : 4));
            event(home.id(),null,approved ? "APPROVE" : "REJECT",home.assignee(),home.assignee(),actor.id(),
                    approved ? "家访复核通过" : "家访复核未通过",db.home(home.id()));
        }
        one(db.addReview(id,stage,actor.id(),approved,memo,home==null ? null : home.id()));
        if (!approved) {
            finish(item,5,memo,actor.id(),"REJECT_ADOPTION_STAGE_"+stage);
            return null;
        }
        if (stage==1 || stage==2) {
            one(db.applicationState(id,item.status(),stage==1 ? 1 : 3,null));
            success(actor.id(),"APPROVE_ADOPTION_STAGE_"+stage,"ADP_APPLICATION",id);
            return null;
        }
        String agreement=Input.code(request.agreementNo());
        LocalDate date=request.agreementDate();
        if (date==null || date.isBefore(item.createdAt().toLocalDate()) || date.isAfter(LocalDate.now(ZoneId.of("Asia/Shanghai")))) {
            throw Problem.invalid("协议日期须介于申请日期和今天之间");
        }
        one(db.applicationState(id,3,4,null));
        try {
            one(db.addRelation(id,number("REL"),agreement,date,actor.id()));
        } catch (DuplicateKeyException conflict) {
            throw Problem.conflict("协议编号、该申请或该动物的领养关系已存在");
        }
        long relation=users.lastId();
        save(actor.id(),null,null,relation,null,uploads,1);
        changeAnimal(item.animalId(),1,2,memo,actor.id(),"ADP_RELATION",relation);
        success(actor.id(),"FINALIZE_ADOPTION","ADP_RELATION",relation);
        return relation;
    }

    public long assignHome(Principal actor,long application,AdoptionRequests.HomePlan request) {
        write(actor,ASSIGN_HOME,true);
        Application item=application(application);
        requireAwaiting(item.animalId());
        if (item.status()!=1) throw Problem.conflict("申请尚未进入可分配家访的状态");
        assignee(request.assignee(),item.applicantId(),DO_HOME);
        var old=db.homeForApplication(application);
        long id;
        String why=old==null ? optional(request.reason(),"首次分配") : Input.text(request.reason(),500,"重新分配原因");
        if (old==null) {
            one(db.addHome(application,actor.id(),request.assignee(),request.scheduledAt()));
            id=users.lastId();
        } else {
            one(db.assignHome(old.id(),actor.id(),request.assignee(),request.scheduledAt()));
            id=old.id();
        }
        event(id,null,old==null ? "ASSIGN" : "REASSIGN",old==null ? null : old.assignee(),request.assignee(),actor.id(),why,old);
        success(actor.id(),"ASSIGN_HOME_VISIT","ADP_HOME",id);
        return id;
    }

    public void submitHome(Principal actor,long id,AdoptionRequests.HomeResult request,List<MultipartFile> media) {
        write(actor,DO_HOME,false);
        Home task=rawHome(id);
        Application item=application(task.applicationId());
        requireAwaiting(item.animalId());
        requireAssignment(actor,task.assignee());
        if (item.applicantId()==actor.id()) throw Problem.forbidden("禁止执行本人家访");
        if (task.status()!=1 || item.status()!=1) throw Problem.conflict("当前家访任务不可提交");
        var value=new AdoptionRequests.HomeResult(request.visitAt(),Input.text(request.content(),4000,"家访记录"),
                Input.text(request.environment(),4000,"居住环境及照护条件"),request.recommendation());
        var attachments=save(actor.id(),null,id,null,null,media,1);
        one(db.submitHome(id,actor.id(),value));
        one(db.applicationState(item.id(),1,2,null));
        event(id,null,"SUBMIT",task.assignee(),task.assignee(),actor.id(),"提交家访材料",
                Map.of("record",db.home(id),"attachmentIds",attachments));
        success(actor.id(),"SUBMIT_HOME_VISIT","ADP_HOME",id);
    }

    public long planFollow(Principal actor,long relationId,AdoptionRequests.FollowPlan request) {
        write(actor,MANAGE_FOLLOW,true);
        Relation relation=activeRelation(relationId);
        assignee(request.assignee(),relation.adopterId(),DO_FOLLOW);
        followDate(request.plannedDate(),relation);
        one(db.addFollow(relationId,actor.id(),request.assignee(),request.plannedDate()));
        long id=users.lastId();
        event(null,id,"ASSIGN",null,request.assignee(),actor.id(),optional(request.reason(),"首次分配"),null);
        success(actor.id(),"PLAN_ADOPTION_FOLLOWUP","ADP_FOLLOWUP",id);
        return id;
    }

    public void assignFollow(Principal actor,long id,AdoptionRequests.FollowPlan request) {
        write(actor,MANAGE_FOLLOW,true);
        Follow old=rawFollow(id);
        Relation relation=activeRelation(old.relationId());
        assignee(request.assignee(),relation.adopterId(),DO_FOLLOW);
        followDate(request.plannedDate(),relation);
        String reason=Input.text(request.reason(),500,"重新分配原因");
        one(db.assignFollow(id,actor.id(),request.assignee(),request.plannedDate()));
        event(null,id,"REASSIGN",old.assignee(),request.assignee(),actor.id(),reason,old);
        success(actor.id(),"REASSIGN_FOLLOWUP","ADP_FOLLOWUP",id);
    }

    public void submitFollow(Principal actor,long id,AdoptionRequests.FollowResult request,List<MultipartFile> media) {
        write(actor,DO_FOLLOW,false);
        Follow task=rawFollow(id);
        Relation relation=activeRelation(task.relationId());
        requireAssignment(actor,task.assignee());
        if (relation.adopterId()==actor.id()) throw Problem.forbidden("禁止执行本人回访");
        if (task.status()!=1 && task.status()!=4) throw Problem.conflict("当前回访任务不可提交");
        followDate(request.actualDate(),relation);
        String defect=request.abnormal() ? Input.text(request.abnormalDescription(),4000,"异常说明") : null;
        var item=new AdoptionRequests.FollowResult(request.actualDate(),Input.text(request.condition(),4000,"生活与健康"),
                Input.text(request.content(),4000,"回访内容"),request.abnormal(),defect);
        var attachments=save(actor.id(),null,null,null,id,media,0);
        one(db.submitFollow(id,actor.id(),item));
        event(null,id,"SUBMIT",task.assignee(),task.assignee(),actor.id(),"提交回访记录",
                Map.of("record",db.follow(id),"attachmentIds",attachments));
        success(actor.id(),"SUBMIT_FOLLOWUP","ADP_FOLLOWUP",id);
    }

    public void reviewFollow(Principal actor,long id,AdoptionRequests.Review request) {
        write(actor,MANAGE_FOLLOW,true);
        Follow task=rawFollow(id);
        Relation relation=activeRelation(task.relationId());
        if (task.status()!=2 || task.executedBy()==null) throw Problem.conflict("回访记录尚未提交或已经审核");
        if (actor.id()==task.executedBy() || actor.id()==relation.adopterId()) throw Problem.forbidden("不得审核本人事项");
        boolean passed=request.approved();
        if (passed && (blank(task.content()) || blank(task.condition()) || task.actualDate()==null
                || (task.abnormal() && blank(task.abnormalDescription())))) throw Problem.conflict("回访材料不完整");
        if (passed) db.attachments(null,null,null,id).forEach(file->files.requireStored(MATERIAL,file.filePath()));
        String reason=ReviewPolicy.reason(passed,request.reason());
        if (reason==null) reason="人工审核通过";
        one(db.reviewFollow(id,actor.id(),passed ? 3 : 4,reason));
        event(null,id,passed ? "APPROVE" : "REQUEST_CHANGES",task.assignee(),task.assignee(),actor.id(),reason,db.follow(id));
        success(actor.id(),passed ? "APPROVE_FOLLOWUP" : "RETURN_FOLLOWUP","ADP_FOLLOWUP",id);
    }

    public long block(Principal actor,AdoptionRequests.Block request) {
        write(actor,BLACKLIST,true);
        long user=request.userId();
        Accounts.requireUser(users.lockUser(user));
        if (users.hasAdoptionBlacklist(user)) throw Problem.conflict("该账号已存在生效的领养限制");
        one(db.addBlock(user,actor.id(),Input.text(request.reason(),500,"限制原因")));
        long id=users.lastId();
        for (Application item:db.activeForUser(user)) {
            lockAnimal(item.animalId());
            finish(item,7,"领养资格受限，当前申请已终止",actor.id(),"TERMINATE_BLACKLIST_ADOPTION");
        }
        success(actor.id(),"ADD_ADOPTION_BLACKLIST","ADP_BLACKLIST",id);
        return id;
    }

    public void unblock(Principal actor,long id,AdoptionRequests.Reason request) {
        write(actor,BLACKLIST,true);
        one(db.removeBlock(id,actor.id(),Input.text(request.reason(),500,"解除原因")));
        success(actor.id(),"REMOVE_ADOPTION_BLACKLIST","ADP_BLACKLIST",id);
    }

    public void giveBack(Principal actor,long id,AdoptionRequests.Reason request) {
        write(actor,RELATION,true);
        Relation relation=activeRelation(id);
        String reason=Input.text(request.reason(),500,"退养原因");
        closeRelation(relation,2,reason,actor.id());
        changeAnimal(relation.animalId(),2,0,reason,actor.id(),"ADP_RELATION",id);
        success(actor.id(),"RETURN_ADOPTED_ANIMAL","ADP_RELATION",id);
    }

    public void incident(Principal actor,long animal,AdoptionRequests.Incident request) {
        write(actor,MANAGE,true);
        int current=lockAnimal(animal), next=request.status();
        if (!((current==1 && next==0) || (current!=3 && next==3))) {
            throw Problem.conflict("此处仅处理待领养患病或存活动物离世");
        }
        String reason=Input.text(request.reason(),500,"事件原因");
        var application=db.activeForAnimal(animal);
        if (application!=null) finish(application,7,next==3 ? "动物离世，申请终止" : "动物转回救治，申请终止",actor.id(),"TERMINATE_ANIMAL_INCIDENT");
        var relation=db.activeRelation(animal);
        if (relation!=null) {
            if (next!=3) throw Problem.conflict("有效领养关系的恢复救治须通过退养");
            closeRelation(relation,3,reason,actor.id());
        }
        // Also close unfinished tasks attached to any previously completed parent for this animal.
        animalsCancelTasks(animal);
        changeAnimal(animal,current,next,reason,actor.id(),"ANI_ANIMAL",animal);
        success(actor.id(),"ADOPTION_ANIMAL_INCIDENT","ANI_ANIMAL",animal);
    }

    public void detachCancelledVolunteer(long actor,long user) {
        for (Home task:db.assignedHomes(user)) {
            one(db.detachHome(task.id()));
            event(task.id(),null,"QUALIFICATION_REVOKED",user,null,actor,"志愿资格取消",task);
        }
        for (Follow task:db.assignedFollows(user)) {
            one(db.detachFollow(task.id()));
            event(null,task.id(),"QUALIFICATION_REVOKED",user,null,actor,"志愿资格取消",task);
        }
    }

    @Transactional(readOnly=true)
    public Page<ApplicationSummary> applications(Principal actor,boolean management,Integer state,boolean unassigned,Page.Request page) {
        if (management) authorize(actor,CASE,true); else authorize(actor,OWN,false);
        domain(state,7);
        Long owner=management ? null : actor.id();
        if (unassigned && !management) throw Problem.forbidden("此筛选仅供家访管理使用");
        if (unassigned) authorize(actor,ASSIGN_HOME,true);
        return page(db.applications(owner,state,unassigned,page.offset(),page.size()),db.applicationCount(owner,state,unassigned),page);
    }

    public Application visibleApplication(Principal actor,long id,boolean management) {
        if (management) {
            authorize(actor,CASE,true);
            return application(id);
        }
        authorize(actor,OWN,false);
        return owner(actor,id);
    }

    public List<Review> reviews(Principal actor,long id,boolean management) {
        visibleApplication(actor,id,management);
        return db.reviews(id);
    }

    @Transactional(readOnly=true)
    public Page<Relation> relations(Principal actor,boolean management,Page.Request page) {
        if (management) authorize(actor,RELATION,true); else authorize(actor,OWN,false);
        Long owner=management ? null : actor.id();
        return page(db.relations(owner,page.offset(),page.size()),db.relationCount(owner),page);
    }

    public Relation visibleRelation(Principal actor,long id,boolean management) {
        if (management) authorize(actor,RELATION,true); else authorize(actor,OWN,false);
        var relation=require(db.relation(id),"领养关系不存在");
        if (!management && relation.adopterId()!=actor.id()) throw Problem.missing("领养关系不存在");
        return relation;
    }

    @Transactional(readOnly=true)
    public Page<Home> homes(Principal actor,boolean manager,Long application,String queue,Page.Request page) {
        requireTaskAuthority(actor,true,manager);
        Long user=manager ? null : actor.id();
        if ("reassign".equals(queue)) authorize(actor,ASSIGN_HOME,true);
        return page(db.homes(user,application,queue,page.offset(),page.size()),db.homeCount(user,application,queue),page);
    }

    @Transactional(readOnly=true)
    public Page<Follow> followups(Principal actor,boolean manager,Long relation,String queue,Page.Request page) {
        requireTaskAuthority(actor,false,manager);
        Long user=manager ? null : actor.id();
        if (!manager && ("reassign".equals(queue) || "review".equals(queue))) throw Problem.forbidden("此筛选仅供回访管理使用");
        return page(db.follows(user,relation,queue,page.offset(),page.size()),db.followCount(user,relation,queue),page);
    }

    public Home visibleHome(Principal actor,long id,boolean manager) {
        requireTaskAuthority(actor,true,manager);
        Home home=rawHome(id);
        if (!manager) requireAssignment(actor,home.assignee());
        return home;
    }

    public Follow visibleFollow(Principal actor,long id,boolean manager) {
        requireTaskAuthority(actor,false,manager);
        Follow followup=rawFollow(id);
        if (!manager) requireAssignment(actor,followup.assignee());
        return followup;
    }

    public List<Event> taskHistory(Principal actor,boolean home,long id,boolean manager) {
        if (home) visibleHome(actor,id,manager); else visibleFollow(actor,id,manager);
        var history=db.events(home ? id : null,home ? null : id);
        if (manager) return history;
        return history.stream().filter(item -> item.operatorId()==actor.id()
                || (Objects.equals(item.previousAssigneeId(),actor.id())
                    && List.of("APPROVE","REJECT","REQUEST_CHANGES").contains(item.eventCode())))
                .map(item -> new Event(item.id(),item.eventCode(),null,null,actor.id(),item.reason(),item.snapshot(),item.occurredAt()))
                .toList();
    }

    public List<Candidate> candidates(Principal actor,boolean home) {
        authorize(actor,home ? ASSIGN_HOME : MANAGE_FOLLOW,true);
        return db.candidates(home ? DO_HOME : DO_FOLLOW);
    }

    @Transactional(readOnly=true)
    public Page<Block> blacklist(Principal actor,Page.Request page) {
        authorize(actor,BLACKLIST,true);
        return page(db.blocks(page.offset(),page.size()),db.blockCount(),page);
    }

    public List<Attachment> attachmentList(Principal actor,String kind,long id,boolean manager) {
        List<File> list=switch(kind) {
            case "application" -> { visibleApplication(actor,id,manager); yield db.attachments(id,null,null,null); }
            case "relation" -> { visibleRelation(actor,id,manager); yield db.attachments(null,null,id,null); }
            case "home" -> { visibleHome(actor,id,manager); yield db.attachments(null,id,null,null); }
            case "followup" -> { visibleFollow(actor,id,manager); yield db.attachments(null,null,null,id); }
            default -> throw Problem.missing("附件不存在");
        };
        boolean ownTask=!manager && (kind.equals("home") || kind.equals("followup"));
        return list.stream().filter(file -> !ownTask || file.uploadedBy()==actor.id())
                .map(file -> new Attachment(file.id(),file.fileName(),file.fileSize())).toList();
    }

    public ControlledFiles.Download download(Principal actor,long id,boolean manager) {
        File item=require(db.file(id),"附件不存在");
        if (item.applicationId()!=null) visibleApplication(actor,item.applicationId(),manager);
        if (item.relationId()!=null) visibleRelation(actor,item.relationId(),manager);
        if (item.homeVisitId()!=null) visibleHome(actor,item.homeVisitId(),manager);
        if (item.followupId()!=null) visibleFollow(actor,item.followupId(),manager);
        if (!manager && (item.homeVisitId()!=null || item.followupId()!=null) && item.uploadedBy()!=actor.id()) {
            throw Problem.missing("附件不存在");
        }
        return files.open(MATERIAL,item.filePath(),item.fileName());
    }

    private void animalsCancelTasks(long animal) {
        db.cancelAnimalHomes(animal);
        db.cancelAnimalFollows(animal);
    }

    private Integer lockAnimal(long id) {
        return require(animals.lockArchive(id),"动物档案不存在").status();
    }

    private void requireAwaiting(long id) {
        if (lockAnimal(id)!=1 || db.hasRelation(id)) throw Problem.conflict("该动物当前无法接受领养操作");
    }

    private Relation activeRelation(long id) {
        var item=require(db.relation(id),"领养关系不存在");
        if (lockAnimal(item.animalId())!=2 || item.status()!=1) throw Problem.conflict("当前领养关系无效");
        return item;
    }

    private void changeAnimal(long id,int from,int to,String reason,long actor,String kind,long target) {
        one(animals.changeStatus(id,from,to));
        one(db.animalHistory(id,from,to,reason,actor,kind,target));
    }

    private void finish(Application item,int status,String reason,long actor,String operation) {
        one(db.applicationState(item.id(),item.status(),status,reason));
        db.cancelHomes(item.id());
        success(actor,operation,"ADP_APPLICATION",item.id());
    }

    private void closeRelation(Relation item,int status,String reason,long actor) {
        one(db.endRelation(item.id(),status,reason));
        db.cancelFollows(item.id());
        success(actor,"CLOSE_ADOPTION_RELATION","ADP_RELATION",item.id());
    }

    private Application application(long id) { return require(db.application(id),"领养申请不存在"); }
    private Home rawHome(long id) { return require(db.home(id),"家访任务不存在"); }
    private Follow rawFollow(long id) { return require(db.follow(id),"回访任务不存在"); }
    private Application owner(Principal actor,long id) {
        Application item=application(id);
        if (item.applicantId()!=actor.id()) throw Problem.missing("领养申请不存在");
        return item;
    }

    private List<Long> save(long actor,Long application,Long home,Long relation,Long follow,List<MultipartFile> uploads,int min) {
        checkFiles(uploads,min,4);
        var ids=new ArrayList<Long>();
        for (var upload:uploads) {
            var stored=files.store(MATERIAL,upload);
            one(db.attach(application,home,relation,follow,stored.name(),stored.key(),stored.contentType(),stored.size(),actor));
            ids.add(users.lastId());
        }
        return List.copyOf(ids);
    }

    private void write(Principal actor,String permission,boolean admin) {
        lockWrites();
        var account=Accounts.requireUser(users.lockUser(actor.id()));
        var authorities=users.authorities(actor.id());
        if (account.status()!=1 || authorities.stream().noneMatch(row -> permission.equals(row.permissionCode())
                && (!admin || row.roleCode().equals("ADMIN")))) {
            throw Problem.forbidden("当前权限或账号状态不满足操作条件");
        }
    }

    private String eligible(long user) {
        var account=Accounts.requireUser(users.lockUser(user));
        String name=db.identityName(user);
        if (account.status()!=1 || blank(name) || users.hasAdoptionBlacklist(user)
                || users.authorities(user).stream().noneMatch(row->APPLY.equals(row.permissionCode()))) {
            throw Problem.forbidden("领养资格不满足，须核对账号、实名或领养限制");
        }
        return name;
    }

    private void assignee(long user,long prohibited,String permission) {
        if (user==prohibited) throw Problem.forbidden("申请人或领养人不得执行本人任务");
        var account=Accounts.requireUser(users.lockUser(user));
        if (account.status()!=1 || users.authorities(user).stream().noneMatch(auth -> permission.equals(auth.permissionCode())
               && (auth.roleCode().equals("ADMIN") || auth.roleCode().equals("VOLUNTEER")))) {
            throw Problem.conflict("执行人没有有效资格或任务执行权限");
        }
    }

    private void requireTaskAuthority(Principal actor,boolean home,boolean manager) {
        if (manager && home && actor.roles().contains("ADMIN") && actor.permissions().contains(REVIEW)) return;
        authorize(actor,home ? (manager ? ASSIGN_HOME : DO_HOME) : (manager ? MANAGE_FOLLOW : DO_FOLLOW),manager);
    }

    private static void authorize(Principal actor,String permission,boolean admin) {
        if (!actor.permissions().contains(permission) || (admin && !actor.roles().contains("ADMIN"))) {
            throw Problem.forbidden("当前账号无权访问此项领养业务");
        }
    }

    private static void requireAssignment(Principal actor,Long assigned) {
        if (!Long.valueOf(actor.id()).equals(assigned)) throw Problem.missing("任务不存在或未分配给本人");
    }

    private static void complete(Application item) {
        if (blank(item.realName()) || blank(item.phone()) || blank(item.address()) || blank(item.environment())
                || blank(item.experience()) || blank(item.reason()) || blank(item.commitment())) {
            throw Problem.conflict("领养申请资料不完整");
        }
    }

    private void event(Long home,Long follow,String kind,Long old,Long next,long actor,String reason,Object snapshot) {
        one(db.event(home,follow,kind,old,next,actor,reason,snapshot==null ? null : json.writeValueAsString(snapshot)));
    }

    private void success(long actor,String event,String resource,long id) { audit.success(actor,MODULE,event,resource,id); }
    private static boolean active(Application application) { return application.status()<=3; }
    private static boolean passed(List<Review> rows,int stage) { return rows.stream().anyMatch(row->row.stage()==stage && row.result()==1); }
    private static boolean blank(String text) { return text==null || text.isBlank(); }
    private static String optional(String raw,String fallback) {
        String value=Input.optional(raw,500,"分配原因");
        return value==null ? fallback : value;
    }
    private static void followDate(LocalDate date,Relation relation) {
        if (date.isBefore(relation.adoptedAt().toLocalDate())) throw Problem.invalid("回访日期不得早于领养日期");
    }
    private static <T> Page<T> page(List<T> items,long total,Page.Request request) {
        return new Page<>(items,total,request.page(),request.size());
    }
}

