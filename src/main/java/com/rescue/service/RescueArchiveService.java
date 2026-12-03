package com.rescue.service;

import com.rescue.common.Input;
import com.rescue.common.Page;
import com.rescue.common.Problem;
import com.rescue.dto.AnimalRequests;
import com.rescue.entity.AnimalRows;
import com.rescue.mapper.AnimalMapper;
import com.rescue.mapper.SystemMapper;
import com.rescue.security.Principal;
import com.rescue.vo.AnimalViews;
import java.util.List;
import java.time.LocalDate;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

@Service
public class RescueArchiveService {
    public static final String SUBMIT = "animal:rescue:submit";
    public static final String REVIEW = "animal:rescue:review";
    public static final String INTERNAL = "animal:internal:read";
    public static final String MANAGE = "animal:archive:manage";
    private static final ControlledFiles.Area PHOTO = ControlledFiles.Area.PHOTO;
    private final AnimalMapper db;
    private final SystemMapper system;
    private final AnimalAccess access;
    private final ControlledFiles files;
    private final AuditService audit;

    public RescueArchiveService(AnimalMapper db,SystemMapper system,AnimalAccess access,ControlledFiles files,AuditService audit) {
        this.db=db;
        this.system=system;
        this.access=access;
        this.files=files;
        this.audit=audit;
    }

    public List<AnimalViews.Choice> choices(String type) {
        if (!List.of("ANIMAL_SPECIES","ANIMAL_BREED","VACCINE_TYPE").contains(type)) throw Problem.invalid("动物字典类型无效");
        return db.choices(type);
    }

    @Transactional(isolation=Isolation.READ_COMMITTED)
    public long submit(Principal actor,AnimalRequests.Rescue request,List<MultipartFile> pictures) {
        access.write(actor,SUBMIT,false);
        checkFiles(pictures,1,6);
        var details = validated(request.details());
        Long previous = request.previousId();
        if (previous != null) {
            var parent = require(db.rescue(previous),"救助申请不存在");
            if (parent.applicantId() != actor.id()) throw Problem.missing("救助申请不存在");
            if (db.lockRescue(previous) != 2 || db.rescueRetried(previous)) {
                throw Problem.conflict("仅未重提的驳回申请可以关联重提");
            }
        }
        db.addRescue(number("RES"),actor.id(),details,previous);
        long id=system.lastId();
        savePhotos(actor.id(),id,null,pictures,0);
        audit.success(actor.id(),"ANIMAL","SUBMIT_RESCUE","ANI_RESCUE",id);
        return id;
    }

    @Transactional(isolation=Isolation.READ_COMMITTED)
    public AnimalViews.Rescue review(Principal actor,long id,AnimalRequests.Review request) {
        access.write(actor,REVIEW,true);
        int state = require(db.lockRescue(id),"救助申请不存在");
        var item = require(db.rescue(id),"救助申请不存在");
        ReviewPolicy.pending(actor.id(),item.applicantId(),state);
        boolean approved=request.approved();
        String reason=ReviewPolicy.reason(approved,request.reason());
        List<AnimalRows.PhotoFile> photos = approved ? db.rescueFiles(id) : List.of();
        if (approved) {
            if (photos.isEmpty()) throw Problem.conflict("缺少救助照片，须补充后再审核");
            try {
                validated(new AnimalRequests.Details(item.animalName(),item.speciesId(),item.breedId(),item.gender(),
                        item.estimatedAgeMonths(),item.rescueTime(),item.rescueLocation(),item.healthDescription(),item.personality()));
            } catch (Problem invalid) {
                throw Problem.conflict("建档资料或字典不完整，须补充后重新提交");
            }
            photos.forEach(photo -> files.requireStored(PHOTO,photo.filePath()));
        }
        one(db.reviewRescue(id,approved ? 1 : 2,actor.id(),reason));
        if (approved) {
            one(db.addArchive(number("ANI"),id,actor.id()));
            long animal=system.lastId();
            if (db.attachRescuePhotos(id,animal) != photos.size()) throw Problem.conflict("照片关系变更，请重新核对");
            one(db.setPhoto(photos.get(0).id(),animal,0,true,false));
            one(db.addHistory(animal,null,0,"救助建档审核通过",actor.id(),id));
            audit.success(actor.id(),"ANIMAL","CREATE_ANIMAL_ARCHIVE","ANI_ANIMAL",animal);
        }
        audit.success(actor.id(),"ANIMAL",approved ? "APPROVE_RESCUE" : "REJECT_RESCUE","ANI_RESCUE",id);
        return db.rescue(id);
    }

