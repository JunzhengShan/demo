package com.rescue.mapper;

import com.rescue.entity.VolunteerRows;
import com.rescue.vo.VolunteerViews;
import java.util.List;
import org.apache.ibatis.annotations.Param;

public interface VolunteerMapper {
    boolean hasPending(long userId);
    Integer latestApplicationStatus(long userId);
    Long applicationOwner(long id);
    Long profileOwner(long id);
    VolunteerRows.ApplicationLock lockApplication(long id);
    VolunteerRows.ProfileLock lockProfile(long userId);
    int addApplication(@Param("number") String number, @Param("user") long user,
                       @Param("reason") String reason, @Param("experience") String experience);
    int review(@Param("id") long id, @Param("status") int status, @Param("reviewer") long reviewer,
               @Param("comment") String comment);
    int addProfile(@Param("user") long user, @Param("application") long application, @Param("number") String number);
    int reactivate(@Param("id") long id, @Param("application") long application);
    int cancelServiceBookings(@org.apache.ibatis.annotations.Param("user") long user,
        @org.apache.ibatis.annotations.Param("now") java.time.LocalDateTime now);
    int revoke(@Param("id") long id, @Param("reason") String reason);
    int recordRevocation(@Param("id") long id, @Param("actor") long actor);

    VolunteerViews.Application application(@Param("id") long id, @Param("owner") Long owner);
    List<VolunteerViews.Application> applications(@Param("owner") Long owner, @Param("q") String q,
            @Param("status") Integer status, @Param("reviewed") boolean reviewed,
            @Param("offset") int offset, @Param("size") int size);
    long applicationCount(@Param("owner") Long owner, @Param("q") String q,
                          @Param("status") Integer status, @Param("reviewed") boolean reviewed);
    VolunteerViews.Profile profileByUser(long userId);
    List<VolunteerViews.Profile> profiles(@Param("q") String q, @Param("status") Integer status,
                                        @Param("offset") int offset, @Param("size") int size);
    long profileCount(@Param("q") String q, @Param("status") Integer status);
    List<VolunteerViews.Revocation> revocations(@Param("userId") long userId, @Param("offset") int offset, @Param("size") int size);
    long revocationCount(long userId);
}
