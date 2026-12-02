package com.rescue.dto;

import jakarta.validation.constraints.*;
import java.time.LocalDate;
import java.time.LocalDateTime;

public final class AnimalRequests {
    private AnimalRequests() {}

    public record Details(@NotBlank @Size(max=50) String animalName, @NotNull @Positive Long speciesId,
                          @Positive Long breedId, @NotNull @Min(0) @Max(2) Integer gender,
                          @Min(0) @Max(600) Integer estimatedAgeMonths, @NotNull LocalDateTime rescueTime,
                          @NotBlank @Size(max=255) String rescueLocation,
                          @NotBlank @Size(max=4000) String healthDescription, @Size(max=4000) String personality) {}
    public record Rescue(@NotNull @jakarta.validation.Valid Details details, @Positive Long previousId) {}
    public record Review(@NotNull Boolean approved, @Size(max=500) String reason) {}
    public record State(@NotNull @Min(0) @Max(3) Integer status, @NotBlank @Size(max=500) String reason) {}
    public record PhotoSettings(@NotNull @Min(0) @Max(9999) Integer sortOrder, @NotNull Boolean cover,
                                @NotNull Boolean visible) {}
    public record Medical(@NotNull @Positive Long animalId, @NotBlank @Size(max=30) String medicalType,
                          @Positive Long vaccineTypeId, @NotNull LocalDateTime medicalTime,
                          @NotBlank @Size(max=100) String medicalTitle,
                          @NotBlank @Size(max=4000) String medicalDescription, @Size(max=100) String hospitalName,
                          @Size(max=4000) String treatmentResult, LocalDate nextDueDate, @Positive Long previousId) {}
    public record Care(@NotNull @Positive Long animalId, @NotNull LocalDateTime careTime,
                       @Size(max=100) String feedingStatus, @Size(max=100) String mentalStatus,
                       @Size(max=4000) String healthObservation, @NotBlank @Size(max=4000) String careContent,
                       @NotNull Boolean abnormal, @Size(max=4000) String abnormalDescription) {}
}

