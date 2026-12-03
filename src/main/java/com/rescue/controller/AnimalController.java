package com.rescue.controller;

import com.rescue.common.Api;
import com.rescue.common.Page;
import com.rescue.dto.AnimalRequests;
import com.rescue.security.Principal;
import com.rescue.service.AnimalCareService;
import com.rescue.service.ControlledFiles;
import com.rescue.service.RescueArchiveService;
import com.rescue.vo.AnimalViews;
import jakarta.validation.Valid;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.springframework.http.*;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

@RestController
public class AnimalController {
    private final RescueArchiveService archives;
    private final AnimalCareService care;

    public AnimalController(RescueArchiveService archives,AnimalCareService care) {
        this.archives=archives;
        this.care=care;
    }

    @GetMapping("/api/public/animals/species")
    Api<List<AnimalViews.Choice>> publicSpecies() { return Api.ok(archives.choices("ANIMAL_SPECIES")); }

    @GetMapping("/api/public/animals")
    Api<Page<AnimalViews.PublicAnimal>> publicAnimals(@RequestParam(required=false) Long species,
            @RequestParam(required=false) Integer gender,@RequestParam(defaultValue="1") int page,
            @RequestParam(defaultValue="10") int size) {
        return Api.ok(archives.publicAnimals(species,gender,new Page.Request(page,size)));
    }

    @GetMapping("/api/public/animals/{id}")
    Api<AnimalViews.PublicAnimal> publicAnimal(@PathVariable long id) {
        return Api.ok(archives.publicAnimal(id));
    }

    @GetMapping("/api/public/animals/{id}/photos")
    Api<List<Long>> publicPhotos(@PathVariable long id) {
        return Api.ok(archives.publicPhotos(id).stream().map(AnimalViews.Photo::id).toList());
    }

    @GetMapping("/api/public/animal-photos/{id}")
    ResponseEntity<byte[]> publicPhoto(@PathVariable long id) { return file(archives.publicPhoto(id),false); }

    @GetMapping("/api/staff/animals/dictionaries/{type}")
    Api<List<AnimalViews.Choice>> choices(@PathVariable String type) { return Api.ok(archives.choices(type)); }

