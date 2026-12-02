package com.rescue.controller;

import com.rescue.common.Api;
import com.rescue.common.Page;
import com.rescue.dto.AdoptionRequests.*;
import com.rescue.security.Principal;
import com.rescue.service.AdoptionService;
import com.rescue.service.ControlledFiles;
import jakarta.validation.Valid;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import org.springframework.http.*;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

@RestController
public class AdoptionController {
    private static final String ME="/api/me/adoption";
    private static final String ADMIN="/api/admin/adoption";
    private static final String TASK="/api/adoption/tasks";
    private final AdoptionService service;
    public AdoptionController(AdoptionService service) { this.service=service; }

    @PostMapping(value=ME+"/applications",consumes=MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    Api<?> apply(@AuthenticationPrincipal Principal who,@Valid @RequestPart("data") Apply form,
                 @RequestPart(value="files",required=false) List<MultipartFile> uploads) {
        return Api.ok(Map.of("id",service.apply(who,form,files(uploads))));
    }

    @GetMapping({ME+"/applications",ADMIN+"/applications"})
    Api<?> applications(@AuthenticationPrincipal Principal who,@RequestParam(required=false) Integer status,
                        @RequestParam(defaultValue="false") boolean unassigned,
                        @RequestParam(defaultValue="1") int page,@RequestParam(defaultValue="10") int size,
                        jakarta.servlet.http.HttpServletRequest request) {
        return Api.ok(service.applications(who,admin(request),status,unassigned,new Page.Request(page,size)));
    }

    @GetMapping({ME+"/applications/{id}",ADMIN+"/applications/{id}"})
    Api<?> application(@AuthenticationPrincipal Principal who,@PathVariable long id,jakarta.servlet.http.HttpServletRequest request) {
        return Api.ok(service.visibleApplication(who,id,admin(request)));
    }

    @GetMapping({ME+"/applications/{id}/reviews",ADMIN+"/applications/{id}/reviews"})
    Api<?> history(@AuthenticationPrincipal Principal who,@PathVariable long id,jakarta.servlet.http.HttpServletRequest request) {
        return Api.ok(service.reviews(who,id,admin(request)));
    }

    @PostMapping(ME+"/applications/{id}/withdraw")
    Api<Void> withdraw(@AuthenticationPrincipal Principal who,@PathVariable long id,@Valid @RequestBody Reason value) {
        service.withdraw(who,id,value);
        return Api.ok(null);
    }

    @PostMapping(value=ADMIN+"/applications/{id}/review/{stage}",consumes=MediaType.MULTIPART_FORM_DATA_VALUE)
    Api<Long> review(@AuthenticationPrincipal Principal who,@PathVariable long id,@PathVariable int stage,
                     @Valid @RequestPart("data") Review form,@RequestPart(value="files",required=false) List<MultipartFile> uploads) {
        return Api.ok(service.review(who,id,stage,form,files(uploads)));
    }

    @GetMapping({ME+"/relations",ADMIN+"/relations"})
    Api<?> relations(@AuthenticationPrincipal Principal who,@RequestParam(defaultValue="1") int page,
                     @RequestParam(defaultValue="10") int size,jakarta.servlet.http.HttpServletRequest request) {
        return Api.ok(service.relations(who,admin(request),new Page.Request(page,size)));
    }

    @GetMapping({ME+"/relations/{id}",ADMIN+"/relations/{id}"})
    Api<?> relation(@AuthenticationPrincipal Principal who,@PathVariable long id,jakarta.servlet.http.HttpServletRequest request) {
        return Api.ok(service.visibleRelation(who,id,admin(request)));
    }

    @PostMapping(ADMIN+"/relations/{id}/return")
    Api<Void> giveBack(@AuthenticationPrincipal Principal who,@PathVariable long id,@Valid @RequestBody Reason value) {
        service.giveBack(who,id,value);
        return Api.ok(null);
    }

    @PostMapping(ADMIN+"/animals/{id}/incident")
    Api<Void> incident(@AuthenticationPrincipal Principal who,@PathVariable long id,@Valid @RequestBody Incident value) {
        service.incident(who,id,value);
        return Api.ok(null);
    }

    @GetMapping(ADMIN+"/blacklist")
    Api<?> blacklist(@AuthenticationPrincipal Principal who,@RequestParam(defaultValue="1") int page,
                     @RequestParam(defaultValue="10") int size) {
        return Api.ok(service.blacklist(who,new Page.Request(page,size)));
    }

    @PostMapping(ADMIN+"/blacklist")
    @ResponseStatus(HttpStatus.CREATED)
    Api<Long> block(@AuthenticationPrincipal Principal who,@Valid @RequestBody Block request) {
        return Api.ok(service.block(who,request));
    }

    @PostMapping(ADMIN+"/blacklist/{id}/release")
    Api<Void> release(@AuthenticationPrincipal Principal who,@PathVariable long id,@Valid @RequestBody Reason value) {
        service.unblock(who,id,value);
        return Api.ok(null);
    }

    @GetMapping(ADMIN+"/candidates")
    Api<?> candidates(@AuthenticationPrincipal Principal who,@RequestParam(defaultValue="true") boolean home) {
        return Api.ok(service.candidates(who,home));
    }

    @PostMapping(ADMIN+"/applications/{id}/home")
    Api<Long> assignHome(@AuthenticationPrincipal Principal who,@PathVariable long id,@Valid @RequestBody HomePlan request) {
        return Api.ok(service.assignHome(who,id,request));
    }

    @GetMapping({TASK+"/homes",ADMIN+"/homes"})
    Api<?> homes(@AuthenticationPrincipal Principal who,@RequestParam(required=false) Long application,
                 @RequestParam(required=false) String queue,
                 @RequestParam(defaultValue="1") int page,@RequestParam(defaultValue="10") int size,
                 jakarta.servlet.http.HttpServletRequest request) {
        return Api.ok(service.homes(who,admin(request),application,queue,new Page.Request(page,size)));
    }

    @GetMapping({TASK+"/homes/{id}",ADMIN+"/homes/{id}"})
    Api<?> home(@AuthenticationPrincipal Principal who,@PathVariable long id,jakarta.servlet.http.HttpServletRequest request) {
        return Api.ok(service.visibleHome(who,id,admin(request)));
    }

    @GetMapping({TASK+"/homes/{id}/history",ADMIN+"/homes/{id}/history"})
    Api<?> homeHistory(@AuthenticationPrincipal Principal who,@PathVariable long id,jakarta.servlet.http.HttpServletRequest request) {
        return Api.ok(service.taskHistory(who,true,id,admin(request)));
    }

    @PostMapping(value=TASK+"/homes/{id}/submit",consumes=MediaType.MULTIPART_FORM_DATA_VALUE)
    Api<Void> submitHome(@AuthenticationPrincipal Principal who,@PathVariable long id,@Valid @RequestPart("data") HomeResult value,
                         @RequestPart(value="files",required=false) List<MultipartFile> uploads) {
        service.submitHome(who,id,value,files(uploads));
        return Api.ok(null);
    }

    @PostMapping(ADMIN+"/relations/{id}/followups")
    @ResponseStatus(HttpStatus.CREATED)
    Api<Long> plan(@AuthenticationPrincipal Principal who,@PathVariable long id,@Valid @RequestBody FollowPlan request) {
        return Api.ok(service.planFollow(who,id,request));
    }

    @PostMapping(ADMIN+"/followups/{id}/assign")
    Api<Void> reassign(@AuthenticationPrincipal Principal who,@PathVariable long id,@Valid @RequestBody FollowPlan value) {
        service.assignFollow(who,id,value);
        return Api.ok(null);
    }

    @GetMapping({TASK+"/followups",ADMIN+"/followups"})
    Api<?> followups(@AuthenticationPrincipal Principal who,@RequestParam(required=false) Long relation,
                     @RequestParam(required=false) String queue,
                     @RequestParam(defaultValue="1") int page,@RequestParam(defaultValue="10") int size,
                     jakarta.servlet.http.HttpServletRequest request) {
        return Api.ok(service.followups(who,admin(request),relation,queue,new Page.Request(page,size)));
    }

    @GetMapping({TASK+"/followups/{id}",ADMIN+"/followups/{id}"})
    Api<?> followup(@AuthenticationPrincipal Principal who,@PathVariable long id,jakarta.servlet.http.HttpServletRequest request) {
        return Api.ok(service.visibleFollow(who,id,admin(request)));
    }

    @GetMapping({TASK+"/followups/{id}/history",ADMIN+"/followups/{id}/history"})
    Api<?> followHistory(@AuthenticationPrincipal Principal who,@PathVariable long id,jakarta.servlet.http.HttpServletRequest request) {
        return Api.ok(service.taskHistory(who,false,id,admin(request)));
    }

    @PostMapping(value=TASK+"/followups/{id}/submit",consumes=MediaType.MULTIPART_FORM_DATA_VALUE)
    Api<Void> submitFollow(@AuthenticationPrincipal Principal who,@PathVariable long id,@Valid @RequestPart("data") FollowResult value,
                           @RequestPart(value="files",required=false) List<MultipartFile> uploads) {
        service.submitFollow(who,id,value,files(uploads));
        return Api.ok(null);
    }

    @PostMapping(ADMIN+"/followups/{id}/review")
    Api<Void> reviewFollow(@AuthenticationPrincipal Principal who,@PathVariable long id,@Valid @RequestBody Review value) {
        service.reviewFollow(who,id,value);
        return Api.ok(null);
    }

    @GetMapping({ME+"/attachments/{kind}/{id}",ADMIN+"/attachments/{kind}/{id}",TASK+"/attachments/{kind}/{id}"})
    Api<?> attachments(@AuthenticationPrincipal Principal who,@PathVariable String kind,@PathVariable long id,
                       jakarta.servlet.http.HttpServletRequest request) {
        return Api.ok(service.attachmentList(who,kind,id,admin(request)));
    }

    @GetMapping({ME+"/files/{id}",ADMIN+"/files/{id}",TASK+"/files/{id}"})
    ResponseEntity<byte[]> download(@AuthenticationPrincipal Principal who,@PathVariable long id,
                                    jakarta.servlet.http.HttpServletRequest request) {
        ControlledFiles.Download result=service.download(who,id,admin(request));
        String disposition=ContentDisposition.attachment().filename(result.name(),StandardCharsets.UTF_8).build().toString();
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).contentType(MediaType.parseMediaType(result.contentType()))
                .header(HttpHeaders.CONTENT_DISPOSITION,disposition).body(result.bytes());
    }

    private static boolean admin(jakarta.servlet.http.HttpServletRequest request) {
        return request.getServletPath().startsWith(ADMIN+"/");
    }

    private static List<MultipartFile> files(List<MultipartFile> uploads) { return uploads==null ? List.of() : uploads; }
}

