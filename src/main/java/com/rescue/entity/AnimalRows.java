package com.rescue.entity;

public final class AnimalRows {
    private AnimalRows() {}

    public record PhotoFile(long id,String filePath,String fileName,Long animalId,Long applicantId) {}
    public record MedicalFile(long id,String filePath,String fileName,long submittedBy) {}
    public record ArchiveLock(long id,int status) {}
}

