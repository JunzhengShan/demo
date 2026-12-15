package com.rescue.controller;

import com.rescue.common.Api;
import com.rescue.security.Principal;
import com.rescue.service.StocktakeService;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Map;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/admin/stock")
@PreAuthorize("hasAuthority('inventory:material:manage')")
public class StocktakeController {
    private final StocktakeService stock;
    public StocktakeController(StocktakeService stock) { this.stock = stock; }

    @GetMapping("/alerts")
    Api<?> alerts(@RequestParam(required=false) Long material,@RequestParam(required=false) Long category,
                  @RequestParam(required=false) Long batch,@RequestParam(required=false) LocalDate from,
                  @RequestParam(required=false) LocalDate to,@RequestParam(required=false) Boolean low,
                  @RequestParam(defaultValue="1") int page) {
        return Api.ok(stock.alerts(material,category,batch,from,to,low,page));
    }

    @GetMapping("/counts")
    Api<?> counts(@RequestParam(defaultValue="1") int page) { return Api.ok(stock.list(page)); }

    @GetMapping("/counts/{id}")
    Api<?> count(@PathVariable long id) { return Api.ok(stock.read(id)); }

    @PostMapping("/counts")
    Api<?> create(@AuthenticationPrincipal Principal actor,@RequestParam long material) {
        return Api.ok(Map.of("id",stock.create(actor.id(),material)));
    }

    public record Quantity(BigDecimal quantity) {}
    public record Counts(java.util.List<StocktakeService.CountValue> items) {}
    public record Review(boolean approved,String note) {}

    @PutMapping("/counts/{id}/batches/{batch}")
    Api<Void> record(@AuthenticationPrincipal Principal actor,@PathVariable long id,@PathVariable long batch,
                     @RequestBody Quantity value) {
        stock.count(actor.id(),id,batch,value.quantity());
        return Api.ok(null);
    }

    @PostMapping("/counts/{id}/submit")
    Api<Void> submit(@AuthenticationPrincipal Principal actor,@PathVariable long id) {
        stock.submit(actor.id(),id);
        return Api.ok(null);
    }

    @PutMapping("/counts/{id}/batches")
    Api<Void> recordAll(@AuthenticationPrincipal Principal actor,@PathVariable long id,@RequestBody Counts value) {
        stock.countAll(actor.id(),id,value.items());
        return Api.ok(null);
    }

    @PostMapping("/counts/{id}/review")
    Api<Void> review(@AuthenticationPrincipal Principal actor,@PathVariable long id,@RequestBody Review value) {
        stock.review(actor.id(),id,value.approved(),value.note());
        return Api.ok(null);
    }
}
