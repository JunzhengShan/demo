package com.rescue.dto;

import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.time.LocalDate;

public final class InventoryRequests {
    private InventoryRequests() {}

    public record Material(@NotBlank @Size(max=100) String name,@NotNull @Positive Long categoryId,
                           @NotNull @Positive Long unitId,@NotBlank @Size(max=100) String specification,
                           @Positive @Max(36500) Integer shelfLifeDays,@NotBlank @Size(max=200) String storageLocation,
                           @NotNull @DecimalMin("0") @Digits(integer=9,fraction=3) BigDecimal safetyStock,
                           @Size(max=4000) String description,@NotNull @Min(0) @Max(1) Integer status) {}
    public record Inbound(@NotNull @Positive Long materialId,@NotNull @Min(1) @Max(2) Integer sourceType,
                          @NotBlank @Size(max=255) String sourceDescription,
                          @NotNull @DecimalMin(value="0",inclusive=false) @Digits(integer=9,fraction=3) BigDecimal quantity,
                          LocalDate productionDate,LocalDate expiryDate,@NotBlank @Size(max=200) String storageLocation,
                          @Positive Long previousId) {}
    public record Outbound(@NotNull @Positive Long materialId,
                           @NotNull @DecimalMin(value="0",inclusive=false) @Digits(integer=9,fraction=3) BigDecimal quantity,
                           @NotBlank @Size(max=4000) String purpose,@Positive Long recipientId,
                           @NotNull @Min(1) @Max(2) Integer outboundType,@Positive Long targetBatchId,
                           @Positive Long previousId) {}
    public record Review(@NotNull Boolean approved,@Size(max=500) String reason) {}
}

