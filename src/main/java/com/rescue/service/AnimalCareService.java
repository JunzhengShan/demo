package com.rescue.service;

import static com.rescue.service.RescueArchiveService.*;

import com.rescue.common.Input;
import com.rescue.common.Page;
import com.rescue.common.Problem;
import com.rescue.dto.AnimalRequests;
import com.rescue.mapper.AnimalMapper;
import com.rescue.mapper.SystemMapper;
import com.rescue.security.Principal;
import com.rescue.vo.AnimalViews;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

@Service
public class AnimalCareService {
    private static final String MEDICAL_SUBMIT="animal:medical:submit";
    private static final String MEDICAL_REVIEW="animal:medical:review";
    private static final String CARE="animal:care:create";
    private static final ControlledFiles.Area MEDICAL=ControlledFiles.Area.MEDICAL;
    private final AnimalMapper db;
    private final SystemMapper system;
    private final AnimalAccess access;
    private final ControlledFiles files;
    private final AuditService audit;

    public AnimalCareService(AnimalMapper db,SystemMapper system,AnimalAccess access,ControlledFiles files,AuditService audit) {
        this.db=db;
        this.system=system;
        this.access=access;
        this.files=files;
        this.audit=audit;
    }

    @Transactional(isolation=Isolation.READ_COMMITTED)
    public long submit(Principal actor,AnimalRequests.Medical request,List<MultipartFile> attachments) {
        access.write(actor,MEDICAL_SUBMIT,false);
        var item=validated(request);
        require(db.lockArchive(item.animalId()),"动物档案不存在");
        checkFiles(attachments,0,4);
        if (item.previousId()!=null) {
            var parent=require(db.medical(item.previousId()),"医疗记录不存在");
            if (parent.submittedBy()!=actor.id() || parent.animalId()!=item.animalId()) throw Problem.missing("医疗记录不存在");
            if (db.lockMedical(parent.id())!=2 || db.medicalRetried(parent.id())) {
                throw Problem.conflict("仅未重提的驳回记录可以关联重提");
            }
        }
        one(db.addMedical(number("MED"),actor.id(),item));
        long id=system.lastId();
        for (var attachment:attachments) {
            var file=files.store(MEDICAL,attachment);
            one(db.addAttachment(id,file.key(),file.name(),file.contentType(),file.size(),actor.id()));
        }
        audit.success(actor.id(),"ANIMAL","SUBMIT_MEDICAL","ANI_MEDICAL",id);
        return id;
    }

    @Transactional(isolation=Isolation.READ_COMMITTED)
    public AnimalViews.Medical review(Principal actor,long id,AnimalRequests.Review request) {
        access.write(actor,MEDICAL_REVIEW,true);
        int status=require(db.lockMedical(id),"医疗记录不存在");
        var item=require(db.medical(id),"医疗记录不存在");
        ReviewPolicy.pending(actor.id(),item.submittedBy(),status);
        boolean approved=request.approved();
        String reason=ReviewPolicy.reason(approved,request.reason());
        if (approved) {
            try {
                validated(new AnimalRequests.Medical(item.animalId(),item.medicalType(),item.vaccineTypeId(),item.medicalTime(),
                        item.medicalTitle(),item.medicalDescription(),item.hospitalName(),item.treatmentResult(),item.nextDueDate(),
                        item.previousId()));
            } catch (Problem incomplete) {
                throw Problem.conflict("医疗资料或字典不完整，须补充后重新提交");
            }
            db.medicalFiles(id).forEach(file -> files.requireStored(MEDICAL,file.filePath()));
        }
        one(db.reviewMedical(id,approved ? 1 : 2,actor.id(),reason));
        audit.success(actor.id(),"ANIMAL",approved ? "APPROVE_MEDICAL" : "REJECT_MEDICAL","ANI_MEDICAL",id);
        return db.medical(id);
    }

    @Transactional(readOnly=true)
    public Page<AnimalViews.Medical> records(Principal actor,boolean mine,Integer status,Page.Request page) {
        access.read(actor,mine ? MEDICAL_SUBMIT : MEDICAL_REVIEW);
        if (!mine && !access.reviews(actor,MEDICAL_REVIEW)) throw Problem.forbidden("仅审核人可查看全部医疗提交");
        domain(status,2);
        Long owner=mine ? actor.id() : null;
        return new Page<>(db.medicalList(owner,status,page.offset(),page.size()),db.medicalCount(owner,status),page.page(),page.size());
    }