    @Transactional(readOnly=true)
    public Page<AnimalViews.Rescue> rescues(Principal actor,boolean mine,Integer status,Page.Request page) {
        access.read(actor,mine ? SUBMIT : REVIEW);
        if (!mine && !access.reviews(actor,REVIEW)) throw Problem.forbidden("仅审核人可查看全部申请");
        Long owner=mine ? actor.id() : null;
        domain(status,2);
        return new Page<>(db.rescues(owner,status,page.offset(),page.size()),db.rescueCount(owner,status),page.page(),page.size());
    }

    public AnimalViews.Rescue rescue(Principal actor,long id) {
        access.requireStaff(actor);
        var item=require(db.rescue(id),"救助申请不存在");
        if (!access.reviews(actor,REVIEW) && (item.applicantId() != actor.id() || !actor.permissions().contains(SUBMIT))) {
            throw Problem.missing("救助申请不存在");
        }
        return item;
    }

    public List<AnimalViews.Photo> rescuePhotos(Principal actor,long id) {
        rescue(actor,id);
        return db.photos(id,null,false);
    }

    @Transactional(readOnly=true)
    public Page<AnimalViews.Archive> archives(Principal actor,String search,Long species,Long breed,Integer status,LocalDate rescueFrom,LocalDate rescueTo,Page.Request page) {
        access.read(actor,INTERNAL);
        domain(status,3);
        if ((rescueFrom != null && (rescueFrom.getYear() < 1000 || rescueFrom.getYear() > 9998))
                || (rescueTo != null && (rescueTo.getYear() < 1000 || rescueTo.getYear() > 9998))
                || (rescueFrom != null && rescueTo != null && rescueFrom.isAfter(rescueTo))) {
            throw Problem.invalid("救助日期范围无效");
        }
        String q=Input.search(search);
        return new Page<>(db.archives(q,species,breed,status,rescueFrom,rescueTo == null ? null : rescueTo.plusDays(1),page.offset(),page.size()),
                db.archiveCount(q,species,breed,status,rescueFrom,rescueTo == null ? null : rescueTo.plusDays(1)),page.page(),page.size());
    }

    public AnimalViews.Archive archive(Principal actor,long id) {
        access.read(actor,INTERNAL);
        return require(db.archive(id),"动物档案不存在");
    }

    @Transactional(isolation=Isolation.READ_COMMITTED)
    public void edit(Principal actor,long id,AnimalRequests.Details details) {
        access.write(actor,MANAGE,true);
        require(db.lockArchive(id),"动物档案不存在");
        one(db.editArchive(id,validated(details)));
        audit.success(actor.id(),"ANIMAL","EDIT_ANIMAL_ARCHIVE","ANI_ANIMAL",id);
    }

    @Transactional(isolation=Isolation.READ_COMMITTED)
    public void status(Principal actor,long id,AnimalRequests.State request) {
        access.write(actor,MANAGE,true);
        int from=require(db.lockArchive(id),"动物档案不存在").status(), to=request.status();
        if (to == 2 || (from == 2 && to == 0)) throw Problem.conflict("领养和退养状态须经 D5 专用流程");
        boolean valid = (from == 0 && (to == 1 || to == 3)) || (from == 1 && (to == 0 || to == 3))
                || (from == 2 && to == 3);
        if (!valid) throw Problem.conflict("当前动物状态不允许此转换");
        if (db.adoptionDependencies(id)) throw Problem.conflict("存在领养申请、关系或待办任务，须由 D5 联动处理");
        String reason=Input.text(request.reason(),500,"变更原因");
        one(db.changeStatus(id,from,to));
        one(db.addHistory(id,from,to,reason,actor.id(),null));
        audit.success(actor.id(),"ANIMAL","CHANGE_ANIMAL_STATUS","ANI_ANIMAL",id);
    }

    @Transactional(readOnly=true)
    public Page<AnimalViews.History> history(Principal actor,long id,Page.Request page) {
        archive(actor,id);
        return new Page<>(db.history(id,page.offset(),page.size()),db.historyCount(id),page.page(),page.size());
    }

    public List<AnimalViews.Photo> archivePhotos(Principal actor,long id) {
        archive(actor,id);
        return db.photos(null,id,false);
    }

    @Transactional(isolation=Isolation.READ_COMMITTED)
    public void addPhotos(Principal actor,long id,List<MultipartFile> pictures) {
        access.write(actor,MANAGE,true);
        require(db.lockArchive(id),"动物档案不存在");
        checkFiles(pictures,1,6);
        List<AnimalViews.Photo> prior = db.photos(null,id,false);
        if (prior.size()+pictures.size()>20) throw Problem.conflict("每份档案最多保留 20 张照片");
        int after=prior.stream().mapToInt(AnimalViews.Photo::sortOrder).max().orElse(-1)+1;
        if (after+pictures.size()>10_000) throw Problem.conflict("请先调整现有照片排序");
        savePhotos(actor.id(),null,id,pictures,after);
        audit.success(actor.id(),"ANIMAL","ADD_ANIMAL_PHOTOS","ANI_ANIMAL",id);
    }

