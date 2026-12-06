package com.rescue;

import static org.junit.jupiter.api.Assertions.*;

import com.rescue.D2IntegrationTest.Browser;
import com.rescue.D2IntegrationTest.Result;
import com.rescue.D2IntegrationTest.Upload;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Supplier;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.*;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.web.server.servlet.context.ServletWebServerApplicationContext;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.jdbc.core.JdbcTemplate;
import tools.jackson.databind.JsonNode;

class D5AdoptionIntegrationTest {
    private static final String SCHEMA="animal_rescue_system_d2_test_20261201";
    private static final String ME="/api/me/adoption", ADMIN="/api/admin/adoption", TASK="/api/adoption/tasks";
    private static final String APPS="/applications";
    private static final String PASSWORD="D5-fixture-"+UUID.randomUUID();
    private static final LocalDate DATE=LocalDate.now(ZoneId.of("Asia/Shanghai"));
    private static final String DAY=DATE.toString(), TIME=DAY+"T12:00";
    private static ConfigurableApplicationContext context;
    private static JdbcTemplate sql;
    private static String base;
    private static Member admin, independent, person, other, volunteer, substitute, guestAccount;
    private static long species;
    private static Upload picture;

    @BeforeAll
    static void start() throws Exception {
        assertEquals(SCHEMA,System.getenv("AR_DB_SCHEMA"));
        assertEquals("animal_rescue_d2_test",System.getenv("AR_DB_USER"));
        assertTrue(System.getenv("AR_UPLOAD_ROOT").endsWith("d4-test-uploads"));
        context=SpringApplication.run(AnimalRescueApplication.class,"--server.port=0","--spring.main.banner-mode=off");
        base="http://127.0.0.1:"+((ServletWebServerApplicationContext)context).getWebServer().getPort();
        sql=context.getBean(JdbcTemplate.class);
        assertEquals(SCHEMA,sql.queryForObject("SELECT DATABASE()",String.class));
        assertEquals(Integer.toString(D2IntegrationTest.TEST_PORT),sql.queryForObject("SELECT @@port",String.class));
        species=scalar("SELECT i.id FROM sys_dict_item i JOIN sys_dict_type t ON t.id=i.dict_type_id WHERE t.dict_code='ANIMAL_SPECIES' AND i.item_code='CAT'");
        admin=member("ADMIN",true);
        independent=member("ADMIN",false);
        person=member(null,true);
        other=member(null,true);
        guestAccount=member(null,false);
        volunteer=member("VOLUNTEER",true);
        substitute=member("VOLUNTEER",true);
        try (var buffer=new ByteArrayOutputStream()) {
            assertTrue(ImageIO.write(new BufferedImage(8,8,BufferedImage.TYPE_INT_RGB),"png",buffer));
            picture=new Upload("d5-synthetic.png",buffer.toByteArray());
        }
    }

    @AfterAll
    static void stop() { if (context!=null) context.close(); }

    @Test
    void verifiedApplicationUsesIdentitySnapshotAndEnforcesOwnerAndAnimalState() {
        long animal=animal(1);
        guestAccount.browser().multipart(ME+APPS,applyData(animal,null)).expect(403);
        person.browser().multipart(ME+APPS,applyData(animal(0),null)).expect(409);
        var data=new LinkedHashMap<>(applyData(animal,null));
        data.put("realName","尝试覆盖姓名");
        long id=person.browser().multipart(ME+APPS,data,picture).expect(201).get("id").asLong();
        assertEquals("D5 合成姓名",app(person,id).get("realName").asText());
        other.browser().get(ME+APPS+"/"+id).expect(404);
        other.browser().get(ME+"/attachments/application/"+id).expect(404);
        long file=person.browser().get(ME+"/attachments/application/"+id).expect(200).get(0).get("id").asLong();
        assertEquals(200,person.browser().get(ME+"/files/"+file).status());
        other.browser().get(ME+"/files/"+file).expect(404);
        assertTrue(new Browser(base).get("/api/public/animals/"+animal).expect(200).get("occupied").asBoolean());
        other.browser().multipart(ME+APPS,applyData(animal,null)).expect(409);
    }

