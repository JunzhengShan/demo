package com.rescue.controller;

import com.rescue.common.Api;
import com.rescue.service.OperationsReports;
import com.rescue.service.XlsxExport;
import java.io.IOException;
import java.time.LocalDate;
import javax.xml.stream.XMLStreamException;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/admin/operations")
public class OperationsReportsController {
    private final OperationsReports reports;
    public OperationsReportsController(OperationsReports reports) { this.reports=reports; }

    @GetMapping("/overview")
    Api<?> overview() { return Api.ok(reports.overview()); }

    @GetMapping("/adoption-trend")
    Api<?> trend(@RequestParam LocalDate from,@RequestParam LocalDate through) {
        return Api.ok(reports.adoptionTrend(from,through));
    }

    @GetMapping("/reports/{key}")
    Api<?> report(@PathVariable String key,@RequestParam(required=false) LocalDate from,
                  @RequestParam(required=false) LocalDate through,@RequestParam(required=false) Long dimension,
                  @RequestParam(required=false) Long material,@RequestParam(required=false) String role) {
        return Api.ok(reports.report(key,from,through,dimension,material,role));
    }

    @GetMapping("/reports/{key}/xlsx")
    ResponseEntity<byte[]> xlsx(@PathVariable String key,@RequestParam(required=false) LocalDate from,
                                @RequestParam(required=false) LocalDate through,@RequestParam(required=false) Long dimension,
                                @RequestParam(required=false) Long material,@RequestParam(required=false) String role)
        throws IOException,XMLStreamException {
        var report=reports.report(key,from,through,dimension,material,role);
        return ResponseEntity.ok()
            .header(HttpHeaders.CONTENT_DISPOSITION,"attachment; filename=\""+key+"-"+report.from()+"_"+report.through()+".xlsx\"")
            .header(HttpHeaders.CACHE_CONTROL,"no-store")
            .contentType(MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
            .body(XlsxExport.export(report));
    }
}
