package com.rescue.vo;

import java.time.LocalDate;
import java.time.LocalDateTime;

public final class AdoptionViews {
    private AdoptionViews() {}

    public record Application(long id,String applicationNo,long animalId,String animalName,long applicantId,
                              Long previousId,String realName,String phone,String address,String environment,
                              String experience,String reason,String commitment,int status,String finishReason,
                              LocalDateTime finishedAt,LocalDateTime createdAt) {}
    public record ApplicationSummary(long id,String applicationNo,String animalName,String realName,int status,String finishReason) {}
    public record Review(long id,int stage,int result,String comment,String reviewer,Long homeVisitId,LocalDateTime reviewedAt) {}
    public record Relation(long id,String relationNo,long applicationId,long animalId,String animalName,long adopterId,
                           String agreementNo,LocalDate agreementDate,LocalDateTime adoptedAt,int status,
                           String endReason,LocalDateTime endedAt) {}
    public record Home(long id,long applicationId,String animalName,Long assignee,Long executedBy,int status,
                       LocalDateTime scheduledAt,LocalDateTime visitAt,String content,String environment,Integer recommendation) {}
    public record Follow(long id,long relationId,String animalName,Long assignee,Long executedBy,int status,
                         LocalDate plannedDate,LocalDate actualDate,String condition,String content,boolean abnormal,
                         String abnormalDescription,String reviewComment,LocalDateTime reviewedAt) {}
    public record Event(long id,String eventCode,Long previousAssigneeId,Long newAssigneeId,long operatorId,
                        String reason,String snapshot,LocalDateTime occurredAt) {}
    public record Block(long id,long userId,String username,int status,String reason,String removeReason,
                        LocalDateTime createdAt,LocalDateTime removedAt) {}
    public record Candidate(long id,String nickname,String username) {}
    public record Attachment(long id,String fileName,long fileSize) {}
    public record File(long id,String filePath,String fileName,long fileSize,Long applicationId,Long homeVisitId,Long relationId,
                       Long followupId,long uploadedBy) {}
}

