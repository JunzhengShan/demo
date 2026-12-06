package com.rescue.mapper;

import com.rescue.dto.DonationRequests.Register;
import com.rescue.dto.DonationRequests.Funds;
import com.rescue.dto.DonationRequests.Goods;
import com.rescue.service.ControlledFiles.Stored;
import com.rescue.vo.DonationViews.*;
import java.time.LocalDateTime;
import java.util.List;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

@Mapper
public interface DonationMapper {
    Entry entry(long id);
    Long lock(long id);
    boolean hasReceipt(long material);
    boolean resubmitted(long id);
    List<Entry> entries(@Param("owner") Long owner, @Param("kind") Integer kind, @Param("status") Integer status,
                        @Param("q") String q, @Param("from") LocalDateTime from, @Param("until") LocalDateTime until,
                        @Param("offset") int offset, @Param("size") int size);
    long count(@Param("owner") Long owner, @Param("kind") Integer kind, @Param("status") Integer status,
               @Param("q") String q, @Param("from") LocalDateTime from, @Param("until") LocalDateTime until);
    long queueCount(@Param("kind") Integer kind, @Param("status") int status);
    int insert(@Param("no") String no,@Param("owner") long owner,@Param("v") Register v);
    int review(@Param("id") long id,@Param("actor") long actor,@Param("status") int status,@Param("note") String note,
               @Param("now") LocalDateTime now);
    int move(@Param("id") long id,@Param("status") int status,@Param("completed") LocalDateTime completed);
    int funds(@Param("id") long id,@Param("actor") long actor,@Param("v") Funds v,@Param("now") LocalDateTime now);
    int goods(@Param("id") long id,@Param("actor") long actor,@Param("v") Goods v);
    int publish(@Param("id") long id,@Param("published") boolean published,@Param("name") String name,@Param("purpose") String purpose);
    int addHistory(@Param("id") long id,@Param("actor") long actor,@Param("event") String event,
                   @Param("old") Integer old,@Param("status") int status,@Param("note") String note,@Param("inbound") Long inbound);
    List<History> history(long id);
    int addFile(@Param("id") long id,@Param("file") Stored file);
    List<File> files(long id);
    StoredFile file(long id);
    List<Publication> publications(@Param("from") LocalDateTime from,@Param("until") LocalDateTime until,
                                   @Param("offset") int offset,@Param("size") int size);
    long publicationCount(@Param("from") LocalDateTime from,@Param("until") LocalDateTime until);
    List<InboundTask> inboundTasks(@Param("offset") int offset,@Param("size") int size);
    Totals totals(@Param("from") LocalDateTime from,@Param("until") LocalDateTime until);
    List<ItemTotal> itemTotals(@Param("from") LocalDateTime from,@Param("until") LocalDateTime until);
}
