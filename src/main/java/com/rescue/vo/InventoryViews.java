package com.rescue.vo;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

public final class InventoryViews {
    private InventoryViews() {}

    public record Material(long id,String materialNo,String name,long categoryId,String category,long unitId,String unit,
                           String specification,Integer shelfLifeDays,String storageLocation,BigDecimal safetyStock,
                           String description,int status,BigDecimal total,BigDecimal usable,BigDecimal expired,
                           LocalDate businessDate) {}
    public record Batch(long id,String batchNo,long materialId,String materialName,long inboundId,String inboundNo,
                        BigDecimal initialQuantity,BigDecimal remainingQuantity,LocalDate productionDate,LocalDate expiryDate,
                        String storageLocation,LocalDateTime inboundAt,boolean expired) {}
    public record Inbound(long id,String inboundNo,long materialId,String materialName,int sourceType,String sourceDescription,
                          BigDecimal quantity,LocalDate productionDate,LocalDate expiryDate,String storageLocation,
                          long applicantId,String applicant,Long reviewerId,String reviewer,int status,String reviewComment,
                          LocalDateTime reviewedAt,LocalDateTime createdAt,Long previousId,Long batchId) {}
    public record Outbound(long id,String outboundNo,long materialId,String materialName,BigDecimal quantity,String purpose,
                           long recipientId,String recipient,long applicantId,String applicant,int outboundType,
                           Long targetBatchId,String targetBatchNo,Long reviewerId,String reviewer,int status,
                           String reviewComment,LocalDateTime reviewedAt,LocalDateTime createdAt,Long previousId) {}
    public record Allocation(long id,long batchId,String batchNo,BigDecimal quantity,LocalDateTime createdAt) {}
    public record Pick(long batchId,String batchNo,LocalDate expiryDate,BigDecimal quantity) {}
    public record Preview(LocalDate businessDate,BigDecimal requested,BigDecimal available,boolean sufficient,
                          List<Pick> allocations,String explanation) {}
    public record Movement(long id,long materialId,String materialName,long batchId,String batchNo,String businessType,
                           long businessId,String documentNo,Integer outboundType,BigDecimal changeQuantity,
                           BigDecimal beforeQuantity,BigDecimal afterQuantity,String operator,LocalDateTime createdAt) {}
    public record Choice(long id,String label) {}
    public record Queue(long inbound,long outbound) {}
    public record Reconciliation(long batches,long movements,long balanceMismatches,long chainMismatches,
                                 long approvedInboundMismatches,long approvedOutboundMismatches) {}
}

