package com.rescue.controller;

import com.rescue.common.Api;
import com.rescue.security.Principal;
import com.rescue.service.ServiceSchedule;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
public class ServiceScheduleController {
    private final ServiceSchedule schedule;
    public ServiceScheduleController(ServiceSchedule schedule) { this.schedule = schedule; }

    @GetMapping({"/api/admin/service/tasks","/api/volunteer/service/tasks"})
    Api<List<Map<String,Object>>> tasks(@AuthenticationPrincipal Principal actor,
            @RequestParam(required=false) LocalDate from, @RequestParam(required=false) LocalDate to,
             @RequestParam(required=false) String role, @RequestParam(defaultValue="1") int page,
             @RequestParam(defaultValue="all") String scope,
            jakarta.servlet.http.HttpServletRequest request) {
        return Api.ok(schedule.tasks(actor.id(),request.getServletPath().startsWith("/api/admin/"),from,to,role,page,scope));
    }

    @PostMapping("/api/admin/service/tasks")
    Api<Void> create(@AuthenticationPrincipal Principal actor,@RequestBody ServiceSchedule.Assignment value) {
        schedule.save(actor.id(),null,value);
        return Api.ok(null);
    }

    @PutMapping("/api/admin/service/tasks/{id}")
    Api<Void> update(@AuthenticationPrincipal Principal actor,@PathVariable long id,@RequestBody ServiceSchedule.Assignment value) {
        schedule.save(actor.id(),id,value);
        return Api.ok(null);
    }

    @PostMapping("/api/admin/service/tasks/{id}/state")
    Api<Void> state(@AuthenticationPrincipal Principal actor,@PathVariable long id,@RequestParam boolean publish) {
        schedule.state(actor.id(),id,publish);
        return Api.ok(null);
    }

    @GetMapping("/api/admin/service/tasks/{id}/bookings")
    Api<Map<String,Object>> bookings(@PathVariable long id,@RequestParam(defaultValue="1") int page) {
        return Api.ok(schedule.history(null,id,page,false));
    }

    @GetMapping("/api/admin/service/volunteers/{user}/history")
    Api<?> profile(@PathVariable long user,@RequestParam(defaultValue="1") int page) {
        return Api.ok(schedule.history(user,null,page,false));
    }

    @GetMapping("/api/admin/service/bookings/{id}/corrections")
    Api<?> corrections(@PathVariable long id) { return Api.ok(schedule.corrections(id)); }

    @PostMapping("/api/volunteer/service/tasks/{id}/booking")
    Api<Void> booking(@AuthenticationPrincipal Principal actor,@PathVariable long id,@RequestParam(defaultValue="false") boolean cancel) {
        schedule.book(actor.id(),id,cancel);
        return Api.ok(null);
    }

    @GetMapping("/api/volunteer/service/history")
    Api<Map<String,Object>> history(@AuthenticationPrincipal Principal actor,@RequestParam(defaultValue="1") int page) {
        return Api.ok(schedule.history(actor.id(),null,page,true));
    }

    @PostMapping("/api/volunteer/service/history/{id}/attendance")
    Api<Void> attendance(@AuthenticationPrincipal Principal actor,@PathVariable long id,@RequestParam boolean out) {
        schedule.attendance(actor.id(),id,out);
        return Api.ok(null);
    }

    public record Correction(Integer minutes,String reason) {}
    public record Evaluation(String value) {}
    public record Period(LocalDate from,LocalDate through) {}

    @PostMapping("/api/admin/service/bookings/{id}/correction")
    Api<Void> correction(@AuthenticationPrincipal Principal actor,@PathVariable long id,@RequestBody Correction value) {
        schedule.correct(actor.id(),id,value.minutes(),value.reason());
        return Api.ok(null);
    }

    @PostMapping("/api/admin/service/bookings/{id}/evaluation")
    Api<Void> evaluation(@AuthenticationPrincipal Principal actor,@PathVariable long id,@RequestBody Evaluation value) {
        schedule.evaluate(actor.id(),id,value.value());
        return Api.ok(null);
    }

    @PostMapping("/api/volunteer/service/certificates")
    Api<Map<String,Object>> certificate(@AuthenticationPrincipal Principal actor,@RequestBody Period value) {
        return Api.ok(schedule.certificate(actor.id(),value.from(),value.through()));
    }
}
