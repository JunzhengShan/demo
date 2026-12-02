package com.rescue.vo;

import java.time.LocalDate;
import java.time.LocalDateTime;

public final class AnimalViews {
    private AnimalViews() {}

    public record Choice(long id,String label) {}
    public record Rescue(long id,String applicationNo,long applicantId,String applicantName,Long previousId,
                         String animalName,long speciesId,String species,Long breedId,String breed,int gender,
                         Integer estimatedAgeMonths,LocalDateTime rescueTime,String rescueLocation,
                         String healthDescription,String personality,int status,String reviewerName,String reviewComment,
                         LocalDateTime reviewedAt,LocalDateTime createdAt,Long animalId) {}
    public record Archive(long id,String animalNo,long rescueApplicationId,String animalName,long speciesId,String species,
                          Long breedId,String breed,int gender,Integer estimatedAgeMonths,LocalDateTime rescueTime,
                          String rescueLocation,String healthDescription,String personality,int status) {}
    public record PublicAnimal(long id,String animalNo,String animalName,String species,String breed,
                               int gender,Integer estimatedAgeMonths,String personality,boolean occupied,Long photoId) {}
    public record Photo(long id,String fileName,long fileSize,boolean cover,int sortOrder,boolean visible) {}
    public record Attachment(long id,String fileName,long fileSize) {}
    public record Medical(long id,String medicalNo,long animalId,String animalName,String medicalType,Long vaccineTypeId,
                          LocalDateTime medicalTime,String medicalTitle,String medicalDescription,String hospitalName,
                          String treatmentResult,LocalDate nextDueDate,long submittedBy,String submitterName,Long previousId,
                          int status,String reviewerName,String reviewComment,LocalDateTime reviewedAt,LocalDateTime createdAt) {}
    public record MedicalSummary(long id,String medicalType,LocalDateTime medicalTime,String medicalTitle,
                                 String treatmentResult,LocalDate nextDueDate) {}
    public record Care(long id,long animalId,String animalName,long volunteerId,String recorderName,LocalDateTime careTime,
                       String feedingStatus,String mentalStatus,String healthObservation,String careContent,
                       boolean abnormal,String abnormalDescription) {}
    public record History(long id,Integer previousStatus,int newStatus,String changeReason,String operatorName,
                          LocalDateTime changedAt) {}
}

