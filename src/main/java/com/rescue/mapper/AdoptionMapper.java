package com.rescue.mapper;

import com.rescue.dto.AdoptionRequests.Apply;
import com.rescue.dto.AdoptionRequests.FollowResult;
import com.rescue.dto.AdoptionRequests.HomeResult;
import com.rescue.vo.AdoptionViews.*;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import org.apache.ibatis.annotations.Param;

public interface AdoptionMapper {
    Long lockWrites();
    String identityName(long id);
    boolean occupied(long animal);
    boolean hasRelation(long animal);
    Application application(long id);
    Relation relation(long id);
    Relation activeRelation(long animal);
    int apply(@Param("actor") long actor,@Param("no") String no,@Param("name") String name,@Param("v") Apply v);
    List<ApplicationSummary> applications(@Param("owner") Long owner,@Param("status") Integer status,
                                          @Param("unassigned") boolean unassigned,@Param("offset") int offset,@Param("size") int size);
    long applicationCount(@Param("owner") Long owner,@Param("status") Integer status,@Param("unassigned") boolean unassigned);
    List<Application> activeForUser(long user);
    Application activeForAnimal(long animal);
    int applicationState(@Param("id") long id,@Param("from") int from,@Param("to") int to,@Param("reason") String reason);
    int addReview(@Param("id") long id,@Param("stage") int stage,@Param("actor") long actor,@Param("approved") boolean approved,
                  @Param("comment") String comment,@Param("home") Long home);
    List<Review> reviews(long application);
    int addRelation(@Param("id") long id,@Param("number") String number,@Param("agreement") String agreement,
                    @Param("date") LocalDate date,@Param("actor") long actor);
    List<Relation> relations(@Param("owner") Long owner,@Param("offset") int offset,@Param("size") int size);
    long relationCount(@Param("owner") Long owner);
    int endRelation(@Param("id") long id,@Param("status") int status,@Param("reason") String reason);
    int animalHistory(@Param("animal") long animal,@Param("from") int from,@Param("to") int to,@Param("reason") String reason,
                      @Param("actor") long actor,@Param("kind") String kind,@Param("source") long source);

    Home home(long id);
    Home homeForApplication(long id);
    List<Home> homes(@Param("user") Long user,@Param("application") Long application,@Param("queue") String queue,
                     @Param("offset") int offset,@Param("size") int size);
    long homeCount(@Param("user") Long user,@Param("application") Long application,@Param("queue") String queue);
    int addHome(@Param("application") long application,@Param("actor") long actor,@Param("user") long user,@Param("time") LocalDateTime time);
    int assignHome(@Param("id") long id,@Param("actor") long actor,@Param("user") long user,@Param("time") LocalDateTime time);
    int submitHome(@Param("id") long id,@Param("actor") long actor,@Param("v") HomeResult value);
    int homeState(@Param("id") long id,@Param("status") int status);
    int cancelHomes(long application);
    int cancelAnimalHomes(long animal);
    List<Home> assignedHomes(long user);
    int detachHome(long id);

    Follow follow(long id);
    List<Follow> follows(@Param("user") Long user,@Param("relation") Long relation,@Param("queue") String queue,
                         @Param("offset") int offset,@Param("size") int size);
    long followCount(@Param("user") Long user,@Param("relation") Long relation,@Param("queue") String queue);
    int addFollow(@Param("relation") long relation,@Param("actor") long actor,@Param("user") long user,@Param("date") LocalDate date);
    int assignFollow(@Param("id") long id,@Param("actor") long actor,@Param("user") long user,@Param("date") LocalDate date);
    int submitFollow(@Param("id") long id,@Param("actor") long actor,@Param("v") FollowResult value);
    int reviewFollow(@Param("id") long id,@Param("actor") long actor,@Param("status") int status,@Param("reason") String reason);
    int cancelFollows(long relation);
    int cancelAnimalFollows(long animal);
    List<Follow> assignedFollows(long user);
    int detachFollow(long id);
    int event(@Param("home") Long home,@Param("follow") Long follow,@Param("kind") String kind,
              @Param("old") Long old,@Param("next") Long next,@Param("actor") long actor,
              @Param("reason") String reason,@Param("snapshot") String snapshot);
    List<Event> events(@Param("home") Long home,@Param("follow") Long follow);
    List<Candidate> candidates(@Param("permission") String permission);

    int addBlock(@Param("user") long user,@Param("actor") long actor,@Param("reason") String reason);
    int removeBlock(@Param("id") long id,@Param("actor") long actor,@Param("reason") String reason);
    List<Block> blocks(@Param("offset") int offset,@Param("size") int size);
    long blockCount();
    int attach(@Param("application") Long application,@Param("home") Long home,@Param("relation") Long relation,
               @Param("follow") Long follow,@Param("name") String name,@Param("path") String path,
               @Param("type") String type,@Param("size") long size,@Param("actor") long actor);
    List<File> attachments(@Param("application") Long application,@Param("home") Long home,
                           @Param("relation") Long relation,@Param("follow") Long follow);
    File file(long id);
}

