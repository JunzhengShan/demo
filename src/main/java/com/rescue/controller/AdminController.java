package com.rescue.controller;

import com.rescue.common.Api;
import com.rescue.common.Page;
import com.rescue.dto.Requests;
import com.rescue.entity.Rows;
import com.rescue.security.Principal;
import com.rescue.service.Accounts;
import com.rescue.service.CatalogService;
import com.rescue.service.RbacService;
import com.rescue.vo.Views;
import jakarta.validation.Valid;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/admin")
public class AdminController {
    private final Accounts accounts;
    private final RbacService rbac;
    private final CatalogService catalog;

    public AdminController(Accounts accounts, RbacService rbac, CatalogService catalog) {
        this.accounts = accounts;
        this.rbac = rbac;
        this.catalog = catalog;
    }

    @GetMapping("/users")
    @PreAuthorize("hasAuthority('system:user:manage')")
    Api<Page<Views.Account>> users(@RequestParam(required=false) String q,@RequestParam(required=false) Integer status,
            @RequestParam(defaultValue="1") int page,@RequestParam(defaultValue="10") int size) {
        return Api.ok(accounts.list(q,status,new Page.Request(page,size)));
    }

    @GetMapping("/users/{id}")
    @PreAuthorize("hasAuthority('system:user:manage')")
    Api<Views.Account> user(@PathVariable long id) { return Api.ok(accounts.account(id,true)); }

    @PostMapping("/users")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('system:user:manage')")
    Api<Views.Account> createUser(@AuthenticationPrincipal Principal p,@Valid @RequestBody Requests.Register req) {
        return Api.ok(accounts.register(req,p.id()));
    }

    @PatchMapping("/users/{id}/status")
    @PreAuthorize("hasAuthority('system:user:manage')")
    Api<Void> status(@AuthenticationPrincipal Principal p,@PathVariable long id,@Valid @RequestBody Requests.Status req) {
        accounts.status(p.id(),id,req.status());
        return Api.ok(null);
    }

    @PutMapping("/users/{id}/password")
    @PreAuthorize("hasAuthority('system:user:manage')")
    Api<Void> reset(@AuthenticationPrincipal Principal p,@PathVariable long id,@Valid @RequestBody Requests.PasswordReset req) {
        accounts.resetPassword(p.id(),id,req);
        return Api.ok(null);
    }

    @GetMapping("/users/{id}/roles")
    @PreAuthorize("hasAuthority('system:role:manage')")
    Api<List<Rows.Role>> userRoles(@PathVariable long id) { return Api.ok(rbac.userRoles(id)); }

    @PostMapping("/users/{id}/roles")
    @PreAuthorize("hasAuthority('system:role:manage')")
    Api<Void> grant(@AuthenticationPrincipal Principal p,@PathVariable long id,@Valid @RequestBody Requests.RoleChange req) {
        rbac.assign(p.id(),id,req.roleCode(),true);
        return Api.ok(null);
    }

    @DeleteMapping("/users/{id}/roles/{code}")
    @PreAuthorize("hasAuthority('system:role:manage')")
    Api<Void> revoke(@AuthenticationPrincipal Principal p,@PathVariable long id,@PathVariable String code) {
        rbac.assign(p.id(),id,code,false);
        return Api.ok(null);
    }

    @GetMapping("/roles")
    @PreAuthorize("hasAuthority('system:role:manage')")
    Api<List<Rows.Role>> roles() { return Api.ok(rbac.roles()); }

    @GetMapping("/roles/{code}/permissions")
    @PreAuthorize("hasAuthority('system:role:manage')")
    Api<Views.RoleDetail> role(@PathVariable String code) { return Api.ok(rbac.detail(code)); }

    @PutMapping("/roles/{code}/permissions")
    @PreAuthorize("hasAuthority('system:role:manage')")
    Api<Void> permissions(@AuthenticationPrincipal Principal p,@PathVariable String code,@Valid @RequestBody Requests.Permissions req) {
        rbac.configure(p.id(),code,req.permissions());
        return Api.ok(null);
    }

    @GetMapping("/permissions")
    @PreAuthorize("hasAuthority('system:role:manage')")
    Api<List<Rows.Permission>> permissions() { return Api.ok(rbac.permissions()); }

