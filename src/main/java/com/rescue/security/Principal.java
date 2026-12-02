package com.rescue.security;

import com.rescue.entity.Rows;
import com.rescue.vo.Views;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

public record Principal(long id, String username, Set<String> roles, Set<String> permissions) {
    public static Principal of(Rows.LoginState state, List<Rows.Authority> authorities) {
        Set<String> roles = new LinkedHashSet<>();
        Set<String> permissions = new LinkedHashSet<>();
        for (Rows.Authority row : authorities) {
            roles.add(row.roleCode());
            if (row.permissionCode() != null) permissions.add(row.permissionCode());
        }
        return new Principal(state.id(),state.username(),Set.copyOf(roles),Set.copyOf(permissions));
    }

    public Views.Session view() { return new Views.Session(true,id,username,roles,permissions); }
}

