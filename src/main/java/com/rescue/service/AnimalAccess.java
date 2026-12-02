package com.rescue.service;

import com.rescue.common.Problem;
import com.rescue.entity.Rows;
import com.rescue.mapper.SystemMapper;
import com.rescue.security.Principal;
import java.util.List;
import org.springframework.stereotype.Component;

@Component
public class AnimalAccess {
    private final SystemMapper users;

    public AnimalAccess(SystemMapper users) { this.users=users; }

    public boolean admin(Principal actor) { return actor.roles().contains("ADMIN"); }

    public void requireStaff(Principal actor) {
        if (!admin(actor) && !actor.roles().contains("VOLUNTEER")) throw Problem.forbidden("当前账号无法访问站内档案");
    }

    public void read(Principal actor,String authority) {
        requireStaff(actor);
        if (!actor.permissions().contains(authority)) throw Problem.forbidden("当前账号缺少所需权限");
    }

    public void write(Principal actor,String authority,boolean adminRequired) {
        Rows.User user = Accounts.requireUser(users.lockUser(actor.id()));
        if (user.status() != 1) throw Problem.forbidden("账号已禁用");
        List<Rows.Authority> effective = users.authorities(actor.id());
        boolean administrator = effective.stream().anyMatch(item -> "ADMIN".equals(item.roleCode()));
        boolean staff = administrator || effective.stream().anyMatch(item -> "VOLUNTEER".equals(item.roleCode()));
        if ((adminRequired ? !administrator : !staff) || effective.stream().noneMatch(item -> authority.equals(item.permissionCode()))) {
            throw Problem.forbidden("账号权限或志愿资格已变更");
        }
    }

    public boolean reviews(Principal actor,String authority) {
        return admin(actor) && actor.permissions().contains(authority);
    }
}

