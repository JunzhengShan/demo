package com.rescue.service;

import com.rescue.common.Input;
import com.rescue.common.Page;
import com.rescue.common.Problem;
import com.rescue.dto.VolunteerRequests;
import com.rescue.entity.Rows;
import com.rescue.mapper.SystemMapper;
import com.rescue.mapper.VolunteerMapper;
import com.rescue.vo.VolunteerViews;
import java.util.UUID;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class VolunteerService {
    private static final int PENDING = 0;
    private static final int APPROVED = 1;
    private static final int REJECTED = 2;
    private static final int ACTIVE = 1;
    private static final String MODULE = "VOLUNTEER";
    private final VolunteerMapper volunteers;
    private final SystemMapper accounts;
    private final AuditService audit;
    private final AdoptionService adoption;

    public VolunteerService(VolunteerMapper volunteers, SystemMapper accounts, AuditService audit,AdoptionService adoption) {
        this.volunteers = volunteers;
        this.accounts = accounts;
        this.audit = audit;
        this.adoption = adoption;
    }

    @Transactional(readOnly = true)
    public VolunteerViews.Qualification qualification(long user) {
        var profile = volunteers.profileByUser(user);
        boolean pending = volunteers.hasPending(user);
        boolean identity = accounts.hasIdentity(user);
        boolean active = profile != null && profile.status() == ACTIVE;
        String state = active ? "ACTIVE" : pending ? "PENDING" : profile != null ? "REVOKED" : "UNQUALIFIED";
        return new VolunteerViews.Qualification(state,identity,identity && !pending && !active,
                volunteers.latestApplicationStatus(user),profile);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public VolunteerViews.Application apply(long user, VolunteerRequests.Apply request) {
        requireEnabledAndIdentity(Accounts.requireUser(accounts.lockUser(user)));
        var profile = volunteers.lockProfile(user);
        if (profile != null && profile.status() == ACTIVE) throw Problem.conflict("当前志愿资格已生效");
        if (volunteers.hasPending(user)) throw Problem.conflict("已有待审核的志愿者申请");
        String reason = Input.text(request.reason(),4000,"申请原因");
        String experience = Input.optional(request.experience(),4000,"志愿服务经验");
        try {
            volunteers.addApplication(number("VA"),user,reason,experience);
        } catch (DuplicateKeyException conflict) {
            throw Problem.conflict("提交冲突，请刷新后查看当前申请");
        }
        long id = accounts.lastId();
        audit.success(user,MODULE,"SUBMIT_VOL_APPLICATION","VOL_APPLICATION",id);
        return application(id,user);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public VolunteerViews.Application review(long actor, long id, VolunteerRequests.Review request) {
        long user = owner(volunteers.applicationOwner(id),"志愿者申请不存在");
        if (actor == user) throw Problem.forbidden("不能审核本人的志愿者申请");
        Rows.User account = lockForManagement(actor,user,"volunteer:review");
        var application = volunteers.lockApplication(id);
        if (application == null || application.status() != PENDING) throw Problem.conflict("该申请已经审核");
        if (!request.approved()) {
            String reason = Input.text(request.comment(),500,"驳回原因");
            requireWrite(volunteers.review(id,REJECTED,actor,reason));
            audit.success(actor,MODULE,"REJECT_VOL_APPLICATION","VOL_APPLICATION",id);
            return application(id,null);
        }

        requireEnabledAndIdentity(account);
        if (application.reason().isBlank()) throw Problem.conflict("申请原因缺失，须驳回并通知申请人补充");
        var profile = volunteers.lockProfile(user);
        if (profile != null && profile.status() == ACTIVE) throw Problem.conflict("当前志愿资格已生效");
        String comment = Input.optional(request.comment(),500,"审核意见");
        requireWrite(volunteers.review(id,APPROVED,actor,comment));
        if (profile == null) requireWrite(volunteers.addProfile(user,id,number("VOL")));
        else requireWrite(volunteers.reactivate(profile.id(),id));

        ensurePublicRole(user,"ADOPTER");
        ensurePublicRole(user,"DONOR");
        Rows.Role role = volunteerRole();
        if (role.status() != 1) throw Problem.conflict("志愿者角色已停用");
        if (!accounts.hasRole(user,role.id())) requireWrite(accounts.addRole(user,role.id(),actor));
        requireWrite(accounts.bumpSessionVersion(user));
        audit.success(actor,MODULE,profile == null ? "APPROVE_VOL_APPLICATION" : "RESTORE_VOL_QUALIFICATION",
                "VOL_APPLICATION",id);
        return application(id,null);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public VolunteerViews.Profile revoke(long actor,long id,VolunteerRequests.Revoke request) {
        adoption.lockWrites();
        long user = owner(volunteers.profileOwner(id),"志愿者档案不存在");
        lockForManagement(actor,user,"volunteer:profile:manage");
        var profile = volunteers.lockProfile(user);
        if (profile == null || profile.status() != ACTIVE) throw Problem.conflict("志愿资格已取消");
        requireWrite(volunteers.revoke(id,Input.text(request.reason(),500,"取消原因")));
        requireWrite(volunteers.recordRevocation(id,actor));
        Rows.Role role = volunteerRole();
        accounts.removeRole(user,role.id());
        requireWrite(accounts.bumpSessionVersion(user));
        adoption.detachCancelledVolunteer(actor,user);
        volunteers.cancelServiceBookings(user,java.time.LocalDateTime.now(java.time.ZoneId.of("Asia/Shanghai")));
        audit.success(actor,MODULE,"REVOKE_VOL_QUALIFICATION","VOL_PROFILE",id);
        return volunteers.profileByUser(user);
    }

    public VolunteerViews.Application application(long id,Long user) {
        var row = volunteers.application(id,user);
        if (row == null) throw Problem.missing("志愿者申请不存在");
        return row;
    }

    @Transactional(readOnly = true)
    public Page<VolunteerViews.Application> applications(Long user,String search,Integer status,boolean reviewed,
                                                         Page.Request page) {
        if (status != null && (status < PENDING || status > REJECTED)) throw Problem.invalid("申请状态无效");
        String q = Input.search(search);
        return new Page<>(volunteers.applications(user,q,status,reviewed,page.offset(),page.size()),
                volunteers.applicationCount(user,q,status,reviewed),page.page(),page.size());
    }

    public VolunteerViews.Profile profile(long profileId) {
        return volunteers.profileByUser(profileUser(profileId));
    }

    public VolunteerViews.Profile ownProfile(long user) {
        var profile = volunteers.profileByUser(user);
        if (profile == null) throw Problem.missing("志愿者档案不存在");
        return profile;
    }

    @Transactional(readOnly = true)
    public Page<VolunteerViews.Profile> profiles(String search,Integer status,Page.Request page) {
        if (status != null) Input.status(status);
        String q = Input.search(search);
        return new Page<>(volunteers.profiles(q,status,page.offset(),page.size()),
                volunteers.profileCount(q,status),page.page(),page.size());
    }

    @Transactional(readOnly = true)
    public Page<VolunteerViews.Revocation> revocations(long user,Page.Request page) {
        return new Page<>(volunteers.revocations(user,page.offset(),page.size()),volunteers.revocationCount(user),
                page.page(),page.size());
    }

    public long profileUser(long id) {
        return owner(volunteers.profileOwner(id),"志愿者档案不存在");
    }

    private Rows.User lockForManagement(long actor, long user, String permission) {
        // Account locks also serialize changes to status and role assignments.
        Rows.User first = Accounts.requireUser(accounts.lockUser(Math.min(actor,user)));
        Rows.User second = actor == user ? first : Accounts.requireUser(accounts.lockUser(Math.max(actor,user)));
        Rows.User administrator = first.id() == actor ? first : second;
        if (administrator.status() != 1 || accounts.authorities(actor).stream().noneMatch(
                authority -> "ADMIN".equals(authority.roleCode()) && permission.equals(authority.permissionCode()))) {
            throw Problem.forbidden("当前账号无权管理志愿者资格");
        }
        return first.id() == user ? first : second;
    }

    private void requireEnabledAndIdentity(Rows.User user) {
        if (user.status() != 1) throw Problem.forbidden("账号已禁用");
        if (!accounts.hasIdentity(user.id())) throw Problem.forbidden("请先完成实名登记");
    }

    private Rows.Role volunteerRole() {
        Rows.Role role = accounts.findRole("VOLUNTEER");
        if (role == null) throw Problem.conflict("志愿者角色配置缺失");
        return role;
    }

    private void ensurePublicRole(long user,String code) {
        Rows.Role role = accounts.findRole(code);
        if (role == null || role.status() != 1 || !accounts.hasRole(user,role.id())) {
            throw Problem.conflict("申请人的基础公众角色不完整，请先核对账号角色");
        }
    }

    private static long owner(Long id,String missingMessage) {
        if (id == null) throw Problem.missing(missingMessage);
        return id;
    }

    private static void requireWrite(int count) {
        if (count != 1) throw Problem.conflict("志愿资格已变更，请刷新后重试");
    }

    private static String number(String prefix) {
        return prefix + "-" + UUID.randomUUID().toString().replace("-","");
    }
}
