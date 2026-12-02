package com.rescue.controller;

import com.rescue.common.Api;
import com.rescue.security.Principal;
import com.rescue.service.WorkbenchService;
import java.util.Map;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/workbench")
public class WorkbenchController {
    private final WorkbenchService workbench;

    public WorkbenchController(WorkbenchService workbench) {
        this.workbench=workbench;
    }

    @GetMapping("/admin")
    @PreAuthorize("hasRole('ADMIN')")
    Api<Map<String,Long>> admin(@AuthenticationPrincipal Principal actor) {
        return Api.ok(workbench.admin(actor));
    }

    @GetMapping("/volunteer")
    @PreAuthorize("hasRole('VOLUNTEER')")
    Api<Map<String,Long>> volunteer(@AuthenticationPrincipal Principal actor) {
        return Api.ok(workbench.volunteer(actor));
    }
}

