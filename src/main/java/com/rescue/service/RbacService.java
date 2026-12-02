package com.rescue.service;

import com.rescue.common.Input;
import com.rescue.common.Problem;
import com.rescue.entity.Rows;
import com.rescue.mapper.SystemMapper;
import com.rescue.vo.Views;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class RbacService {
    private static final Map<String,Set<String>> SCOPES = Map.of(
            "ADOPTER", Set.of("account:self","account:identity:bind","volunteer:apply",
                    "adoption:apply","adoption:own:read","adoption:withdraw"),
            "DONOR", Set.of("account:self"),
            "VOLUNTEER", Set.of("volunteer:task:own","volunteer:record:own","animal:internal:read",
                    "animal:rescue:submit","animal:care:create","animal:medical:submit",
                    "adoption:home-visit:execute","adoption:followup:execute","inventory:read",
                    "inventory:own:read","inventory:inbound:apply","inventory:outbound:apply"));
    private final SystemMapper mapper;
    private final Accounts accounts;
    private final AuditService audit;

    public RbacService(SystemMapper mapper, Accounts accounts, AuditService audit) {
        this.mapper = mapper;
        this.accounts = accounts;
        this.audit = audit;
    }

    public List<Rows.Role> roles() { return mapper.roles(); }
    public List<Rows.Permission> permissions() { return mapper.permissions(); }
    public List<Rows.Role> userRoles(long id) {
        Accounts.requireUser(mapper.findUser(id));
        return mapper.userRoles(id);
    }
    public Views.RoleDetail detail(String code) {
        Rows.Role role = requireRole(mapper.findRole(Input.code(code)));
        return new Views.RoleDetail(role,mapper.rolePermissions(role.id()),SCOPES.getOrDefault(role.roleCode(),Set.of()));
    }

    @Transactional
    public void assign(long actor, long id, String raw, boolean grant) {
        String code = Input.code(raw);
        if (code.equals("VOLUNTEER")) throw Problem.forbidden("志愿者角色须通过资格审核流程管理");
        if (!Set.of("ADOPTER","DONOR","ADMIN").contains(code)) throw Problem.invalid("该角色不可分配");
        Rows.Role admin = accounts.lockAdminRole();
        Rows.Role role = code.equals("ADMIN") ? admin : requireRole(mapper.findRole(code));
        Rows.User user = Accounts.requireUser(mapper.lockUser(id));
        boolean exists = mapper.hasRole(id,role.id());
        if (exists == grant) throw Problem.conflict(grant ? "该角色已授予" : "该角色尚未授予");
        if (grant) {
            if (role.status() != 1 || user.status() != 1) throw Problem.conflict("角色或账号已停用");
            mapper.addRole(id,role.id(),actor);
        } else {
            if (code.equals("ADMIN") && user.status() == 1 && mapper.activeAdminCount() <= 1) {
                throw Problem.conflict("至少保留一个启用的管理员");
            }
            if ((code.equals("ADOPTER") || code.equals("DONOR")) && mapper.hasVolunteerProfile(id)) {
                throw Problem.conflict("具有有效志愿资格的账号须保留基础公众角色");
            }
            if (mapper.removeRole(id,role.id()) != 1 || mapper.bumpSessionVersion(id) != 1) {
                throw Problem.conflict("账号角色已变更，请刷新后重试");
            }
        }
        audit.success(actor,"SYSTEM",grant ? "GRANT_ROLE_"+code : "REVOKE_ROLE_"+code,"USER",id);
    }

    @Transactional
    public void configure(long actor, String raw, Set<String> codes) {
        String code = Input.code(raw);
        Set<String> scope = SCOPES.get(code);
        if (scope == null) throw Problem.forbidden("核心管理员权限由系统维护");
        if (!scope.containsAll(codes)) throw Problem.forbidden("请求包含超出该角色授权范围的权限");
        Rows.Role role = requireRole(mapper.lockRole(code));
        mapper.clearPermissions(role.id());
        if (!codes.isEmpty() && mapper.insertPermissions(role.id(),codes) != codes.size()) {
            throw Problem.conflict("请求包含缺失或停用的权限");
        }
        audit.success(actor,"SYSTEM","UPDATE_ROLE_PERMISSIONS","ROLE",role.id());
    }

    private static Rows.Role requireRole(Rows.Role role) {
        if (role == null) throw Problem.missing("角色不存在");
        return role;
    }
}