    public AnimalViews.Medical medical(Principal actor,long id) {
        access.requireStaff(actor);
        var item=require(db.medical(id),"医疗记录不存在");
        requireMedicalOwner(actor,item.submittedBy());
        return item;
    }

    public List<AnimalViews.Attachment> attachments(Principal actor,long id) {
        medical(actor,id);
        return db.attachments(id);
    }

    public ControlledFiles.Download attachment(Principal actor,long id) {
        access.requireStaff(actor);
        var file=require(db.medicalFile(id),"医疗附件不存在");
        requireMedicalOwner(actor,file.submittedBy());
        return files.open(MEDICAL,file.filePath(),file.fileName());
    }

    @Transactional(readOnly=true)
    public Page<AnimalViews.MedicalSummary> approved(Principal actor,long animal,Page.Request page) {
        access.read(actor,INTERNAL);
        require(db.archive(animal),"动物档案不存在");
        return new Page<>(db.approvedMedical(animal,page.offset(),page.size()),db.approvedMedicalCount(animal),page.page(),page.size());
    }

    @Transactional(isolation=Isolation.READ_COMMITTED)
    public long createCare(Principal actor,AnimalRequests.Care request) {
        access.write(actor,CARE,false);
        require(db.lockArchive(request.animalId()),"动物档案不存在");
        String abnormal=request.abnormal() ? Input.text(request.abnormalDescription(),4000,"异常描述") : null;
        var item=new AnimalRequests.Care(request.animalId(),request.careTime(),Input.optional(request.feedingStatus(),100,"饮食"),
                Input.optional(request.mentalStatus(),100,"精神状态"),Input.optional(request.healthObservation(),4000,"健康观察"),
                Input.text(request.careContent(),4000,"养护内容"),request.abnormal(),abnormal);
        one(db.addCare(actor.id(),item));
        long id=system.lastId();
        audit.success(actor.id(),"ANIMAL",item.abnormal() ? "REPORT_ANIMAL_ABNORMALITY" : "ADD_ANIMAL_CARE","ANI_CARE",id);
        return id;
    }

    @Transactional(readOnly=true)
    public Page<AnimalViews.Care> care(Principal actor,Long animal,Boolean abnormal,Page.Request page) {
        boolean manager=access.reviews(actor,MANAGE);
        access.read(actor,manager ? MANAGE : CARE);
        Long owner=manager ? null : actor.id();
        return new Page<>(db.careList(owner,animal,abnormal,page.offset(),page.size()),
                db.careCount(owner,animal,abnormal),page.page(),page.size());
    }

    private void requireMedicalOwner(Principal actor,long owner) {
        if (!access.reviews(actor,MEDICAL_REVIEW) && (owner!=actor.id() || !actor.permissions().contains(MEDICAL_SUBMIT))) {
            throw Problem.missing("医疗资料不存在");
        }
    }

    private AnimalRequests.Medical validated(AnimalRequests.Medical item) {
        String type=Input.code(item.medicalType());
        if (!db.dictionaryCode("MEDICAL_TYPE",type)) throw Problem.invalid("医疗类别无效");
        if (item.vaccineTypeId()!=null && (!type.equals("VACCINE") || !db.dictionaryId("VACCINE_TYPE",item.vaccineTypeId()))) {
            throw Problem.invalid("仅疫苗接种可选择启用的疫苗类型");
        }
        if (item.medicalTime()==null) throw Problem.invalid("缺少医疗时间");
        if (item.nextDueDate()!=null && item.nextDueDate().isBefore(item.medicalTime().toLocalDate())) {
            throw Problem.invalid("下次到期日期不能早于医疗日期");
        }
        return new AnimalRequests.Medical(item.animalId(),type,item.vaccineTypeId(),item.medicalTime(),
                Input.text(item.medicalTitle(),100,"事项名称"),Input.text(item.medicalDescription(),4000,"治疗描述"),
                Input.optional(item.hospitalName(),100,"医疗机构"),Input.optional(item.treatmentResult(),4000,"治疗结果"),
                item.nextDueDate(),item.previousId());
    }
}

