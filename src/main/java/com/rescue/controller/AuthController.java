package com.rescue.controller;

import com.rescue.common.Api;
import com.rescue.dto.Requests;
import com.rescue.security.Principal;
import com.rescue.security.SessionFilter;
import com.rescue.service.Accounts;
import com.rescue.service.AuditService;
import com.rescue.vo.Views;
import jakarta.servlet.http.*;
import jakarta.validation.Valid;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.security.web.csrf.HttpSessionCsrfTokenRepository;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/auth")
public class AuthController {
    private final Accounts accounts;
    private final AuditService audit;
    private final HttpSessionCsrfTokenRepository csrf;
    public AuthController(Accounts accounts, AuditService audit, HttpSessionCsrfTokenRepository csrf) {
        this.accounts = accounts;
        this.audit = audit;
        this.csrf = csrf;
    }

    @GetMapping("/csrf")
    Api<Map<String,String>> token(CsrfToken token) {
        return Api.ok(Map.of("header",token.getHeaderName(),"token",token.getToken()));
    }

    @GetMapping("/session")
    Api<Views.Session> session(@AuthenticationPrincipal Principal principal, HttpServletResponse response) {
        response.setHeader("Cache-Control","no-store");
        return Api.ok(principal == null ? Views.Session.guest() : principal.view());
    }

    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    Api<Views.Account> register(@Valid @RequestBody Requests.Register req) {
        return Api.ok(accounts.register(req,null));
    }

    @PostMapping("/login")
    Api<Void> login(@Valid @RequestBody Requests.Login req, HttpServletRequest request, HttpServletResponse response) {
        SessionFilter.Credential credential = accounts.login(req);
        request.getSession(true);
        request.changeSessionId();
        request.getSession().setAttribute(SessionFilter.SESSION_KEY,credential);
        csrf.saveToken(null,request,response);
        return Api.ok(null);
    }

    @PostMapping("/logout")
    Api<Void> logout(@AuthenticationPrincipal Principal principal, HttpServletRequest request) {
        request.getSession().invalidate();
        audit.success(principal.id(),"SYSTEM","LOGOUT","USER",principal.id());
        return Api.ok(null);
    }
}

