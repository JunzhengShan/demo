package com.rescue.dto;

import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

public final class DonationRequests {
    private DonationRequests() {}

    public record Register(@NotNull Integer kind, @NotNull Boolean anonymous, String contact, String intent, String remarks,
                           BigDecimal declaredAmount, String materialName, Long categoryId, BigDecimal declaredQuantity,
                           Long unitId, String specification, LocalDate productionDate, LocalDate expiryDate,
                           String handoff, Long previousId) {}
    public record Review(@NotNull Boolean approved, String reason) {}
    public record Funds(@NotNull BigDecimal amount, @NotNull LocalDateTime receivedAt, String note) {}
    public record Goods(@NotNull Long materialId, @NotNull BigDecimal quantity, String specification,
                        LocalDate productionDate, LocalDate expiryDate, String storageLocation,
                        @NotNull LocalDateTime receivedAt, String note) {}
    public record Publication(@NotNull Boolean published, String publicName, String purpose) {}
}