    @Test
    void twoApplicantsRaceThenWithdrawalCancelsTaskAndReleasesSlot() {
        long animal=animal(1);
        var responses=race(()->person.browser().multipart(ME+APPS,applyData(animal,null)),
                ()->other.browser().multipart(ME+APPS,applyData(animal,null)));
        assertEquals(Set.of(201,409),Set.of(responses.get(0).status(),responses.get(1).status()));
        Member winner=responses.get(0).status()==201 ? person : other;
        Member later=winner==person ? other : person;
        long id=scalar("SELECT id FROM adp_application WHERE active_animal_id=?",animal);
        review(admin,id,1,true).expect(200);
        long task=assign(id,volunteer);
        withdraw(winner,id).expect(200);
        assertEquals(6,state(id));
        assertEquals(5,taskState("adp_home_visit",task));
        assertFalse(new Browser(base).get("/api/public/animals/"+animal).expect(200).get("occupied").asBoolean());
        assertTrue(apply(later,animal)>0);
    }

    @Test
    void allThreeStagesCanRejectAndReapplicationRetainsOriginalHistory() {
        for (int stage=1;stage<=3;stage++) {
            long animal=animal(1);
            long id=apply(person,animal);
            if (stage>=2) {
                review(admin,id,1,true).expect(200);
                home(volunteer,assign(id,volunteer)).expect(200);
            }
            if (stage==3) review(admin,id,2,true).expect(200);
            review(admin,id,stage,false).expect(200);
            assertEquals(5,state(id));
            assertEquals(stage,person.browser().get(ME+APPS+"/"+id+"/reviews").expect(200).size());
            assertEquals("D5 合成审核意见",app(person,id).get("finishReason").asText());
            long retry=person.browser().multipart(ME+APPS,applyData(animal,id)).expect(201).get("id").asLong();
            assertEquals(id,app(person,retry).get("previousId").asLong());
            assertEquals(0,state(retry));
            withdraw(person,retry).expect(200);
            assertTrue(apply(other,animal)>0);
        }
    }

    @Test
    void rejectsJumpRepeatIncompleteAndApplicantSelfReview() {
        long id=apply(admin,animal(1));
        review(admin,id,1,true).expect(403);
        review(admin,id,1,false).expect(403);
        review(independent,id,3,true,picture).expect(409);
        sql.update("UPDATE adp_application SET commitment=' ' WHERE id=?",id);
        review(independent,id,1,true).expect(409);
        assertEquals(0,state(id));
        independent.browser().multipart(ADMIN+APPS+"/"+id+"/review/1",Map.of("approved",false,"reason"," ")).expect(400);
        review(independent,id,1,false).expect(200);
        review(independent,id,1,false).expect(409);
    }

    @Test
    void houseTaskScopesPrivacyAndUsesActualSubmitterForSelfReview() {
        long id=apply(person,animal(1));
        review(admin,id,1,true).expect(200);
        admin.browser().call("POST",ADMIN+APPS+"/"+id+"/home",homePlan(guestAccount.id())).expect(409);
        admin.browser().call("POST",ADMIN+APPS+"/"+id+"/home",homePlan(person.id())).expect(403);
        long task=assign(id,admin);
        var detail=admin.browser().get(TASK+"/homes/"+task);
        detail.expect(200);
        assertFalse(detail.raw().contains("D5合成地址"));
        assertFalse(detail.raw().contains("00000000000"));
        assertFalse(detail.raw().contains("applicantId"));
        volunteer.browser().get(TASK+"/homes/"+task).expect(404);
        home(admin,task).expect(200);
        long proof=admin.browser().get(TASK+"/attachments/home/"+task).expect(200).get(0).get("id").asLong();
        assertEquals(200,admin.browser().get(TASK+"/files/"+proof).status());
        volunteer.browser().get(TASK+"/files/"+proof).expect(404);
        person.browser().get(ME+"/files/"+proof).expect(403);
        assertEquals(200,independent.browser().get(ADMIN+"/files/"+proof).status());
        review(admin,id,2,true).expect(403);
        review(admin,id,2,false).expect(403);
        review(independent,id,2,true).expect(200);
        assertEquals(3,state(id));
    }

