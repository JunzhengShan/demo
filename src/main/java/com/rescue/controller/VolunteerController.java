package com.rescue.controller;

import com.rescue.common.Api;
import com.rescue.common.Page;
import com.rescue.dto.VolunteerRequests;
import com.rescue.security.Principal;
import com.rescue.service.Eligibility;
import com.rescue.service.VolunteerService;
import com.rescue.vo.VolunteerViews;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
public class VolunteerController {
    private final VolunteerService service;
    private final Eligibility eligibility;

    public VolunteerController(VolunteerService service,Eligibility eligibility) {
        this.service = service;
        this.eligibility = eligibility;
    }

    @GetMapping("/api/me/volunteer/qualification")
    @PreAuthorize("hasAuthority('volunteer:apply') or hasRole('VOLUNTEER')")
    Api<VolunteerViews.Qualification> qualification(@AuthenticationPrincipal Principal p) {
        return Api.ok(service.qualification(p.id()));
    }

    @GetMapping("/api/me/volunteer/applications")
    @PreAuthorize("hasAuthority('volunteer:apply') or hasRole('VOLUNTEER')")
    Api<Page<VolunteerViews.Application>> myApplications(@AuthenticationPrincipal Principal p,
            @RequestParam(defaultValue="1") int page,@RequestParam(defaultValue="10") int size) {
        return Api.ok(service.applications(p.id(),null,null,false,new Page.Request(page,size)));
    }

    @GetMapping("/api/me/volunteer/applications/{id}")
    @PreAuthorize("hasAuthority('volunteer:apply') or hasRole('VOLUNTEER')")
    Api<VolunteerViews.Application> myApplication(@AuthenticationPrincipal Principal p,@PathVariable long id) {
        return Api.ok(service.application(id,p.id()));
    }

    @PostMapping("/api/me/volunteer/applications")
    @PreAuthorize("hasAuthority('volunteer:apply')")
    @ResponseStatus(HttpStatus.CREATED)
    Api<VolunteerViews.Application> submit(@AuthenticationPrincipal Principal p,@Valid @RequestBody VolunteerRequests.Apply request) {
        return Api.ok(service.apply(p.id(),request));
    }

    @GetMapping("/api/me/volunteer/revocations")
    @PreAuthorize("hasAuthority('volunteer:apply') or hasRole('VOLUNTEER')")
    Api<Page<VolunteerViews.Revocation>> myRevocations(@AuthenticationPrincipal Principal p,
            @RequestParam(defaultValue="1") int page,@RequestParam(defaultValue="10") int size) {
        return Api.ok(service.revocations(p.id(),new Page.Request(page,size)));
    }

    @GetMapping("/api/volunteer/profile")
    @PreAuthorize("hasAuthority('volunteer:record:own')")
    Api<VolunteerViews.Profile> ownProfile(@AuthenticationPrincipal Principal p) {
        eligibility.requireVolunteer(p.id());
        return Api.ok(service.ownProfile(p.id()));
    }

    @GetMapping("/api/admin/volunteer/applications")
    @PreAuthorize("hasAuthority('volunteer:review')")
    Api<Page<VolunteerViews.Application>> applications(@RequestParam(required=false) String q,
            @RequestParam(required=false) Integer status,@RequestParam(defaultValue="false") boolean reviewed,
            @RequestParam(defaultValue="1") int page,@RequestParam(defaultValue="10") int size) {
        return Api.ok(service.applications(null,q,status,reviewed,new Page.Request(page,size)));
    }

    @GetMapping("/api/admin/volunteer/applications/{id}")
    @PreAuthorize("hasAuthority('volunteer:review')")
    Api<VolunteerViews.Application> application(@PathVariable long id) {
        return Api.ok(service.application(id,null));
    }

    @PostMapping("/api/admin/volunteer/applications/{id}/review")
    @PreAuthorize("hasAuthority('volunteer:review')")
    Api<VolunteerViews.Application> review(@AuthenticationPrincipal Principal p,@PathVariable long id,
                                           @Valid @RequestBody VolunteerRequests.Review req) {
        return Api.ok(service.review(p.id(),id,req));
    }

    @GetMapping("/api/admin/volunteer/profiles")
    @PreAuthorize("hasAuthority('volunteer:profile:manage')")
    Api<Page<VolunteerViews.Profile>> profiles(@RequestParam(required=false) String q,
            @RequestParam(required=false) Integer status,@RequestParam(defaultValue="1") int page,
            @RequestParam(defaultValue="10") int size) {
        return Api.ok(service.profiles(q,status,new Page.Request(page,size)));
    }

    @GetMapping("/api/admin/volunteer/profiles/{id}")
    @PreAuthorize("hasAuthority('volunteer:profile:manage')")
    Api<VolunteerViews.Profile> profile(@PathVariable long id) {
        return Api.ok(service.profile(id));
    }

    @GetMapping("/api/admin/volunteer/profiles/{id}/applications")
    @PreAuthorize("hasAuthority('volunteer:profile:manage')")
    Api<Page<VolunteerViews.Application>> profileApplications(@PathVariable long id,
            @RequestParam(defaultValue="1") int page,@RequestParam(defaultValue="10") int size) {
        return Api.ok(service.applications(service.profileUser(id),null,null,false,new Page.Request(page,size)));
    }

    @GetMapping("/api/admin/volunteer/profiles/{id}/revocations")
    @PreAuthorize("hasAuthority('volunteer:profile:manage')")
    Api<Page<VolunteerViews.Revocation>> profileRevocations(@PathVariable long id,
            @RequestParam(defaultValue="1") int page,@RequestParam(defaultValue="10") int size) {
        return Api.ok(service.revocations(service.profileUser(id),new Page.Request(page,size)));
    }

    @PostMapping("/api/admin/volunteer/profiles/{id}/revoke")
    @PreAuthorize("hasAuthority('volunteer:profile:manage')")
    Api<VolunteerViews.Profile> revoke(@AuthenticationPrincipal Principal p,@PathVariable long id,
                                       @Valid @RequestBody VolunteerRequests.Revoke req) {
        return Api.ok(service.revoke(p.id(),id,req));
    }
}

