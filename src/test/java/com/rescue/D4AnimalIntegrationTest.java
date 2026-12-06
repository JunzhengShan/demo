package com.rescue;

import static org.junit.jupiter.api.Assertions.*;

import com.rescue.D2IntegrationTest.Browser;
import com.rescue.D2IntegrationTest.Upload;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.*;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.web.server.servlet.context.ServletWebServerApplicationContext;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.jdbc.core.JdbcTemplate;
import tools.jackson.databind.JsonNode;

class D4AnimalIntegrationTest {
    private static final String PREFIX="/api/staff/animals";
    private static final String RESCUE=PREFIX+"/rescues";
    private static final String ANIMALS=PREFIX+"/archives";
    private static final String MEDICAL=PREFIX+"/medical";
    private static final String CARE=PREFIX+"/care";
    private static final String PUBLIC="/api/public/animals";
    private static final String PASS="D4-synthetic-"+UUID.randomUUID();
    private static final String RUN=UUID.randomUUID().toString().substring(0,8);
    private static final String SCHEMA="animal_rescue_system_d2_test_20261201";
    private static final String TIME="2026-11-30T10:20:00";
    private static ConfigurableApplicationContext context;
    private static JdbcTemplate db;
    private static Path storage;
    private static String url;
    private static long species, breed, vaccine;
    private static Member staff, secondStaff, volunteer, other;
    private static Upload first, second;

    @BeforeAll
    static void start() throws Exception {
        assertEquals(SCHEMA,System.getenv("AR_DB_SCHEMA"));
        assertEquals("animal_rescue_d2_test",System.getenv("AR_DB_USER"));
        storage=Path.of(System.getenv("AR_UPLOAD_ROOT")).toAbsolutePath().normalize();
        assertEquals("d4-test-uploads",storage.getFileName().toString());
        context=SpringApplication.run(AnimalRescueApplication.class,"--server.port=0","--spring.main.banner-mode=off");
        url="http://127.0.0.1:"+((ServletWebServerApplicationContext)context).getWebServer().getPort();
        db=context.getBean(JdbcTemplate.class);
        assertEquals(SCHEMA,db.queryForObject("SELECT DATABASE()",String.class));
        assertEquals(Integer.toString(D2IntegrationTest.TEST_PORT),db.queryForObject("SELECT @@port",String.class));
        species=dictionary("ANIMAL_SPECIES","CAT");
        breed=dictionary("ANIMAL_BREED","MIXED");
        vaccine=dictionary("VACCINE_TYPE","RABIES");
        staff=user("staff","ADMIN");
        secondStaff=user("other_staff","ADMIN");
        volunteer=user("volunteer","VOLUNTEER");
        other=user("other_volunteer","VOLUNTEER");
        var image=new BufferedImage(6,5,BufferedImage.TYPE_INT_RGB);
        image.setRGB(1,1,0x526471);
        try (var bytes=new ByteArrayOutputStream()) {
            assertTrue(ImageIO.write(image,"png",bytes));
            first=new Upload("fixture-one.png",bytes.toByteArray());
            second=new Upload("fixture-two.png",bytes.toByteArray());
        }
    }

    @AfterAll
    static void stop() { if (context!=null) context.close(); }

    @Test
    void rescueRequiresEligibleAccountAndOwnership() {
        var resident=user("resident",null);
        var changed=user("cancelled","VOLUNTEER");
        Browser stale=changed.browser();
        long profile=scalar("SELECT id FROM vol_profile WHERE user_id=?",changed.id());
        staff.browser().call("POST","/api/admin/volunteer/profiles/"+profile+"/revoke",
                Map.of("reason","D4 合成资格取消")).expect(200);
        stale.multipart(RESCUE,request("D4 stale",null),first).expect(401);
        login(changed.name()).multipart(RESCUE,request("D4 revoked",null),first).expect(403);
        resident.browser().multipart(RESCUE,request("D4 public forbidden",null),first).expect(403);
        resident.browser().get(ANIMALS).expect(403);
        long id=submit(volunteer,"D4 owner scope");
        other.browser().get(RESCUE+"/"+id).expect(404);
        other.browser().get(RESCUE+"?mine=false").expect(403);
        other.browser().call("POST",RESCUE+"/"+id+"/review",review(true,"")).expect(403);
        assertEquals(0,rescue(volunteer,id).get("status").asInt());
    }