    @Test
    void fullApprovalWritesAgreementRelationshipAndAnimalHistory() {
        long animal=animal(1), id=toAgreement(person,animal);
        review(admin,id,3,true).expect(400);
        assertEquals(3,state(id));
        assertEquals(2,scalar("SELECT COUNT(*) FROM adp_review WHERE application_id=?",id));
        assertEquals(0,scalar("SELECT COUNT(*) FROM adp_relation WHERE application_id=?",id));
        long relation=finalize(id);
        assertEquals(4,state(id));
        assertEquals(2,life(animal));
        assertEquals(1,scalar("SELECT COUNT(*) FROM ani_status_log WHERE animal_id=? AND new_status=2 AND business_id=?",animal,relation));
        assertEquals(3,person.browser().get(ME+APPS+"/"+id+"/reviews").expect(200).size());
        assertEquals(1,person.browser().get(ME+"/attachments/relation/"+relation).expect(200).size());
        other.browser().get(ME+"/relations/"+relation).expect(404);
        new Browser(base).get("/api/public/animals/"+animal).expect(404);
        review(admin,id,3,true,picture).expect(409);
    }

    @Test
    void duplicateAgreementRollsBackFinalReviewAndKeepsSlot() {
        long source=toAgreement(person,animal(1));
        String code=key("DUP");
        finalWith(admin,source,code).expect(200);
        long secondAnimal=animal(1), second=toAgreement(other,secondAnimal);
        finalWith(admin,second,code).expect(409);
        assertEquals(3,state(second));
        assertEquals(1,life(secondAnimal));
        assertEquals(0,scalar("SELECT COUNT(*) FROM adp_relation WHERE application_id=?",second));
        assertEquals(2,scalar("SELECT COUNT(*) FROM adp_review WHERE application_id=?",second));
    }

    @Test
    void reassignmentRejectsFormerExecutorAndPreservesHistory() {
        long id=apply(person,animal(1));
        review(admin,id,1,true).expect(200);
        long task=assign(id,volunteer);
        assertEquals(task,assign(id,substitute));
        volunteer.browser().get(TASK+"/homes/"+task).expect(404);
        home(volunteer,task).expect(404);
        home(substitute,task).expect(200);
        assertTrue(admin.browser().get(ADMIN+"/homes/"+task+"/history").raw().contains("REASSIGN"));
        assertEquals(2,state(id));
    }

    @Test
    void followupReturnForChangesPreservesReviewAndEstablishedRelationship() {
        long animal=animal(1), id=toAgreement(person,animal), relation=finalize(id);
        admin.browser().call("POST",ADMIN+"/relations/"+relation+"/followups",followPlan(person.id())).expect(403);
        long task=plan(relation,admin);
        follow(admin,task).expect(200);
        long file=admin.browser().get(TASK+"/attachments/followup/"+task).expect(200).get(0).get("id").asLong();
        substitute.browser().get(TASK+"/files/"+file).expect(404);
        assertEquals(200,independent.browser().get(ADMIN+"/files/"+file).status());
        followReview(admin,task,false).expect(403);
        followReview(admin,task,true).expect(403);
        followReview(independent,task,false).expect(200);
        assertEquals(1,relationState(relation));
        assertEquals(2,life(animal));
        follow(admin,task).expect(200);
        followReview(independent,task,true).expect(200);
        assertEquals(3,taskState("adp_followup",task));
        var events=independent.browser().get(ADMIN+"/followups/"+task+"/history");
        JsonNode history=events.expect(200);
        assertTrue(events.raw().contains("REQUEST_CHANGES"));
        assertTrue(events.raw().contains("APPROVE"));
        assertTrue(events.raw().contains("合成回访内容"));
        var uploads=new java.util.HashSet<Long>();
        for (JsonNode event : history) {
            if (event.get("eventCode").asText().equals("SUBMIT")) {
                assertTrue(uploads.add(new tools.jackson.databind.json.JsonMapper().readTree(event.get("snapshot").asText())
                        .get("attachmentIds").get(0).asLong()));
            }
        }
        assertEquals(2,uploads.size());
        assertEquals(1,relationState(relation));
    }

