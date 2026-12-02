package com.rescue.service;

import com.rescue.common.Input;
import com.rescue.common.Page;
import com.rescue.common.Problem;
import com.rescue.dto.Requests;
import com.rescue.entity.Rows;
import com.rescue.mapper.SystemMapper;
import com.rescue.vo.Views;
import java.util.Set;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CatalogService {
    private static final Set<String> FIXED = Set.of("ANIMAL_STATUS","ANIMAL_GENDER","MEDICAL_TYPE","INBOUND_SOURCE");
    private final SystemMapper mapper;
    private final AuditService audit;

    public CatalogService(SystemMapper mapper, AuditService audit) {
        this.mapper = mapper;
        this.audit = audit;
    }

    @Transactional(readOnly = true)
    public Page<Rows.DictType> types(String search, Page.Request page) {
        String q = Input.search(search);
        return new Page<>(mapper.dictTypes(q,page.offset(),page.size()),mapper.dictTypeCount(q),page.page(),page.size());
    }

    @Transactional(readOnly = true)
    public Page<Rows.DictItem> items(long type, Page.Request page) {
        requireType(mapper.getDictType(type));
        return new Page<>(mapper.dictItems(type,page.offset(),page.size()),mapper.dictItemCount(type),page.page(),page.size());
    }

    @Transactional
    public long createType(long actor, Requests.DictType req) {
        try {
            mapper.addDictType(Input.code(req.code()),Input.text(req.name(),100,"字典名称"),
                    Input.optional(req.description(),255,"描述"),req.status());
        } catch (DuplicateKeyException duplicate) {
            throw Problem.conflict("字典编码已存在");
        }
        long id = mapper.lastId();
        audit.success(actor,"SYSTEM","CREATE_DICT_TYPE","DICT_TYPE",id);
        return id;
    }

    @Transactional
    public void editType(long actor, long id, Requests.DictType req) {
        Rows.DictType type = requireType(mapper.lockDictType(id));
        unchangedCode(req.code(),type.dictCode());
        if (FIXED.contains(type.dictCode()) && req.status() == 0) throw Problem.conflict("核心业务字典不可停用");
        mapper.editDictType(id,Input.text(req.name(),100,"字典名称"),Input.optional(req.description(),255,"描述"),req.status());
        audit.success(actor,"SYSTEM","UPDATE_DICT_TYPE","DICT_TYPE",id);
    }

    @Transactional
    public long createItem(long actor, long typeId, Requests.DictItem req) {
        Rows.DictType type = requireType(mapper.lockDictType(typeId));
        if (FIXED.contains(type.dictCode())) throw Problem.conflict("核心业务字典不可新增编码");
        try {
            mapper.addDictItem(typeId,Input.code(req.code()),Input.text(req.label(),100,"字典项名称"),
                    req.sortOrder(),req.status());
        } catch (DuplicateKeyException duplicate) {
            throw Problem.conflict("该字典中已存在此编码");
        }
        long id = mapper.lastId();
        audit.success(actor,"SYSTEM","CREATE_DICT_ITEM","DICT_ITEM",id);
        return id;
    }

    @Transactional
    public void editItem(long actor, long typeId, long id, Requests.DictItem req) {
        Rows.DictType type = requireType(mapper.lockDictType(typeId));
        Rows.DictItem item = mapper.getDictItem(typeId,id);
        if (item == null) throw Problem.missing("字典项不存在");
        unchangedCode(req.code(),item.itemCode());
        if (FIXED.contains(type.dictCode()) && req.status() == 0) throw Problem.conflict("核心业务编码不可停用");
        mapper.editDictItem(typeId,id,Input.text(req.label(),100,"字典项名称"),req.sortOrder(),req.status());
        audit.success(actor,"SYSTEM","UPDATE_DICT_ITEM","DICT_ITEM",id);
    }

    @Transactional(readOnly = true)
    public Page<Rows.Notice> notices(String search, boolean published, Page.Request page) {
        String q = Input.search(search);
        return new Page<>(mapper.notices(q,published,page.offset(),page.size()),mapper.noticeCount(q,published),page.page(),page.size());
    }

    public Rows.Notice notice(long id, boolean publicOnly) {
        return requireNotice(mapper.getNotice(id,publicOnly));
    }

    @Transactional(readOnly = true)
    public Page<Views.PublicNotice> publicNotices(String q, Page.Request page) {
        Page<Rows.Notice> result = notices(q,true,page);
        return new Page<>(result.items().stream().map(Views.PublicNotice::of).toList(),result.total(),result.page(),result.size());
    }

    @Transactional
    public long createNotice(long actor, Requests.Notice req) {
        mapper.addNotice(actor,Input.text(req.title(),200,"标题"),Input.text(req.content(),10000,"内容"),Input.code(req.noticeType()));
        long id = mapper.lastId();
        audit.success(actor,"SYSTEM","CREATE_NOTICE","NOTICE",id);
        return id;
    }

    @Transactional
    public void editNotice(long actor, long id, Requests.Notice req) {
        requireNotice(mapper.lockNotice(id));
        mapper.editNotice(id,Input.text(req.title(),200,"标题"),Input.text(req.content(),10000,"内容"),Input.code(req.noticeType()));
        audit.success(actor,"SYSTEM","UPDATE_NOTICE","NOTICE",id);
    }

    @Transactional
    public void publish(long actor, long id, boolean publish) {
        Rows.Notice notice = requireNotice(mapper.lockNotice(id));
        if ((notice.status() == 1) == publish) throw Problem.conflict(publish ? "公告已发布" : "公告未发布");
        if (publish) mapper.publishNotice(id);
        else mapper.withdrawNotice(id);
        audit.success(actor,"SYSTEM",publish ? "PUBLISH_NOTICE" : "WITHDRAW_NOTICE","NOTICE",id);
    }

    @Transactional(readOnly = true)
    public Page<Rows.Audit> logs(String module, Integer result, Page.Request page) {
        String m = module == null || module.isBlank() ? null : Input.code(module);
        if (result != null) Input.status(result);
        return new Page<>(mapper.logs(m,result,page.offset(),page.size()),mapper.logCount(m,result),page.page(),page.size());
    }

    private static void unchangedCode(String requested, String stored) {
        if (requested != null && !stored.equals(Input.code(requested))) throw Problem.conflict("已创建的编码不可变更");
    }

    private static Rows.DictType requireType(Rows.DictType type) {
        if (type == null) throw Problem.missing("字典不存在");
        return type;
    }

    private static Rows.Notice requireNotice(Rows.Notice notice) {
        if (notice == null) throw Problem.missing("公告不存在");
        return notice;
    }
}

