package com.rescue.mapper;

import com.rescue.dto.InventoryRequests;
import com.rescue.entity.InventoryRows.MaterialLock;
import com.rescue.vo.InventoryViews.*;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import org.apache.ibatis.annotations.Param;

public interface InventoryMapper {
    List<Choice> choices(String type);
    boolean dictionaryItem(@Param("type") String type,@Param("id") long id);
    List<Choice> recipients();
    MaterialLock lockMaterial(long id);
    boolean hasHistory(long id);
    int addMaterial(@Param("no") String no,@Param("actor") long actor,@Param("v") InventoryRequests.Material v);
    int updateMaterial(@Param("id") long id,@Param("v") InventoryRequests.Material v);
    Material material(@Param("id") long id,@Param("day") LocalDate day);
    List<Material> materials(@Param("q") String q,@Param("category") Long category,@Param("status") Integer status,
                             @Param("day") LocalDate day,@Param("offset") int offset,@Param("size") int size);
    long materialCount(@Param("q") String q,@Param("category") Long category,@Param("status") Integer status);

    Batch batch(@Param("id") long id,@Param("day") LocalDate day);
    List<Batch> batches(@Param("material") Long material,@Param("q") String q,@Param("expired") Boolean expired,
                        @Param("day") LocalDate day,@Param("offset") int offset,@Param("size") int size);
    long batchCount(@Param("material") Long material,@Param("q") String q,@Param("expired") Boolean expired,@Param("day") LocalDate day);
    List<Batch> stockCandidates(@Param("material") long material,@Param("target") Long target,
                               @Param("day") LocalDate day,@Param("lock") boolean lock);
    int addBatch(@Param("no") String no,@Param("id") long inbound,@Param("now") LocalDateTime now);
    int decrease(@Param("id") long id,@Param("material") long material,@Param("quantity") BigDecimal quantity,
                 @Param("before") BigDecimal before);

    int addInbound(@Param("no") String no,@Param("actor") long actor,@Param("v") InventoryRequests.Inbound v);
    int addOutbound(@Param("no") String no,@Param("actor") long actor,@Param("v") InventoryRequests.Outbound v);
    Inbound inbound(long id);
    Outbound outbound(long id);
    Integer lockInbound(long id);
    Long linkedDonation(long id);
    Long latestDonationInbound(long donationId);
    int linkDonation(@Param("id") long id,@Param("donation") long donationId);
    Integer lockOutbound(long id);
    boolean inboundRetried(long id);
    boolean outboundRetried(long id);
    boolean hasAllocation(long id);
    int reviewInbound(@Param("id") long id,@Param("actor") long actor,@Param("status") int status,
                     @Param("reason") String reason,@Param("now") LocalDateTime now);
    int reviewOutbound(@Param("id") long id,@Param("actor") long actor,@Param("status") int status,
                      @Param("reason") String reason,@Param("now") LocalDateTime now);
    List<Inbound> inbounds(@Param("owner") Long owner,@Param("status") Integer status,@Param("material") Long material,
                           @Param("q") String q,@Param("since") LocalDateTime since,@Param("until") LocalDateTime until,
                           @Param("offset") int offset,@Param("size") int size);
    long inboundCount(@Param("owner") Long owner,@Param("status") Integer status,@Param("material") Long material,
                      @Param("q") String q,@Param("since") LocalDateTime since,@Param("until") LocalDateTime until);
    List<Outbound> outbounds(@Param("owner") Long owner,@Param("status") Integer status,@Param("material") Long material,
                             @Param("q") String q,@Param("since") LocalDateTime since,@Param("until") LocalDateTime until,
                             @Param("type") Integer type,@Param("offset") int offset,@Param("size") int size);
    long outboundCount(@Param("owner") Long owner,@Param("status") Integer status,@Param("material") Long material,
                       @Param("q") String q,@Param("since") LocalDateTime since,@Param("until") LocalDateTime until,
                       @Param("type") Integer type);
    int addAllocation(@Param("id") long outbound,@Param("batch") long batch,@Param("material") long material,
                      @Param("quantity") BigDecimal quantity,@Param("now") LocalDateTime now);
    List<Allocation> allocations(long id);

    int addMovement(@Param("material") long material,@Param("batch") long batch,@Param("kind") String kind,
                    @Param("source") long source,@Param("delta") BigDecimal delta,@Param("before") BigDecimal before,
                    @Param("after") BigDecimal after,@Param("actor") long actor,@Param("now") LocalDateTime now,
                    @Param("inbound") Long inbound,@Param("outbound") Long outbound);
    List<Movement> movements(@Param("material") Long material,@Param("batch") Long batch,@Param("kind") String kind,
                             @Param("q") String q,@Param("since") LocalDateTime since,@Param("until") LocalDateTime until,
                             @Param("offset") int offset,@Param("size") int size);
    long movementCount(@Param("material") Long material,@Param("batch") Long batch,@Param("kind") String kind,
                       @Param("q") String q,@Param("since") LocalDateTime since,@Param("until") LocalDateTime until);
    Reconciliation reconciliation();
}