    @Test
    void rescueValidatesRequiredFieldsAndDictionaryCategories() {
        var wrong=new LinkedHashMap<>(details("D4 validation"));
        wrong.put("speciesId",breed);
        volunteer.browser().multipart(RESCUE,Map.of("details",wrong),first).expect(400);
        wrong.put("speciesId",species);
        wrong.put("healthDescription"," ");
        volunteer.browser().multipart(RESCUE,Map.of("details",wrong),first).expect(400);
        volunteer.browser().multipart(RESCUE,request("D4 no-photo",null)).expect(400);
    }

    @Test
    void approvalCreatesOneArchiveAndLinksEveryPhotoAndInitialHistory() {
        long id=submit(volunteer,"D4 multiple",first,second);
        var photos=volunteer.browser().get(RESCUE+"/"+id+"/photos").expect(200);
        assertEquals(2,photos.size());
        long photo=photos.get(0).get("id").asLong();
        assertEquals(200,volunteer.browser().get(PREFIX+"/photos/"+photo).status());
        other.browser().get(PREFIX+"/photos/"+photo).expect(404);
        new Browser(url).get("/api/public/animal-photos/"+photo).expect(404);
        assertEquals(0,scalar("SELECT COUNT(*) FROM ani_animal WHERE rescue_application_id=?",id));
        long animal=approve(staff,id);
        assertEquals(2,scalar("SELECT COUNT(*) FROM ani_photo WHERE rescue_application_id=? AND animal_id=?",id,animal));
        assertEquals(0,animal(staff,animal).get("status").asInt());
        var history=history(staff,animal);
        assertEquals(1,history.size());
        assertTrue(history.get(0).get("previousStatus").isNull());
        assertEquals(0,history.get(0).get("newStatus").asInt());
        staff.browser().call("POST",RESCUE+"/"+id+"/review",review(true,"")).expect(409);
    }

    @Test
    void rescueRejectsSelfApprovalAndPreservesRejectedHistoryOnNewSubmission() {
        long own=submit(staff,"D4 administrator submits");
        staff.browser().call("POST",RESCUE+"/"+own+"/review",review(true,"")).expect(403);
        staff.browser().call("POST",RESCUE+"/"+own+"/review",review(false,"合成拒绝")).expect(403);
        long rejected=submit(volunteer,"D4 to reject");
        staff.browser().call("POST",RESCUE+"/"+rejected+"/review",review(false," ")).expect(400);
        staff.browser().call("POST",RESCUE+"/"+rejected+"/review",review(false,"D4 合成驳回")).expect(200);
        assertEquals(0,scalar("SELECT COUNT(*) FROM ani_animal WHERE rescue_application_id=?",rejected));
        other.browser().multipart(RESCUE,request("D4 unauthorized retry",rejected),first).expect(404);
        long fresh=volunteer.browser().multipart(RESCUE,request("D4 retry",rejected),second).expect(201).get("id").asLong();
        assertEquals(rejected,rescue(volunteer,fresh).get("previousId").asLong());
        assertEquals("D4 合成驳回",rescue(volunteer,rejected).get("reviewComment").asText());
        volunteer.browser().multipart(RESCUE,request("D4 duplicate retry",rejected),first).expect(409);
    }