    @Test
    void adoptionBlacklistTerminatesOnlyPendingApplicationsAndCanBeReleased() {
        Member target=member("VOLUNTEER",true);
        long existing=finalize(toAgreement(target,animal(1)));
        long another=animal(1), id=apply(target,another);
        review(admin,id,1,true).expect(200);
        long h=assign(id,substitute);
        long block=block(target).expect(201).asLong();
        assertEquals(7,state(id));
        assertEquals(5,taskState("adp_home_visit",h));
        assertEquals(1,relationState(existing));
        assertTrue(target.browser().get("/api/auth/session").raw().contains("VOLUNTEER"));
        target.browser().multipart(ME+APPS,applyData(another,null)).expect(403);
        admin.browser().call("POST",ADMIN+"/blacklist/"+block+"/release",Map.of("reason","D5 合成解除")).expect(200);
        assertEquals(7,state(id));
        assertTrue(apply(target,another)>0);
    }

    @Test
    void returnAndDeathCloseRelationsOrApplicationsAndPreserveHistory() {
        long animal=animal(1), id=toAgreement(person,animal), relation=finalize(id);
        long pending=plan(relation,volunteer);
        giveBack(relation).expect(200);
        assertEquals(2,relationState(relation));
        assertEquals(0,life(animal));
        assertEquals(5,taskState("adp_followup",pending));
        assertEquals(4,state(id));
        assertEquals(relation,person.browser().get(ME+"/relations/"+relation).expect(200).get("id").asLong());
        long sick=animal(1), app=apply(other,sick);
        review(admin,app,1,true).expect(200);
        long task=assign(app,volunteer);
        incident(sick,0).expect(200);
        assertEquals(0,life(sick));
        assertEquals(7,state(app));
        assertEquals(5,taskState("adp_home_visit",task));
        long beforeAdoption=animal(1), pendingApp=apply(other,beforeAdoption);
        incident(beforeAdoption,3).expect(200);
        assertEquals(7,state(pendingApp));
        long dead=animal(1), ended=finalize(toAgreement(other,dead));
        long follow=plan(ended,volunteer);
        incident(dead,3).expect(200);
        assertEquals(3,life(dead));
        assertEquals(3,relationState(ended));
        assertEquals(5,taskState("adp_followup",follow));
    }

    @Test
    void finalApprovalRacesWithWithdrawalWithoutLeavingOrphanRelation() {
        long animal=animal(1), id=toAgreement(person,animal);
        var results=race(()->finalWith(admin,id,key("A")),()->withdraw(person,id));
        assertEquals(Set.of(200,409),Set.of(results.get(0).status(),results.get(1).status()));
        assertConsistent(id,animal,6,1);
    }

    @Test
    void finalApprovalRacesWithIllnessUnderSameAnimalLock() {
        long animal=animal(1), id=toAgreement(person,animal);
        var results=race(()->finalWith(admin,id,key("S")),()->incident(animal,0));
        assertEquals(Set.of(200,409),Set.of(results.get(0).status(),results.get(1).status()));
        assertConsistent(id,animal,7,0);
    }

    @Test
    void finalApprovalRacesWithBlacklistWithoutOverridingEitherOutcome() {
        Member candidate=member(null,true);
        long animal=animal(1), id=toAgreement(candidate,animal);
        var results=race(()->finalWith(admin,id,key("B")),()->block(candidate));
        assertEquals(201,results.get(1).status());
        assertTrue(Set.of(200,403,409).contains(results.get(0).status()));
        assertConsistent(id,animal,7,1);
        assertEquals(1,scalar("SELECT COUNT(*) FROM adp_blacklist WHERE active_user_id=?",candidate.id()));
    }