    @PostMapping(value="/api/staff/animals/rescues",consumes=MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    Api<Map<String,Long>> submitRescue(@AuthenticationPrincipal Principal who,@Valid @RequestPart("data") AnimalRequests.Rescue request,
                                     @RequestPart(value="files",required=false) List<MultipartFile> images) {
        return Api.ok(Map.of("id",archives.submit(who,request,uploads(images))));
    }

    @GetMapping("/api/staff/animals/rescues")
    Api<Page<AnimalViews.Rescue>> rescues(@AuthenticationPrincipal Principal who,@RequestParam(defaultValue="true") boolean mine,
            @RequestParam(required=false) Integer status,@RequestParam(defaultValue="1") int page,@RequestParam(defaultValue="10") int size) {
        return Api.ok(archives.rescues(who,mine,status,new Page.Request(page,size)));
    }

    @GetMapping("/api/staff/animals/rescues/{id}")
    Api<AnimalViews.Rescue> rescue(@AuthenticationPrincipal Principal who,@PathVariable long id) {
        return Api.ok(archives.rescue(who,id));
    }

    @GetMapping("/api/staff/animals/rescues/{id}/photos")
    Api<List<AnimalViews.Photo>> rescuePhotos(@AuthenticationPrincipal Principal who,@PathVariable long id) {
        return Api.ok(archives.rescuePhotos(who,id));
    }

    @PostMapping("/api/staff/animals/rescues/{id}/review")
    Api<AnimalViews.Rescue> reviewRescue(@AuthenticationPrincipal Principal who,@PathVariable long id,
                                       @Valid @RequestBody AnimalRequests.Review request) {
        return Api.ok(archives.review(who,id,request));
    }

    @GetMapping("/api/staff/animals/archives")
    Api<Page<AnimalViews.Archive>> archives(@AuthenticationPrincipal Principal who,@RequestParam(required=false) String q,
            @RequestParam(required=false) Long species,@RequestParam(required=false) Long breed,
            @RequestParam(required=false) Integer status,@RequestParam(required=false) @DateTimeFormat(iso=DateTimeFormat.ISO.DATE) LocalDate rescueFrom,
            @RequestParam(required=false) @DateTimeFormat(iso=DateTimeFormat.ISO.DATE) LocalDate rescueTo,@RequestParam(defaultValue="1") int page,@RequestParam(defaultValue="10") int size) {
        return Api.ok(archives.archives(who,q,species,breed,status,rescueFrom,rescueTo,new Page.Request(page,size)));
    }

    @GetMapping("/api/staff/animals/archives/{id}")
    Api<AnimalViews.Archive> archive(@AuthenticationPrincipal Principal who,@PathVariable long id) {
        return Api.ok(archives.archive(who,id));
    }

    @PutMapping("/api/staff/animals/archives/{id}")
    Api<Void> edit(@AuthenticationPrincipal Principal who,@PathVariable long id,@Valid @RequestBody AnimalRequests.Details request) {
        archives.edit(who,id,request);
        return Api.ok(null);
    }

    @PostMapping("/api/staff/animals/archives/{id}/status")
    Api<Void> status(@AuthenticationPrincipal Principal who,@PathVariable long id,@Valid @RequestBody AnimalRequests.State request) {
        archives.status(who,id,request);
        return Api.ok(null);
    }

    @GetMapping("/api/staff/animals/archives/{id}/history")
    Api<Page<AnimalViews.History>> history(@AuthenticationPrincipal Principal who,@PathVariable long id,
            @RequestParam(defaultValue="1") int page,@RequestParam(defaultValue="10") int size) {
        return Api.ok(archives.history(who,id,new Page.Request(page,size)));
    }

    @GetMapping("/api/staff/animals/archives/{id}/photos")
    Api<List<AnimalViews.Photo>> animalPhotos(@AuthenticationPrincipal Principal who,@PathVariable long id) {
        return Api.ok(archives.archivePhotos(who,id));
    }

    @PostMapping(value="/api/staff/animals/archives/{id}/photos",consumes=MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    Api<Void> uploadPhotos(@AuthenticationPrincipal Principal who,@PathVariable long id,
                           @RequestPart(value="files",required=false) List<MultipartFile> images) {
        archives.addPhotos(who,id,uploads(images));
        return Api.ok(null);
    }

    @PutMapping("/api/staff/animals/archives/{animal}/photos/{id}")
    Api<Void> photoSettings(@AuthenticationPrincipal Principal who,@PathVariable long animal,@PathVariable long id,
                            @Valid @RequestBody AnimalRequests.PhotoSettings request) {
        archives.updatePhoto(who,animal,id,request);
        return Api.ok(null);
    }

    @GetMapping("/api/staff/animals/photos/{id}")
    ResponseEntity<byte[]> staffPhoto(@AuthenticationPrincipal Principal who,@PathVariable long id) {
        return file(archives.staffPhoto(who,id),false);
    }

    @PostMapping(value="/api/staff/animals/medical",consumes=MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    Api<Map<String,Long>> submitMedical(@AuthenticationPrincipal Principal who,@Valid @RequestPart("data") AnimalRequests.Medical request,
                                        @RequestPart(value="files",required=false) List<MultipartFile> images) {
        return Api.ok(Map.of("id",care.submit(who,request,uploads(images))));
    }

    @GetMapping("/api/staff/animals/medical")
    Api<Page<AnimalViews.Medical>> records(@AuthenticationPrincipal Principal who,@RequestParam(defaultValue="true") boolean mine,
            @RequestParam(required=false) Integer status,@RequestParam(defaultValue="1") int page,@RequestParam(defaultValue="10") int size) {
        return Api.ok(care.records(who,mine,status,new Page.Request(page,size)));
    }

    @GetMapping("/api/staff/animals/medical/{id}")
    Api<AnimalViews.Medical> record(@AuthenticationPrincipal Principal who,@PathVariable long id) { return Api.ok(care.medical(who,id)); }

    @PostMapping("/api/staff/animals/medical/{id}/review")
    Api<AnimalViews.Medical> reviewMedical(@AuthenticationPrincipal Principal who,@PathVariable long id,
                                         @Valid @RequestBody AnimalRequests.Review request) {
        return Api.ok(care.review(who,id,request));
    }

    @GetMapping("/api/staff/animals/medical/{id}/attachments")
    Api<List<AnimalViews.Attachment>> attachments(@AuthenticationPrincipal Principal who,@PathVariable long id) {
        return Api.ok(care.attachments(who,id));
    }

    @GetMapping("/api/staff/animals/medical-files/{id}")
    ResponseEntity<byte[]> attachment(@AuthenticationPrincipal Principal who,@PathVariable long id) {
        return file(care.attachment(who,id),true);
    }

    @GetMapping("/api/staff/animals/archives/{id}/medical")
    Api<Page<AnimalViews.MedicalSummary>> approved(@AuthenticationPrincipal Principal who,@PathVariable long id,
            @RequestParam(defaultValue="1") int page,@RequestParam(defaultValue="10") int size) {
        return Api.ok(care.approved(who,id,new Page.Request(page,size)));
    }

    @PostMapping("/api/staff/animals/care")
    @ResponseStatus(HttpStatus.CREATED)
    Api<Map<String,Long>> createCare(@AuthenticationPrincipal Principal who,@Valid @RequestBody AnimalRequests.Care request) {
        return Api.ok(Map.of("id",care.createCare(who,request)));
    }

    @GetMapping("/api/staff/animals/care")
    Api<Page<AnimalViews.Care>> care(@AuthenticationPrincipal Principal who,@RequestParam(required=false) Long animal,
            @RequestParam(required=false) Boolean abnormal,@RequestParam(defaultValue="1") int page,@RequestParam(defaultValue="10") int size) {
        return Api.ok(care.care(who,animal,abnormal,new Page.Request(page,size)));
    }

    private static List<MultipartFile> uploads(List<MultipartFile> files) { return files==null ? List.of() : files; }

    private static ResponseEntity<byte[]> file(ControlledFiles.Download data,boolean download) {
        ContentDisposition.Builder disposition=download ? ContentDisposition.attachment() : ContentDisposition.inline();
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).contentType(MediaType.parseMediaType(data.contentType()))
                .header(HttpHeaders.CONTENT_DISPOSITION,disposition.filename(data.name(),StandardCharsets.UTF_8).build().toString())
                .body(data.bytes());
    }
}

