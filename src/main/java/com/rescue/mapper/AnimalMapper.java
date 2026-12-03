package com.rescue.mapper;

import com.rescue.dto.AnimalRequests;
import com.rescue.entity.AnimalRows;
import com.rescue.vo.AnimalViews;
import java.util.List;
import java.time.LocalDate;
import org.apache.ibatis.annotations.Param;

public interface AnimalMapper {
    List<AnimalViews.Choice> choices(String type);
    boolean dictionaryId(@Param("type") String type,@Param("id") long id);
    boolean dictionaryCode(@Param("type") String type,@Param("code") String code);
    int addRescue(@Param("number") String number,@Param("actor") long actor,
                  @Param("details") AnimalRequests.Details details,@Param("previous") Long previous);
    AnimalViews.Rescue rescue(long id);
    Integer lockRescue(long id);
    boolean rescueRetried(long id);
    int reviewRescue(@Param("id") long id,@Param("status") int status,@Param("actor") long actor,@Param("reason") String reason);
    List<AnimalViews.Rescue> rescues(@Param("owner") Long owner,@Param("status") Integer status,
                                    @Param("offset") int offset,@Param("size") int size);
    long rescueCount(@Param("owner") Long owner,@Param("status") Integer status);
    int addArchive(@Param("number") String number,@Param("source") long source,@Param("actor") long actor);
    AnimalViews.Archive archive(long id);
    AnimalRows.ArchiveLock lockArchive(long id);
    int editArchive(@Param("id") long id,@Param("details") AnimalRequests.Details details);
    int changeStatus(@Param("id") long id,@Param("from") int from,@Param("to") int to);
    boolean adoptionDependencies(long id);
    int addHistory(@Param("id") long id,@Param("from") Integer from,@Param("to") int to,
                   @Param("reason") String reason,@Param("actor") long actor,@Param("source") Long source);
    List<AnimalViews.History> history(@Param("id") long id,@Param("offset") int offset,@Param("size") int size);
    long historyCount(long id);
    List<AnimalViews.Archive> archives(@Param("q") String q,@Param("species") Long species,@Param("breed") Long breed,
                                      @Param("status") Integer status,@Param("from") LocalDate from,@Param("until") LocalDate until,@Param("offset") int offset,@Param("size") int size);
    long archiveCount(@Param("q") String q,@Param("species") Long species,@Param("breed") Long breed,@Param("status") Integer status,@Param("from") LocalDate from,@Param("until") LocalDate until);
    List<AnimalViews.PublicAnimal> publicAnimals(@Param("species") Long species,@Param("gender") Integer gender,
                                                @Param("offset") int offset,@Param("size") int size);
    long publicCount(@Param("species") Long species,@Param("gender") Integer gender);
    AnimalViews.PublicAnimal publicAnimal(long id);
    List<AnimalViews.Photo> photos(@Param("rescue") Long rescue,@Param("animal") Long animal,@Param("publicOnly") boolean publicOnly);
    List<AnimalRows.PhotoFile> rescueFiles(long id);
    AnimalRows.PhotoFile photo(long id);
    AnimalRows.PhotoFile publicPhoto(long id);
    int addPhoto(@Param("rescue") Long rescue,@Param("animal") Long animal,@Param("path") String path,
                 @Param("name") String name,@Param("size") long size,@Param("actor") long actor,@Param("order") int order);
    int attachRescuePhotos(@Param("rescue") long rescue,@Param("animal") long animal);
    int clearCover(long animal);
    int setPhoto(@Param("id") long id,@Param("animal") long animal,@Param("sort") int sort,
                 @Param("cover") boolean cover,@Param("visible") boolean visible);
    int addMedical(@Param("number") String number,@Param("actor") long actor,@Param("item") AnimalRequests.Medical item);
    Integer lockMedical(long id);
    boolean medicalRetried(long id);
    int reviewMedical(@Param("id") long id,@Param("status") int status,@Param("actor") long actor,@Param("reason") String reason);
    AnimalViews.Medical medical(long id);
    List<AnimalViews.Medical> medicalList(@Param("owner") Long owner,@Param("status") Integer status,
                                         @Param("offset") int offset,@Param("size") int size);
    long medicalCount(@Param("owner") Long owner,@Param("status") Integer status);
    List<AnimalViews.MedicalSummary> approvedMedical(@Param("animal") long animal,@Param("offset") int offset,@Param("size") int size);
    long approvedMedicalCount(long animal);
    int addAttachment(@Param("medical") long medical,@Param("path") String path,@Param("name") String name,
                      @Param("type") String type,@Param("size") long size,@Param("actor") long actor);
    List<AnimalViews.Attachment> attachments(long medical);
    List<AnimalRows.MedicalFile> medicalFiles(long medical);
    AnimalRows.MedicalFile medicalFile(long id);
    int addCare(@Param("actor") long actor,@Param("item") AnimalRequests.Care item);
    List<AnimalViews.Care> careList(@Param("owner") Long owner,@Param("animal") Long animal,
                                   @Param("abnormal") Boolean abnormal,@Param("offset") int offset,@Param("size") int size);
    long careCount(@Param("owner") Long owner,@Param("animal") Long animal,@Param("abnormal") Boolean abnormal);
}