    @Test
    void concurrentApprovalOnlyCreatesOneArchive() {
        long id=submit(volunteer,"D4 concurrent review");
        var payload=review(true,"D4 concurrence");
        CompletableFuture<Integer> a=CompletableFuture.supplyAsync(() -> staff.browser().call("POST",RESCUE+"/"+id+"/review",payload).status());
        CompletableFuture<Integer> b=CompletableFuture.supplyAsync(() -> secondStaff.browser().call("POST",RESCUE+"/"+id+"/review",payload).status());
        assertEquals(Set.of(200,409),Set.of(a.join(),b.join()));
        assertEquals(1,scalar("SELECT COUNT(*) FROM ani_animal WHERE rescue_application_id=?",id));
        assertEquals(1,scalar("SELECT COUNT(*) FROM ani_status_log WHERE business_id=? AND business_type='ANI_RESCUE'",id));
    }

    @Test
    void earlyReviewWriteRollsBackWhenArchiveInsertFails() {
        long id=submit(volunteer,"D4 transactional collision");
        db.update("""
            INSERT INTO ani_animal(animal_no,rescue_application_id,animal_name,species_id,gender,
            rescue_time,rescue_location,health_description,status,created_by)
            SELECT ?,id,animal_name,species_id,gender,rescue_time,rescue_location,health_description,0,?
            FROM ani_rescue_application WHERE id=?
            ""","D4-probe-"+RUN,staff.id(),id);
        try {
            staff.browser().call("POST",RESCUE+"/"+id+"/review",review(true,"")).expect(500);
            assertEquals(0,rescue(volunteer,id).get("status").asInt());
            assertEquals(0,scalar("SELECT COUNT(*) FROM ani_photo WHERE rescue_application_id=? AND animal_id IS NOT NULL",id));
            assertEquals(0,scalar("SELECT COUNT(*) FROM ani_status_log WHERE business_id=? AND business_type='ANI_RESCUE'",id));
            assertEquals(0,scalar("SELECT COUNT(*) FROM sys_operation_log WHERE business_id=? AND business_type='ANI_RESCUE' AND operation_type='APPROVE_RESCUE'",id));
        } finally {
            db.update("DELETE FROM ani_animal WHERE animal_no=? AND rescue_application_id=?","D4-probe-"+RUN,id);
        }
        assertTrue(approve(staff,id)>0);
    }

    @Test
    void filesRejectFalseContentSizeAndPathAndRollbackStagedFiles() throws Exception {
        long before=filesCount();
        String title="D4 file rollback-"+RUN;
        volunteer.browser().multipart(RESCUE,request(title,null),first,
                new Upload("not-photo.png","synthetic text".getBytes())).expect(400);
        volunteer.browser().multipart(RESCUE,request(title,null),new Upload("../test-photo.png",first.bytes())).expect(400);
        volunteer.browser().multipart(RESCUE,request(title,null),new Upload("wrong.jpg",first.bytes())).expect(400);
        volunteer.browser().multipart(RESCUE,request(title,null),new Upload("big.png",new byte[5*1024*1024+1])).expect(413);
        assertEquals(before,filesCount());
        assertEquals(0,scalar("SELECT COUNT(*) FROM ani_rescue_application WHERE animal_name=?",title));
    }

    @Test
    void medicalTypesRequireReviewAndNeverChangeLifeStatus() {
        long animal=newAnimal("D4 medical types");
        for (String type:List.of("VACCINE","DEWORMING","STERILIZATION","TREATMENT")) {
            long id=volunteer.browser().multipart(MEDICAL,medicalData(animal,type,null)).expect(201).get("id").asLong();
            assertEquals(type,volunteer.browser().get(MEDICAL+"/"+id).expect(200).get("medicalType").asText());
            assertEquals(0,staff.browser().get(ANIMALS+"/"+animal+"/medical").expect(200).get("total").asInt());
        }
        long id=volunteer.browser().get(MEDICAL).expect(200).get("items").get(0).get("id").asLong();
        staff.browser().call("POST",MEDICAL+"/"+id+"/review",review(true,"")).expect(200);
        assertEquals(1,staff.browser().get(ANIMALS+"/"+animal+"/medical").expect(200).get("total").asInt());
        assertEquals(0,animal(staff,animal).get("status").asInt());
        assertEquals(1,history(staff,animal).size());
    }

