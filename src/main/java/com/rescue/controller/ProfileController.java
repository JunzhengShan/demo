package com.rescue.controller;

import com.rescue.common.Api;
import com.rescue.dto.Requests;
import com.rescue.security.Principal;
import com.rescue.service.Accounts;
import com.rescue.service.IdentityService;
import com.rescue.vo.Views;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/me")
public class ProfileController {
    private final Accounts accounts;
    private final IdentityService identity;
    public ProfileController(Accounts accounts, IdentityService identity) {
        this.accounts = accounts;
        this.identity = identity;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('account:self')")
    Api<Views.Account> account(@AuthenticationPrincipal Principal p) {
        return Api.ok(accounts.account(p.id(),false));
    }

    @PatchMapping
    @PreAuthorize("hasAuthority('account:self')")
    Api<Views.Account> update(@AuthenticationPrincipal Principal p, @Valid @RequestBody Requests.Profile req) {
        return Api.ok(accounts.update(p.id(),req));
    }

    @PutMapping("/password")
    @PreAuthorize("hasAuthority('account:self')")
    Api<Void> password(@AuthenticationPrincipal Principal p, @Valid @RequestBody Requests.PasswordChange req,
                       HttpServletRequest http) {
        accounts.changePassword(p.id(),req);
        http.getSession().invalidate();
        return Api.ok(null);
    }

    @GetMapping("/identity")
    @PreAuthorize("hasAuthority('account:identity:bind')")
    Api<Views.Identity> identity(@AuthenticationPrincipal Principal p) {
        return Api.ok(identity.identity(p.id()));
    }

    @PostMapping("/identity")
    @PreAuthorize("hasAuthority('account:identity:bind')")
    Api<Views.Identity> bind(@AuthenticationPrincipal Principal p, @Valid @RequestBody Requests.IdentityBind req) {
        return Api.ok(identity.bind(p.id(),req.realName(),req.idNumber()));
    }
}