    @GetMapping("/dictionary/types")
    @PreAuthorize("hasAuthority('system:dict:manage')")
    Api<Page<Rows.DictType>> types(@RequestParam(required=false) String q,
            @RequestParam(defaultValue="1") int page,@RequestParam(defaultValue="10") int size) {
        return Api.ok(catalog.types(q,new Page.Request(page,size)));
    }

    @PostMapping("/dictionary/types")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('system:dict:manage')")
    Api<Map<String,Long>> createType(@AuthenticationPrincipal Principal p,@Valid @RequestBody Requests.DictType req) {
        return Api.ok(Map.of("id",catalog.createType(p.id(),req)));
    }

    @PutMapping("/dictionary/types/{id}")
    @PreAuthorize("hasAuthority('system:dict:manage')")
    Api<Void> editType(@AuthenticationPrincipal Principal p,@PathVariable long id,@Valid @RequestBody Requests.DictType req) {
        catalog.editType(p.id(),id,req);
        return Api.ok(null);
    }

    @GetMapping("/dictionary/types/{type}/items")
    @PreAuthorize("hasAuthority('system:dict:manage')")
    Api<Page<Rows.DictItem>> items(@PathVariable long type,@RequestParam(defaultValue="1") int page,
                                          @RequestParam(defaultValue="10") int size) {
        return Api.ok(catalog.items(type,new Page.Request(page,size)));
    }

    @PostMapping("/dictionary/types/{type}/items")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('system:dict:manage')")
    Api<Map<String,Long>> createItem(@AuthenticationPrincipal Principal p,@PathVariable long type,
                                           @Valid @RequestBody Requests.DictItem req) {
        return Api.ok(Map.of("id",catalog.createItem(p.id(),type,req)));
    }

    @PutMapping("/dictionary/types/{type}/items/{id}")
    @PreAuthorize("hasAuthority('system:dict:manage')")
    Api<Void> editItem(@AuthenticationPrincipal Principal p,@PathVariable long type,@PathVariable long id,
                              @Valid @RequestBody Requests.DictItem req) {
        catalog.editItem(p.id(),type,id,req);
        return Api.ok(null);
    }

    @GetMapping("/notices")
    @PreAuthorize("hasAuthority('system:notice:manage')")
    Api<Page<Rows.Notice>> notices(@RequestParam(required=false) String q,
            @RequestParam(defaultValue="1") int page,@RequestParam(defaultValue="10") int size) {
        return Api.ok(catalog.notices(q,false,new Page.Request(page,size)));
    }

    @GetMapping("/notices/{id}")
    @PreAuthorize("hasAuthority('system:notice:manage')")
    Api<Rows.Notice> notice(@PathVariable long id) { return Api.ok(catalog.notice(id,false)); }

    @PostMapping("/notices")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('system:notice:manage')")
    Api<Map<String,Long>> createNotice(@AuthenticationPrincipal Principal p,@Valid @RequestBody Requests.Notice req) {
        return Api.ok(Map.of("id",catalog.createNotice(p.id(),req)));
    }

    @PutMapping("/notices/{id}")
    @PreAuthorize("hasAuthority('system:notice:manage')")
    Api<Void> editNotice(@AuthenticationPrincipal Principal p,@PathVariable long id,@Valid @RequestBody Requests.Notice req) {
        catalog.editNotice(p.id(),id,req);
        return Api.ok(null);
    }

    @PostMapping("/notices/{id}/publish")
    @PreAuthorize("hasAuthority('system:notice:manage')")
    Api<Void> publish(@AuthenticationPrincipal Principal p,@PathVariable long id) {
        catalog.publish(p.id(),id,true);
        return Api.ok(null);
    }

    @PostMapping("/notices/{id}/withdraw")
    @PreAuthorize("hasAuthority('system:notice:manage')")
    Api<Void> withdraw(@AuthenticationPrincipal Principal p,@PathVariable long id) {
        catalog.publish(p.id(),id,false);
        return Api.ok(null);
    }

    @GetMapping("/logs")
    @PreAuthorize("hasAuthority('system:log:read')")
    Api<Page<Rows.Audit>> logs(@RequestParam(required=false) String module,@RequestParam(required=false) Integer result,
            @RequestParam(defaultValue="1") int page,@RequestParam(defaultValue="10") int size) {
        return Api.ok(catalog.logs(module,result,new Page.Request(page,size)));
    }
}

