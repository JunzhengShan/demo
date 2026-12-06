package com.rescue.controller;

import com.rescue.common.Api;
import com.rescue.common.Page;
import com.rescue.dto.DonationRequests.*;
import com.rescue.security.Principal;
import com.rescue.service.DonationService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.*;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

@RestController
public class DonationController {
    private static final String MINE="/api/me/donations", ADMIN="/api/admin/donations", INBOUND="/api/donation/inbound";
    private final DonationService donations;

    public DonationController(DonationService donations) { this.donations=donations; }

    @PostMapping(value=MINE,consumes=MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    Api<?> create(@AuthenticationPrincipal Principal who,@Valid @RequestPart("data") Register value,
                  @RequestPart(value="files",required=false) List<MultipartFile> files) {
        return Api.ok(Map.of("id",donations.register(who,value,files==null ? List.of() : files)));
    }

    @GetMapping({MINE,ADMIN})
    Api<?> entries(@AuthenticationPrincipal Principal who,HttpServletRequest request,
                   @RequestParam(required=false) Integer kind,@RequestParam(required=false) Integer status,
                   @RequestParam(required=false) String q,
                   @RequestParam(required=false) @DateTimeFormat(iso=DateTimeFormat.ISO.DATE) LocalDate from,
                   @RequestParam(required=false) @DateTimeFormat(iso=DateTimeFormat.ISO.DATE) LocalDate to,
                   @RequestParam(defaultValue="1") int page,@RequestParam(defaultValue="10") int size) {
        return Api.ok(donations.entries(who,admin(request),kind,status,q,from,to,new Page.Request(page,size)));
    }

    @GetMapping({MINE+"/{id}",ADMIN+"/{id}"})
    Api<?> detail(@AuthenticationPrincipal Principal who,HttpServletRequest request,@PathVariable long id) {
        return Api.ok(donations.detail(who,admin(request),id));
    }

    @GetMapping({MINE+"/{id}/history",ADMIN+"/{id}/history"})
    Api<?> history(@AuthenticationPrincipal Principal who,HttpServletRequest request,@PathVariable long id) {
        return Api.ok(donations.history(who,admin(request),id));
    }

    @GetMapping({MINE+"/{id}/attachments",ADMIN+"/{id}/attachments"})
    Api<?> attachments(@AuthenticationPrincipal Principal who,HttpServletRequest request,@PathVariable long id) {
        return Api.ok(donations.attachments(who,admin(request),id));
    }

    @GetMapping({MINE+"/files/{id}",ADMIN+"/files/{id}"})
    ResponseEntity<byte[]> download(@AuthenticationPrincipal Principal who,HttpServletRequest request,@PathVariable long id) {
        var file=donations.download(who,admin(request),id);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).contentType(MediaType.parseMediaType(file.contentType()))
                .header(HttpHeaders.CONTENT_DISPOSITION,ContentDisposition.attachment()
                        .filename(file.name(),StandardCharsets.UTF_8).build().toString()).body(file.bytes());
    }

    @GetMapping(MINE+"/choices/{type}")
    Api<?> choices(@AuthenticationPrincipal Principal who,@PathVariable String type) {
        return Api.ok(donations.choices(who,type));
    }

    @PostMapping(MINE+"/{id}/withdraw")
    Api<Void> withdraw(@AuthenticationPrincipal Principal who,@PathVariable long id) {
        donations.withdraw(who,id);
        return Api.ok(null);
    }

    @PostMapping(ADMIN+"/{id}/review")
    Api<Void> review(@AuthenticationPrincipal Principal who,@PathVariable long id,@Valid @RequestBody Review value) {
        donations.review(who,id,value);
        return Api.ok(null);
    }

    @PostMapping(ADMIN+"/{id}/funds")
    Api<Void> funds(@AuthenticationPrincipal Principal who,@PathVariable long id,@Valid @RequestBody Funds value) {
        donations.funds(who,id,value);
        return Api.ok(null);
    }

    @PostMapping(ADMIN+"/{id}/goods")
    Api<Void> goods(@AuthenticationPrincipal Principal who,@PathVariable long id,@Valid @RequestBody Goods value) {
        donations.goods(who,id,value);
        return Api.ok(null);
    }

    @PostMapping(ADMIN+"/{id}/publication")
    Api<Void> publish(@AuthenticationPrincipal Principal who,@PathVariable long id,@Valid @RequestBody Publication value) {
        donations.publish(who,id,value);
        return Api.ok(null);
    }

    @GetMapping(INBOUND)
    Api<?> inboundTasks(@AuthenticationPrincipal Principal who,@RequestParam(defaultValue="1") int page,
                        @RequestParam(defaultValue="10") int size) {
        return Api.ok(donations.inboundTasks(who,new Page.Request(page,size)));
    }

    @PostMapping(INBOUND+"/{id}")
    @ResponseStatus(HttpStatus.CREATED)
    Api<?> createInbound(@AuthenticationPrincipal Principal who,@PathVariable long id) {
        return Api.ok(Map.of("id",donations.createInbound(who,id)));
    }

    @GetMapping(ADMIN+"/stats")
    Api<?> stats(@AuthenticationPrincipal Principal who,
                  @RequestParam(required=false) @DateTimeFormat(iso=DateTimeFormat.ISO.DATE) LocalDate from,
                  @RequestParam(required=false) @DateTimeFormat(iso=DateTimeFormat.ISO.DATE) LocalDate to) {
        return Api.ok(donations.stats(who,from,to));
    }

    @GetMapping("/api/public/donations")
    Api<?> publicList(@RequestParam(required=false) String month,@RequestParam(defaultValue="1") int page,
                      @RequestParam(defaultValue="10") int size) {
        return Api.ok(donations.publications(month,new Page.Request(page,size)));
    }

    private static boolean admin(HttpServletRequest request) { return request.getServletPath().startsWith(ADMIN); }
}
