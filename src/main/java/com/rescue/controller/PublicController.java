package com.rescue.controller;

import com.rescue.common.Api;
import com.rescue.common.Page;
import com.rescue.security.Principal;
import com.rescue.service.CatalogService;
import com.rescue.service.Eligibility;
import com.rescue.vo.Views;
import java.util.Map;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
public class PublicController {
    private final CatalogService catalog;
    private final Eligibility eligibility;
    public PublicController(CatalogService catalog, Eligibility eligibility) {
        this.catalog = catalog;
        this.eligibility = eligibility;
    }

    @GetMapping("/api/public/notices")
    Api<Page<Views.PublicNotice>> notices(@RequestParam(required=false) String q,
            @RequestParam(defaultValue="1") int page,@RequestParam(defaultValue="10") int size) {
        return Api.ok(catalog.publicNotices(q,new Page.Request(page,size)));
    }

    @GetMapping("/api/public/notices/{id}")
    Api<Views.PublicNotice> notice(@PathVariable long id) {
        return Api.ok(Views.PublicNotice.of(catalog.notice(id,true)));
    }

    @GetMapping("/api/volunteer/entry")
    Api<Map<String,String>> volunteer(@AuthenticationPrincipal Principal p) {
        eligibility.requireVolunteer(p.id());
        return Api.ok(Map.of("username",p.username()));
    }
}

