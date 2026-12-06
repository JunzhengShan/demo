package com.rescue.vo;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

public final class DonationViews {
    private DonationViews() {}

    public record Entry(long id, String donationNo, long donorId, String donorName, Long previousId, int kind, int status,
                        boolean anonymous, String contact, String intent, String remarks, BigDecimal declaredAmount,
                        String materialName, Long categoryId, BigDecimal declaredQuantity, Long unitId, String specification,
                        LocalDate productionDate, LocalDate expiryDate, String handoff, Long reviewerId, String reviewNote,
                        LocalDateTime reviewedAt, BigDecimal actualAmount, Long actualMaterialId, String actualMaterial,
                        String actualUnit, BigDecimal actualQuantity, String actualSpecification, LocalDate actualProductionDate,
                        LocalDate actualExpiryDate, String storageLocation, String confirmationNote, Long handlerId,
                        LocalDateTime actualAt, LocalDateTime completedAt, boolean published, String publicName,
                        String publicPurpose, LocalDateTime createdAt) {}
    public record History(long id, String eventCode, Integer oldStatus, int newStatus, String note, Long inboundId,
                          LocalDateTime createdAt) {}
    public record File(long id, long donationId, String fileName, long fileSize) {}
    public record StoredFile(long donationId, String fileName, String filePath) {}
    public record Publication(String donationNo, String publicName, int kind, BigDecimal actualAmount, String materialName,
                              BigDecimal quantity, String unit, LocalDateTime completedAt, String purpose) {}
    public record InboundTask(long id, String donationNo, String materialName, BigDecimal quantity, String unit,
                              Long inboundId, Integer inboundStatus) {}
    public record ItemTotal(long materialId, String materialName, long unitId, String unit, BigDecimal quantity) {}
    public record Totals(long completed, BigDecimal funds, long goods, long pending) {}
    public record Stats(Totals totals, List<ItemTotal> materials) {}
}