    @Test
    void internalMedicalFileRequiresOwnerOrReviewerAndSupportsRejectRetry() {
        long animal=newAnimal("D4 internal credential");
        long id=volunteer.browser().multipart(MEDICAL,medicalData(animal,"TREATMENT",null),first).expect(201).get("id").asLong();
        long file=volunteer.browser().get(MEDICAL+"/"+id+"/attachments").expect(200).get(0).get("id").asLong();
        String fileUrl=PREFIX+"/medical-files/"+file;
        other.browser().get(fileUrl).expect(404);
        new Browser(url).get(fileUrl).expect(401);
        assertEquals(200,volunteer.browser().get(fileUrl).status());
        assertTrue(staff.browser().get(fileUrl).header("Content-Disposition").startsWith("attachment"));
        staff.browser().call("POST",MEDICAL+"/"+id+"/review",review(false,"")).expect(400);
        staff.browser().call("POST",MEDICAL+"/"+id+"/review",review(false,"D4 合成诊疗驳回")).expect(200);
        long later=volunteer.browser().multipart(MEDICAL,medicalData(animal,"TREATMENT",id),second).expect(201).get("id").asLong();
        assertEquals(id,volunteer.browser().get(MEDICAL+"/"+later).expect(200).get("previousId").asLong());
        assertEquals("D4 合成诊疗驳回",volunteer.browser().get(MEDICAL+"/"+id).expect(200).get("reviewComment").asText());
        staff.browser().call("POST",MEDICAL+"/"+later+"/review",review(true,"")).expect(200);
        other.browser().get(fileUrl).expect(404);
        assertFalse(staff.browser().get(MEDICAL+"/"+id+"/attachments").raw().contains("filePath"));
    }

    @Test
    void administratorsCannotReviewTheirOwnMedicalSubmissions() {
        long animal=newAnimal("D4 self medical");
        long id=staff.browser().multipart(MEDICAL,medicalData(animal,"DEWORMING",null)).expect(201).get("id").asLong();
        staff.browser().call("POST",MEDICAL+"/"+id+"/review",review(true,"")).expect(403);
        staff.browser().call("POST",MEDICAL+"/"+id+"/review",review(false,"合成原因")).expect(403);
        secondStaff.browser().call("POST",MEDICAL+"/"+id+"/review",review(true,"")).expect(200);
    }

    @Test
    void careIsImmediateScopedAndDoesNotChangeStateOrHistory() {
        long animal=newAnimal("D4 care");
        var data=new LinkedHashMap<String,Object>();
        data.put("animalId",animal);
        data.put("careTime",TIME);
        data.put("careContent","D4 合成养护");
        data.put("abnormal",true);
        volunteer.browser().call("POST",CARE,data).expect(400);
        data.put("abnormalDescription","D4 合成观察");
        volunteer.browser().call("POST",CARE,data).expect(201);
        data.put("abnormal",false);
        volunteer.browser().call("POST",CARE,data).expect(201);
        assertEquals(2,volunteer.browser().get(CARE+"?animal="+animal).expect(200).get("total").asInt());
        assertEquals(0,other.browser().get(CARE+"?animal="+animal).expect(200).get("total").asInt());
        assertEquals(1,staff.browser().get(CARE+"?abnormal=true&animal="+animal).expect(200).get("total").asInt());
        assertEquals(0,animal(staff,animal).get("status").asInt());
        assertEquals(1,history(staff,animal).size());
    }

