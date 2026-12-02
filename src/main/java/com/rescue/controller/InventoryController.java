package com.rescue.controller;

import com.rescue.common.Api;
import com.rescue.common.Page;
import com.rescue.dto.InventoryRequests;
import com.rescue.security.Principal;
import com.rescue.service.InventoryService;
import jakarta.validation.Valid;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Map;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/inventory")
public class InventoryController {
    private final InventoryService inventory;
    public InventoryController(InventoryService inventory) { this.inventory=inventory; }

    @GetMapping("/dictionaries/{type}")
    Api<?> dictionaries(@AuthenticationPrincipal Principal who,@PathVariable String type) {
        return Api.ok(inventory.choices(who,type));
    }

    @GetMapping("/recipients")
    Api<?> recipients(@AuthenticationPrincipal Principal who) { return Api.ok(inventory.recipients(who)); }

    @GetMapping("/materials")
    Api<?> materials(@AuthenticationPrincipal Principal who,@RequestParam(required=false) String q,
                     @RequestParam(required=false) Long category,@RequestParam(required=false) Integer status,
                     @RequestParam(defaultValue="1") int page,@RequestParam(defaultValue="10") int size) {
        return Api.ok(inventory.materials(who,q,category,status,new Page.Request(page,size)));
    }

    @GetMapping("/materials/{id}")
    Api<?> material(@AuthenticationPrincipal Principal who,@PathVariable long id) {
        return Api.ok(inventory.material(who,id));
    }

    @PostMapping("/materials")
    @ResponseStatus(HttpStatus.CREATED)
    Api<?> addMaterial(@AuthenticationPrincipal Principal who,@Valid @RequestBody InventoryRequests.Material req) {
        return Api.ok(Map.of("id",inventory.createMaterial(who,req)));
    }

    @PutMapping("/materials/{id}")
    Api<Void> updateMaterial(@AuthenticationPrincipal Principal who,@PathVariable long id,
                             @Valid @RequestBody InventoryRequests.Material req) {
        inventory.updateMaterial(who,id,req);
        return Api.ok(null);
    }

    @GetMapping("/batches")
    Api<?> batches(@AuthenticationPrincipal Principal who,@RequestParam(required=false) Long material,
                   @RequestParam(required=false) String q,@RequestParam(required=false) Boolean expired,
                   @RequestParam(defaultValue="1") int page,@RequestParam(defaultValue="10") int size) {
        return Api.ok(inventory.batches(who,material,q,expired,new Page.Request(page,size)));
    }

    @GetMapping("/batches/{id}")
    Api<?> batch(@AuthenticationPrincipal Principal who,@PathVariable long id) {
        return Api.ok(inventory.batch(who,id));
    }

    @GetMapping("/inbounds")
    Api<?> inbounds(@AuthenticationPrincipal Principal who,@RequestParam(defaultValue="true") boolean mine,
                    @RequestParam(required=false) Integer status,@RequestParam(required=false) Long material,
                    @RequestParam(required=false) String q,@RequestParam(required=false) @DateTimeFormat(iso=DateTimeFormat.ISO.DATE) LocalDate from,
                    @RequestParam(required=false) @DateTimeFormat(iso=DateTimeFormat.ISO.DATE) LocalDate to,@RequestParam(defaultValue="1") int page,
                    @RequestParam(defaultValue="10") int size) {
        return Api.ok(inventory.inbounds(who,mine,status,material,q,from,to,new Page.Request(page,size)));
    }

    @GetMapping("/inbounds/{id}")
    Api<?> inbound(@AuthenticationPrincipal Principal who,@PathVariable long id,@RequestParam(defaultValue="true") boolean mine) {
        return Api.ok(inventory.inbound(who,id,mine));
    }

    @PostMapping("/inbounds")
    @ResponseStatus(HttpStatus.CREATED)
    Api<?> submitInbound(@AuthenticationPrincipal Principal who,@Valid @RequestBody InventoryRequests.Inbound request) {
        return Api.ok(Map.of("id",inventory.submitInbound(who,request)));
    }