    @Transactional(isolation=Isolation.READ_COMMITTED)
    public void updatePhoto(Principal actor,long archive,long id,AnimalRequests.PhotoSettings request) {
        access.write(actor,MANAGE,true);
        require(db.lockArchive(archive),"动物档案不存在");
        var photo=require(db.photo(id),"动物照片不存在");
        if (!Long.valueOf(archive).equals(photo.animalId())) throw Problem.missing("动物照片不存在");
        if (request.visible()) files.requireStored(PHOTO,photo.filePath());
        if (request.cover()) db.clearCover(archive);
        one(db.setPhoto(id,archive,request.sortOrder(),request.cover(),request.visible()));
        audit.success(actor.id(),"ANIMAL","UPDATE_ANIMAL_PHOTO","ANI_PHOTO",id);
    }

    public ControlledFiles.Download staffPhoto(Principal actor,long id) {
        access.requireStaff(actor);
        var photo=require(db.photo(id),"动物照片不存在");
        boolean owned=Long.valueOf(actor.id()).equals(photo.applicantId()) && actor.permissions().contains(SUBMIT);
        boolean archiveReader=photo.animalId()!=null && actor.permissions().contains(INTERNAL);
        if (!owned && !archiveReader && !access.reviews(actor,REVIEW)) throw Problem.missing("动物照片不存在");
        return files.open(PHOTO,photo.filePath(),photo.fileName());
    }

    @Transactional(readOnly=true)
    public Page<AnimalViews.PublicAnimal> publicAnimals(Long species,Integer gender,Page.Request page) {
        domain(gender,2);
        return new Page<>(db.publicAnimals(species,gender,page.offset(),page.size()),
                db.publicCount(species,gender),page.page(),page.size());
    }

    public AnimalViews.PublicAnimal publicAnimal(long id) {
        return require(db.publicAnimal(id),"待领养动物不存在");
    }

    @Transactional(readOnly=true)
    public List<AnimalViews.Photo> publicPhotos(long id) {
        publicAnimal(id);
        return db.photos(null,id,true);
    }

    public ControlledFiles.Download publicPhoto(long id) {
        var photo=require(db.publicPhoto(id),"动物照片不存在");
        return files.open(PHOTO,photo.filePath(),"animal-photo." + photo.filePath().substring(photo.filePath().lastIndexOf('.')+1));
    }

    private AnimalRequests.Details validated(AnimalRequests.Details value) {
        if (!db.dictionaryId("ANIMAL_SPECIES",value.speciesId())
                || (value.breedId()!=null && !db.dictionaryId("ANIMAL_BREED",value.breedId()))) {
            throw Problem.invalid("请选择启用且类别匹配的动物种类和品种");
        }
        if (value.rescueTime()==null) throw Problem.invalid("缺少救助时间");
        return new AnimalRequests.Details(Input.text(value.animalName(),50,"动物名称"),value.speciesId(),value.breedId(),
                value.gender(),value.estimatedAgeMonths(),value.rescueTime(),Input.text(value.rescueLocation(),255,"救助地点"),
                Input.text(value.healthDescription(),4000,"初始健康情况"),Input.optional(value.personality(),4000,"性格"));
    }

    private void savePhotos(long actor,Long rescue,Long animal,List<MultipartFile> pictures,int first) {
        int order=first;
        for (var picture:pictures) {
            var stored=files.store(PHOTO,picture);
            one(db.addPhoto(rescue,animal,stored.key(),stored.name(),stored.size(),actor,order++));
        }
    }

    static void checkFiles(List<MultipartFile> uploads,int min,int max) {
        if (uploads.size()<min || uploads.size()>max) throw Problem.invalid("附件数量应为 "+min+" 至 "+max+" 张");
    }
    static void domain(Integer value,int max) {
        if (value!=null && (value<0 || value>max)) throw Problem.invalid("状态或筛选编码无效");
    }
    static <T> T require(T value,String message) {
        if (value==null) throw Problem.missing(message);
        return value;
    }
    static void one(int changed) {
        if (changed!=1) throw Problem.conflict("数据已变更，请刷新后重试");
    }
    static String number(String prefix) { return prefix+"-"+UUID.randomUUID().toString().replace("-",""); }
}