    @Test
    void permittedStatusesRecordHistoryAndRejectManualAdoptionReturnAndResurrection() {
        long animal=newAnimal("D4 lifecycle");
        state(staff,animal,1).expect(200);
        state(staff,animal,2).expect(409);
        state(staff,animal,0).expect(200);
        state(staff,animal,3).expect(200);
        state(staff,animal,0).expect(409);
        assertEquals(3,animal(staff,animal).get("status").asInt());
        var history=history(staff,animal);
        assertEquals(4,history.size());
        assertEquals(3,history.get(0).get("newStatus").asInt());
        assertEquals(0,history.get(0).get("previousStatus").asInt());
        long adopted=newAnimal("D4 adopted fixture");
        db.update("UPDATE ani_animal SET status=2 WHERE id=?",adopted);
        state(staff,adopted,0).expect(409);
    }

    @Test
    void occupancyIsReadOnlyAndBlocksInconsistentManualStateChange() {
        long animal=newAnimal("D4 occupancy");
        state(staff,animal,1).expect(200);
        String marker="D4-adp-"+RUN;
        db.update("""
            INSERT INTO adp_application(application_no,animal_id,applicant_id,real_name,phone,address,
             living_environment,pet_experience,adoption_reason,commitment,status)
            VALUES(?,?,?,'合成姓名','00000000000','虚构地点','合成','合成','合成','合成',0)
            """,marker,animal,volunteer.id());
        Browser guest=new Browser(url);
        assertTrue(guest.get(PUBLIC+"/"+animal).expect(200).get("occupied").asBoolean());
        state(staff,animal,0).expect(409);
        state(staff,animal,3).expect(409);
        db.update("UPDATE adp_application SET status=5,finished_at=NOW(3),finish_reason='D4 合成结束' WHERE application_no=?",marker);
        assertFalse(guest.get(PUBLIC+"/"+animal).expect(200).get("occupied").asBoolean());
        long application=scalar("SELECT id FROM adp_application WHERE application_no=?",marker);
        db.update("INSERT INTO adp_home_visit(application_id,assigned_by,scheduled_at,status) VALUES(?,?,NOW(3),0)",application,staff.id());
        state(staff,animal,0).expect(409);
        db.update("UPDATE adp_home_visit SET status=5 WHERE application_id=?",application);
        state(staff,animal,0).expect(200);
        guest.get(PUBLIC+"/"+animal).expect(404);

        db.update("UPDATE ani_animal SET status=2 WHERE id=?",animal);
        db.update("UPDATE adp_application SET status=4 WHERE id=?",application);
        db.update("""
                INSERT INTO adp_relation(relation_no,application_id,animal_id,adopter_id,agreement_no,agreement_date,
                    adopted_at,status,created_by) VALUES(?,?,?,?,?,CURRENT_DATE(),NOW(3),1,?)
                ""","D4-rel-"+RUN,application,animal,volunteer.id(),"D4-agr-"+RUN,staff.id());
        long relation=scalar("SELECT id FROM adp_relation WHERE application_id=?",application);
        state(staff,animal,3).expect(409);
        db.update("UPDATE adp_relation SET status=2,ended_at=NOW(3),end_reason='synthetic closure' WHERE id=?",relation);
        db.update("INSERT INTO adp_followup(relation_id,assigned_by,planned_date,is_abnormal,status) VALUES(?,?,CURRENT_DATE(),0,0)",
                relation,staff.id());
        state(staff,animal,3).expect(409);
        assertEquals(2,animal(staff,animal).get("status").asInt());
    }