    @Test
    void duplicateFinalApprovalAndTaskReassignmentRaceDoNotDoubleApply() {
        long animal=animal(1), id=toAgreement(person,animal);
        var approvals=race(()->finalWith(admin,id,key("R")),()->finalWith(independent,id,key("R")));
        assertEquals(Set.of(200,409),Set.of(approvals.get(0).status(),approvals.get(1).status()));
        assertEquals(1,scalar("SELECT COUNT(*) FROM adp_relation WHERE application_id=?",id));
        long next=apply(person,animal(1));
        review(admin,next,1,true).expect(200);
        long task=assign(next,volunteer);
        var race=race(()->home(volunteer,task),()->admin.browser().call("POST",ADMIN+APPS+"/"+next+"/home",homePlan(substitute.id())));
        assertEquals(1,race.stream().filter(result->result.status()==200).count());
        assertEquals(race.get(0).status()==200 ? 2 : 1,state(next));
    }

    @Test
    void volunteerRevocationRacesWithSubmissionAndSupportsReassignment() {
        Member executor=member("VOLUNTEER",true);
        long app=apply(person,animal(1));
        review(admin,app,1,true).expect(200);
        long task=assign(app,executor);
        long relation=finalize(toAgreement(other,animal(1)));
        long follow=plan(relation,executor);
        long profile=scalar("SELECT id FROM vol_profile WHERE user_id=?",executor.id());
        var result=race(()->home(executor,task),()->admin.browser().call("POST","/api/admin/volunteer/profiles/"+profile+"/revoke",
                Map.of("reason","D5 合成撤权")));
        assertEquals(200,result.get(1).status());
        assertEquals(0,scalar("SELECT COUNT(*) FROM adp_home_visit WHERE id=? AND volunteer_id IS NOT NULL",task));
        assertEquals(0,taskState("adp_followup",follow));
        executor.browser().get(TASK+"/homes/"+task).expect(401);
        if (result.get(0).status()==200) {
            assertEquals(2,state(app));
            assertEquals(2,taskState("adp_home_visit",task));
            review(admin,app,2,true).expect(200);
        } else {
            assertTrue(Set.of(401,403,404).contains(result.get(0).status()));
            assertEquals(task,assign(app,substitute));
            home(substitute,task).expect(200);
        }
        admin.browser().call("POST",ADMIN+"/followups/"+follow+"/assign",followPlan(substitute.id())).expect(200);
        follow(substitute,follow).expect(200);
        assertTrue(admin.browser().get(ADMIN+"/followups/"+follow+"/history").raw().contains("QUALIFICATION_REVOKED"));
    }

    @Test
    void returnRacingWithFollowupApprovalLeavesReviewedOrCancelledHistory() {
        long animal=animal(1), relation=finalize(toAgreement(person,animal));
        long task=plan(relation,volunteer);
        follow(volunteer,task).expect(200);
        var results=race(()->giveBack(relation),()->followReview(independent,task,true));
        assertEquals(200,results.get(0).status());
        assertTrue(Set.of(200,409).contains(results.get(1).status()));
        assertEquals(results.get(1).status()==200 ? 3 : 5,taskState("adp_followup",task));
        assertEquals(0,life(animal));
    }

