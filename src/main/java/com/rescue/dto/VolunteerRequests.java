package com.rescue.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public final class VolunteerRequests {
    private VolunteerRequests() {}

    public record Apply(@NotBlank @Size(max=4000) String reason, @Size(max=4000) String experience) {}
    public record Review(@NotNull Boolean approved, @Size(max=500) String comment) {}
    public record Revoke(@NotBlank @Size(max=500) String reason) {}
}