    @Test
    void publicOnlyExposesApprovedVisiblePhotoWhileAwaitingAndCoverIsUnique() {
        long source=submit(volunteer,"D4 safe public",first,second);
        long animal=approve(staff,source);
        Browser guest=new Browser(url);
        var photos=staff.browser().get(ANIMALS+"/"+animal+"/photos").expect(200);
        long a=photos.get(0).get("id").asLong(), b=photos.get(1).get("id").asLong();
        var settings=Map.of("sortOrder",2,"cover",true,"visible",true);
        staff.browser().call("PUT",ANIMALS+"/"+animal+"/photos/"+b,settings).expect(200);
        guest.get(PUBLIC+"/"+animal).expect(404);
        state(staff,animal,1).expect(200);
        assertEquals(b,guest.get(PUBLIC+"/"+animal).expect(200).get("photoId").asLong());
        assertTrue(guest.get(PUBLIC+"?species="+species+"&gender=1&size=100").expect(200).get("total").asLong()>0);
        var show=guest.get(PUBLIC+"/"+animal+"/photos");
        assertEquals(1,show.expect(200).size());
        assertFalse(show.raw().contains("fixture-"));
        assertEquals(200,guest.get("/api/public/animal-photos/"+b).status());
        guest.get("/api/public/animal-photos/"+a).expect(404);
        assertEquals(1,scalar("SELECT COUNT(*) FROM ani_photo WHERE animal_id=? AND is_cover=1",animal));
        String content=guest.get(PUBLIC+"/"+animal).raw();
        assertFalse(content.contains("rescueLocation"));
        assertFalse(content.contains("healthDescription"));
        assertFalse(content.contains("filePath"));
        state(staff,animal,0).expect(200);
        guest.get("/api/public/animal-photos/"+b).expect(404);
    }

    @Test
    void archiveEditIsScopedAndKeepsNumberSourceAndState() {
        long id=newAnimal("D4 immutable source");
        var before=animal(staff,id);
        volunteer.browser().call("PUT",ANIMALS+"/"+id,details("D4 editing volunteer")).expect(403);
        String editedName="D4 中文检索-"+RUN;
        var edit=new LinkedHashMap<>(details(editedName));
        edit.put("animalNo","not-an-animal-number");
        edit.put("rescueApplicationId",1L);
        edit.put("status",2);
        staff.browser().call("PUT",ANIMALS+"/"+id,edit).expect(200);
        var after=animal(staff,id);
        assertEquals(before.get("animalNo"),after.get("animalNo"));
        assertEquals(before.get("rescueApplicationId"),after.get("rescueApplicationId"));
        assertEquals(before.get("status"),after.get("status"));
        assertEquals(editedName,after.get("animalName").asText());
        String query=java.net.URLEncoder.encode(editedName,java.nio.charset.StandardCharsets.UTF_8);
        var filtered=staff.browser().get(ANIMALS+"?q="+query+"&species="+species+"&breed="+breed+"&status=0").expect(200);
        assertEquals(1,filtered.get("total").asInt());
        assertEquals(id,filtered.get("items").get(0).get("id").asLong());
    }

    @Test
    void archiveRescueDateFiltersIncludeBothDatesAndKeepPaginationCounts() {
        String name="D4 date filter-"+RUN;
        long id=newAnimal(name);
        String query=java.net.URLEncoder.encode(name,java.nio.charset.StandardCharsets.UTF_8);
        String path=ANIMALS+"?q="+query+"&species="+species+"&breed="+breed+"&status=0";
        var within=staff.browser().get(path+"&rescueFrom=2026-11-30&rescueTo=2026-11-30").expect(200);
        assertEquals(1,within.get("total").asInt());
        assertEquals(id,within.get("items").get(0).get("id").asLong());
        assertEquals(0,staff.browser().get(path+"&rescueTo=2026-11-29").expect(200).get("total").asInt());
        assertEquals(0,staff.browser().get(path+"&rescueFrom=2026-12-01").expect(200).get("total").asInt());
        staff.browser().get(path+"&rescueFrom=2026-12-01&rescueTo=2026-11-30").expect(400);
        staff.browser().get(path+"&rescueFrom=invalid").expect(400);
        new Browser(url).get(path+"&rescueFrom=2026-11-30").expect(401);
    }