    private static List<Result> race(Supplier<Result> first,Supplier<Result> second) {
        var gate=new java.util.concurrent.CountDownLatch(1);
        var a=CompletableFuture.supplyAsync(()->launch(gate,first));
        var b=CompletableFuture.supplyAsync(()->launch(gate,second));
        gate.countDown();
        return List.of(a.join(),b.join());
    }
    private static Result launch(java.util.concurrent.CountDownLatch gate,Supplier<Result> call) {
        try { gate.await(); return call.get(); } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt(); throw new AssertionError("fixture interrupted");
        }
    }
    private static void assertConsistent(long id,long animal,int terminal,int nonAdopted) {
        if (state(id)==4) {
            assertEquals(2,life(animal));
            assertEquals(1,scalar("SELECT COUNT(*) FROM adp_relation WHERE application_id=?",id));
        } else {
            assertEquals(terminal,state(id));
            assertEquals(nonAdopted,life(animal));
            assertEquals(0,scalar("SELECT COUNT(*) FROM adp_relation WHERE application_id=?",id));
        }
    }
    private record Member(long id,String name,Browser browser) {}
    private static Member member(String role,boolean identity) {
        String name="d5_"+UUID.randomUUID().toString().replace("-","").substring(0,14);
        Browser browser=new Browser(base);
        long id=browser.call("POST","/api/auth/register",Map.of("username",name,"nickname",name,"password",PASSWORD)).expect(201).get("id").asLong();
        if ("VOLUNTEER".equals(role)) {
            sql.update("INSERT INTO vol_application(application_no,user_id,application_reason,status,reviewer_id,reviewed_at) "
                +"VALUES(?,?,'D5 synthetic qualification',1,?,NOW(3))",name,id,admin.id());
            long a=scalar("SELECT id FROM vol_application WHERE application_no=?",name);
            sql.update("INSERT INTO vol_profile(volunteer_no,user_id,application_id,joined_at,status) VALUES(?,?,?,NOW(3),1)",name,id,a);
        }
        if (role!=null) sql.update("INSERT INTO sys_user_role(user_id,role_id) SELECT ?,id FROM sys_role WHERE role_code=?",id,role);
        browser.call("POST","/api/auth/login",Map.of("username",name,"password",PASSWORD)).expect(200);
        if (identity) browser.call("POST","/api/me/identity",Map.of("realName","D5 合成姓名","idNumber",syntheticId())).expect(200);
        return new Member(id,name,browser);
    }
    private static String syntheticId() {
        var random=ThreadLocalRandom.current();
        String prefix="979999"+"%04d%02d%02d%03d".formatted(random.nextInt(1880,2005),random.nextInt(1,13),random.nextInt(1,29),random.nextInt(1,1000));
        int[] w={7,9,10,5,8,4,2,1,6,3,7,9,10,5,8,4,2};
        int checksum=0;
        for (int i=0;i<w.length;i++) checksum+=(prefix.charAt(i)-'0')*w[i];
        return prefix+"10X98765432".charAt(checksum%11);
    }
    private static long animal(int status) {
        String no=key("D5ANI"), rescue=key("D5RES");
        sql.update("INSERT INTO ani_rescue_application(application_no,applicant_id,animal_name,species_id,gender,rescue_time,rescue_location,"
            +"health_description,status,reviewer_id,reviewed_at) VALUES(?,?,?, ?,0,NOW(3),'synthetic','synthetic',1,?,NOW(3))",
                rescue,volunteer.id(),no,species,admin.id());
        long source=scalar("SELECT id FROM ani_rescue_application WHERE application_no=?",rescue);
        sql.update("INSERT INTO ani_animal(animal_no,rescue_application_id,animal_name,species_id,gender,rescue_time,rescue_location,status,created_by) "
            +"VALUES(?,?,?, ?,0,NOW(3),'synthetic',?,?)",no,source,no,species,status,admin.id());
        return scalar("SELECT id FROM ani_animal WHERE animal_no=?",no);
    }
    private static Map<String,Object> applyData(long animal,Long previous) {
        var result=new LinkedHashMap<String,Object>(Map.of("animalId",animal,"phone","00000000000","address","D5合成地址",
            "environment","D5 合成居住环境","experience","D5 合成经验","reason","D5 合成申请","commitment","D5 合成承诺"));
        if (previous!=null) result.put("previousId",previous);
        return result;
    }
    private static long apply(Member user,long animal) {
        return user.browser().multipart(ME+APPS,applyData(animal,null)).expect(201).get("id").asLong();
    }
    private static Result review(Member user,long app,int stage,boolean approved,Upload... files) {
        return user.browser().multipart(ADMIN+APPS+"/"+app+"/review/"+stage,
                Map.of("approved",approved,"reason","D5 合成审核意见","agreementNo",key("AGR"),"agreementDate",DAY),files);
    }
    private static Result finalWith(Member user,long app,String code) {
        return user.browser().multipart(ADMIN+APPS+"/"+app+"/review/3",
                Map.of("approved",true,"reason","D5 合成协议审核","agreementNo",code,"agreementDate",DAY),picture);
    }
    private static long toAgreement(Member user,long animal) {
        long id=apply(user,animal);
        review(admin,id,1,true).expect(200); home(volunteer,assign(id,volunteer)).expect(200);
        review(admin,id,2,true).expect(200); return id;
    }
    private static long finalize(long app) { return finalWith(admin,app,key("AGR")).expect(200).asLong(); }
    private static long assign(long application,Member executor) {
        return admin.browser().call("POST",ADMIN+APPS+"/"+application+"/home",homePlan(executor.id())).expect(200).asLong();
    }
    private static Map<String,Object> homePlan(long executor) {
        return Map.of("assignee",executor,"scheduledAt",TIME,"reason","D5 合成家访分工");
    }
    private static Map<String,Object> followPlan(long executor) {
        return Map.of("assignee",executor,"plannedDate",DAY,"reason","D5 合成回访分工");
    }
    private static Result home(Member executor,long task) {
        return executor.browser().multipart(TASK+"/homes/"+task+"/submit",Map.of("visitAt",TIME,"content","D5 合成家访",
                "environment","D5 合成家庭照护","recommendation",1),picture);
    }
    private static Result follow(Member executor,long task) {
        return executor.browser().multipart(TASK+"/followups/"+task+"/submit",Map.of("actualDate",DAY,"condition","D5 合成生活",
                "content","D5 合成回访内容","abnormal",false),picture);
    }
    private static Result followReview(Member actor,long task,boolean approved) {
        return actor.browser().call("POST",ADMIN+"/followups/"+task+"/review",Map.of("approved",approved,"reason","D5 合成评语"));
    }
    private static long plan(long relation,Member executor) {
        return admin.browser().call("POST",ADMIN+"/relations/"+relation+"/followups",followPlan(executor.id())).expect(201).asLong();
    }
    private static Result block(Member target) {
        return admin.browser().call("POST",ADMIN+"/blacklist",Map.of("userId",target.id(),"reason","D5 合成限制原因"));
    }
    private static Result withdraw(Member actor,long id) {
        return actor.browser().call("POST",ME+APPS+"/"+id+"/withdraw",Map.of("reason","D5 合成撤回"));
    }
    private static Result incident(long animal,int state) {
        return independent.browser().call("POST",ADMIN+"/animals/"+animal+"/incident",Map.of("status",state,"reason","D5 合成动物事件"));
    }
    private static Result giveBack(long relation) {
        return admin.browser().call("POST",ADMIN+"/relations/"+relation+"/return",Map.of("reason","D5 合成退养"));
    }
    private static JsonNode app(Member actor,long id) { return actor.browser().get(ME+APPS+"/"+id).expect(200); }
    private static long state(long id) { return scalar("SELECT status FROM adp_application WHERE id=?",id); }
    private static long life(long id) { return scalar("SELECT status FROM ani_animal WHERE id=?",id); }
    private static long relationState(long id) { return scalar("SELECT status FROM adp_relation WHERE id=?",id); }
    private static long taskState(String table,long id) { return scalar("SELECT status FROM "+table+" WHERE id=?",id); }
    private static long scalar(String query,Object... args) { return sql.queryForObject(query,Long.class,args); }
    private static String key(String prefix) { return prefix+"-"+UUID.randomUUID(); }
}

