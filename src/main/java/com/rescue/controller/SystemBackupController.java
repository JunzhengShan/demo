package com.rescue.controller;

import com.rescue.common.Api;
import com.rescue.security.Principal;
import com.rescue.service.SystemBackup;
import java.util.Map;
import java.util.UUID;
import org.springframework.core.io.FileSystemResource;
import org.springframework.http.*;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/admin/backups")
@PreAuthorize("hasAuthority('system:backup:manage')")
public class SystemBackupController {
    private final SystemBackup backups;
    public SystemBackupController(SystemBackup backups) { this.backups=backups; }

    @GetMapping
    Api<?> list(@RequestParam(defaultValue="1") int page) {
        return Api.ok(Map.of("configured",backups.configured(),"items",backups.list(page)));
    }

    @PostMapping
    Api<?> create(@AuthenticationPrincipal Principal actor) { return Api.ok(backups.create(actor.id())); }

    @GetMapping("/{id}/file")
    ResponseEntity<FileSystemResource> download(@AuthenticationPrincipal Principal actor,@PathVariable UUID id) {
        var file=backups.download(id,actor.id());
        return ResponseEntity.ok().header(HttpHeaders.CONTENT_DISPOSITION,"attachment; filename=\"rescue-backup-"+id+".zip\"")
            .header(HttpHeaders.CACHE_CONTROL,"no-store").contentType(MediaType.APPLICATION_OCTET_STREAM)
            .body(new FileSystemResource(file));
    }
}
