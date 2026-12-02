package com.rescue.dto;

import jakarta.validation.constraints.*;
import java.time.LocalDate;
import java.time.LocalDateTime;

public final class AdoptionRequests {
    private AdoptionRequests() {}

    public record Apply(@NotNull @Positive Long animalId,@Positive Long previousId,
                        @NotBlank @Pattern(regexp="[0-9+ ()-]{3,20}") String phone,
                        @NotBlank @Size(max=500) String address,@NotBlank @Size(max=4000) String environment,
                        @NotBlank @Size(max=4000) String experience,@NotBlank @Size(max=4000) String reason,
                        @NotBlank @Size(max=4000) String commitment) {}
    public record Review(@NotNull Boolean approved,@Size(max=500) String reason,
                         @Size(max=50) String agreementNo,LocalDate agreementDate) {}
    public record HomePlan(@NotNull @Positive Long assignee,@NotNull LocalDateTime scheduledAt,@Size(max=500) String reason) {}
    public record FollowPlan(@NotNull @Positive Long assignee,@NotNull LocalDate plannedDate,@Size(max=500) String reason) {}
    public record HomeResult(@NotNull LocalDateTime visitAt,@NotBlank @Size(max=4000) String content,
                             @NotBlank @Size(max=4000) String environment,@NotNull @Min(0) @Max(1) Integer recommendation) {}
    public record FollowResult(@NotNull LocalDate actualDate,@NotBlank @Size(max=4000) String condition,
                               @NotBlank @Size(max=4000) String content,@NotNull Boolean abnormal,
                               @Size(max=4000) String abnormalDescription) {}
    public record Reason(@NotBlank @Size(max=500) String reason) {}
    public record Block(@NotNull @Positive Long userId,@NotBlank @Size(max=500) String reason) {}
    public record Incident(@NotNull @Min(0) @Max(3) Integer status,@NotBlank @Size(max=500) String reason) {}
}