    @PostMapping("/inbounds/{id}/review")
    Api<Long> reviewInbound(@AuthenticationPrincipal Principal who,@PathVariable long id,
                            @Valid @RequestBody InventoryRequests.Review request) {
        return Api.ok(inventory.reviewInbound(who,id,request));
    }

    @GetMapping("/outbounds")
    Api<?> outbounds(@AuthenticationPrincipal Principal who,@RequestParam(defaultValue="true") boolean mine,
                     @RequestParam(required=false) Integer status,@RequestParam(required=false) Long material,
                     @RequestParam(required=false) String q,@RequestParam(required=false) @DateTimeFormat(iso=DateTimeFormat.ISO.DATE) LocalDate from,
                     @RequestParam(required=false) @DateTimeFormat(iso=DateTimeFormat.ISO.DATE) LocalDate to,@RequestParam(required=false) Integer type,
                     @RequestParam(defaultValue="1") int page,@RequestParam(defaultValue="10") int size) {
        return Api.ok(inventory.outbounds(who,mine,status,material,q,from,to,type,new Page.Request(page,size)));
    }

    @GetMapping("/outbounds/{id}")
    Api<?> outbound(@AuthenticationPrincipal Principal who,@PathVariable long id,@RequestParam(defaultValue="true") boolean mine) {
        return Api.ok(inventory.outbound(who,id,mine));
    }

    @PostMapping("/outbounds")
    @ResponseStatus(HttpStatus.CREATED)
    Api<?> submitOutbound(@AuthenticationPrincipal Principal who,@Valid @RequestBody InventoryRequests.Outbound request) {
        return Api.ok(Map.of("id",inventory.submitOutbound(who,request)));
    }

    @PostMapping("/outbounds/{id}/review")
    Api<Void> reviewOutbound(@AuthenticationPrincipal Principal who,@PathVariable long id,
                             @Valid @RequestBody InventoryRequests.Review request) {
        inventory.reviewOutbound(who,id,request);
        return Api.ok(null);
    }

    @GetMapping("/outbounds/{id}/preview")
    Api<?> preview(@AuthenticationPrincipal Principal who,@PathVariable long id,@RequestParam(defaultValue="true") boolean mine) {
        return Api.ok(inventory.preview(who,id,mine));
    }

    @GetMapping("/outbounds/{id}/allocations")
    Api<?> allocations(@AuthenticationPrincipal Principal who,@PathVariable long id,@RequestParam(defaultValue="true") boolean mine) {
        return Api.ok(inventory.allocations(who,id,mine));
    }

    @GetMapping("/availability")
    Api<?> availability(@AuthenticationPrincipal Principal who,@RequestParam long material,@RequestParam BigDecimal quantity,
                        @RequestParam(defaultValue="1") int type,@RequestParam(required=false) Long target) {
        return Api.ok(inventory.suggest(who,material,quantity,type,target));
    }

    @GetMapping("/movements")
    Api<?> movements(@AuthenticationPrincipal Principal who,@RequestParam(required=false) Long material,
                     @RequestParam(required=false) Long batch,@RequestParam(required=false) String kind,
                     @RequestParam(required=false) String q,@RequestParam(required=false) @DateTimeFormat(iso=DateTimeFormat.ISO.DATE) LocalDate from,
                     @RequestParam(required=false) @DateTimeFormat(iso=DateTimeFormat.ISO.DATE) LocalDate to,@RequestParam(defaultValue="1") int page,
                     @RequestParam(defaultValue="10") int size) {
        return Api.ok(inventory.movements(who,material,batch,kind,q,from,to,new Page.Request(page,size)));
    }

    @GetMapping("/reconciliation")
    Api<?> reconciliation(@AuthenticationPrincipal Principal who) { return Api.ok(inventory.reconcile(who)); }

    @GetMapping("/queue")
    Api<?> queue(@AuthenticationPrincipal Principal who) { return Api.ok(inventory.queue(who)); }
}

