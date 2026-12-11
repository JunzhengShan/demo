package com.rescue.controller;

import com.rescue.common.Api;
import com.rescue.service.BusinessReminders;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
public class BusinessRemindersController {
    private final BusinessReminders reminders;
    public BusinessRemindersController(BusinessReminders reminders) { this.reminders = reminders; }

    @GetMapping({"/api/admin/reminders/vaccines","/api/staff/animals/reminders/vaccines"})
    @PreAuthorize("hasRole('ADMIN') or (hasRole('VOLUNTEER') and hasAuthority('animal:internal:read') and #animal != null)")
    Api<?> vaccines(@RequestParam(required=false) Long animal,@RequestParam(defaultValue="1") int page) {
        return Api.ok(reminders.vaccines(animal,animal!=null,page));
    }

    @GetMapping("/api/admin/reminders/summary")
    Api<?> summary(@org.springframework.security.core.annotation.AuthenticationPrincipal com.rescue.security.Principal actor) {
        var counts=new java.util.LinkedHashMap<String,Long>();
        if (actor.permissions().contains("animal:internal:read")) counts.put("vaccineDue",reminders.vaccineCount());
        if (actor.permissions().contains("adoption:followup:manage")) counts.put("followDue",reminders.followCount());
        return Api.ok(counts);
    }

    @GetMapping("/api/admin/reminders/follows")
    @PreAuthorize("hasAuthority('adoption:followup:manage')")
    Api<?> follows(@RequestParam(required=false) Long assignee,@RequestParam(required=false) Integer status,
                   @RequestParam(required=false) String due,@RequestParam(defaultValue="1") int page) {
        return Api.ok(reminders.follows(assignee,status,due,page));
    }
}