    private record Member(long id,String name,Browser browser) {}
    private static Member user(String label,String role) {
        String name="d4_"+RUN+"_"+label;
        Browser browser=new Browser(url);
        long id=browser.call("POST","/api/auth/register",Map.of("username",name,"nickname",name,"password",PASS)).expect(201).get("id").asLong();
        if ("VOLUNTEER".equals(role)) {
            db.update("INSERT INTO vol_application(application_no,user_id,application_reason,status,reviewer_id,reviewed_at) "
                    +"VALUES(?,?,'synthetic D4 fixture',1,?,NOW(3))",name,id,staff.id());
            long qualification=scalar("SELECT id FROM vol_application WHERE application_no=?",name);
            db.update("INSERT INTO vol_profile(volunteer_no,user_id,application_id,joined_at,status) VALUES(?,?,?,NOW(3),1)",name,id,qualification);
        }
        if (role!=null) db.update("INSERT INTO sys_user_role(user_id,role_id) SELECT ?,id FROM sys_role WHERE role_code=?",id,role);
        return new Member(id,name,login(name));
    }
    private static Browser login(String name) {
        var browser=new Browser(url);
        browser.call("POST","/api/auth/login",Map.of("username",name,"password",PASS)).expect(200);
        return browser;
    }
    private static long dictionary(String type,String code) {
        return scalar("SELECT i.id FROM sys_dict_item i JOIN sys_dict_type t ON t.id=i.dict_type_id WHERE t.dict_code=? AND i.item_code=?",type,code);
    }
    private static long scalar(String sql,Object... values) { return db.queryForObject(sql,Long.class,values); }
    private static long submit(Member actor,String name,Upload... files) {
        return actor.browser().multipart(RESCUE,request(name,null),files.length==0 ? new Upload[]{first} : files).expect(201).get("id").asLong();
    }
    private static long newAnimal(String name) { return approve(staff,submit(volunteer,name)); }
    private static long approve(Member reviewer,long rescue) {
        return reviewer.browser().call("POST",RESCUE+"/"+rescue+"/review",review(true,"D4 合成审批")).expect(200).get("animalId").asLong();
    }
    private static JsonNode rescue(Member reader,long id) { return reader.browser().get(RESCUE+"/"+id).expect(200); }
    private static JsonNode animal(Member reader,long id) { return reader.browser().get(ANIMALS+"/"+id).expect(200); }
    private static JsonNode history(Member reader,long id) { return reader.browser().get(ANIMALS+"/"+id+"/history").expect(200).get("items"); }
    private static D2IntegrationTest.Result state(Member actor,long id,int status) {
        return actor.browser().call("POST",ANIMALS+"/"+id+"/status",Map.of("status",status,"reason","D4 合成状态说明"));
    }
    private static Map<String,Object> review(boolean approve,String reason) { return Map.of("approved",approve,"reason",reason); }
    private static Map<String,Object> request(String name,Long previous) {
        var data=new LinkedHashMap<String,Object>();
        data.put("details",details(name));
        if (previous!=null) data.put("previousId",previous);
        return data;
    }
    private static Map<String,Object> details(String name) {
        return Map.of("animalName",name,"speciesId",species,"breedId",breed,"gender",1,"rescueTime",TIME,
                "rescueLocation","D4 合成救助场地","healthDescription","D4 合成初始观察","personality","活泼");
    }
    private static Map<String,Object> medicalData(long id,String type,Long previous) {
        var data=new LinkedHashMap<String,Object>();
        data.put("animalId",id);
        data.put("medicalType",type);
        data.put("medicalTime",TIME);
        data.put("medicalTitle","D4 合成诊疗");
        data.put("medicalDescription","D4 合成诊疗描述");
        if ("VACCINE".equals(type)) data.put("vaccineTypeId",vaccine);
        if (previous!=null) data.put("previousId",previous);
        return data;
    }
    private static long filesCount() throws Exception {
        if (!Files.exists(storage)) return 0;
        try (var list=Files.walk(storage)) { return list.filter(Files::isRegularFile).count(); }
    }
}

