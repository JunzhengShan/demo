package com.rescue;

import static org.junit.jupiter.api.Assertions.*;

import com.rescue.D2IntegrationTest.Browser;
import com.rescue.D2IntegrationTest.Result;
import com.rescue.common.Problem;
import com.rescue.dto.VolunteerRequests;
import com.rescue.service.VolunteerService;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Supplier;
import org.junit.jupiter.api.*;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.web.server.servlet.context.ServletWebServerApplicationContext;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import tools.jackson.databind.JsonNode;

class D3VolunteerIntegrationTest {
    private static final String TEST_SCHEMA = "animal_rescue_system_d2_test_20261201";
    private static final String PASSWORD = "D3-test-" + UUID.randomUUID();
    private static final String RUN = UUID.randomUUID().toString().substring(0,8);
    private static final String ME = "/api/me/volunteer";
    private static final String MINE = ME + "/applications";
    private static final String ADMIN = "/api/admin/volunteer";
    private static final String APPS = ADMIN + "/applications";
    private static final String PROFILES = ADMIN + "/profiles";
    private static ConfigurableApplicationContext app;
    private static JdbcTemplate db;
    private static String origin;
    private static Member reviewer;

    @BeforeAll
    static void boot() {
        assertEquals(TEST_SCHEMA,System.getenv("AR_DB_SCHEMA"),"D3 tests require the isolated schema");
        assertEquals("animal_rescue_d2_test",System.getenv("AR_DB_USER"),"D3 tests require the test account");
        app = SpringApplication.run(AnimalRescueApplication.class,"--server.port=0","--spring.main.banner-mode=off");
        origin = "http://127.0.0.1:" + ((ServletWebServerApplicationContext) app).getWebServer().getPort();
        db = app.getBean(JdbcTemplate.class);
        assertEquals(TEST_SCHEMA,db.queryForObject("SELECT DATABASE()",String.class));
        assertEquals(Integer.toString(D2IntegrationTest.TEST_PORT),db.queryForObject("SELECT @@port",String.class));
        assertEquals(0L,count("SELECT COUNT(*) FROM vol_qualification_revocation WHERE id=0"));
        reviewer = member("reviewer",false);
        db.update("INSERT INTO sys_user_role(user_id,role_id) SELECT ?,id FROM sys_role WHERE role_code='ADMIN'",reviewer.id());
    }

    @AfterAll
    static void stop() { if (app != null) app.close(); }

    @Test
    void identifiedUserAppliesForSelfAndSeesPendingDetails() {
        Member member = member("apply",true);
        Member other = member("other",true);
        var saved = member.browser().call("POST",MINE,Map.of("reason","D3 合成申请",
                "experience","D3 合成经历","userId",other.id())).expect(201);
        assertEquals(member.id(),saved.get("userId").asLong());
        assertTrue(saved.get("applicationNo").asText().matches("VA-[a-f0-9]{32}"));
        assertEquals(0,saved.get("status").asInt());
        var item = member.browser().get(MINE + "/" + saved.get("id").asLong()).expect(200);
        assertEquals("D3 合成经历",item.get("experience").asText());
        var state = member.browser().get(ME+"/qualification").expect(200);
        assertEquals("PENDING",state.get("state").asText());
        assertFalse(state.get("canApply").asBoolean());
        assertEquals(1,member.browser().get(MINE).expect(200).get("total").asInt());
        other.browser().get(MINE + "/" + saved.get("id").asLong()).expect(404);
        assertEquals(0,other.browser().get(MINE+"?owner="+member.id()).expect(200).get("total").asInt());
    }

    @Test
    void refusesUnidentifiedAndDisabledAccounts() {
        Member unverified = member("unverified",false);
        assertFalse(unverified.browser().get(ME+"/qualification").expect(200).get("canApply").asBoolean());
        unverified.browser().call("POST",MINE,form()).expect(403);
        Member disabled = member("disabled",true);
        admin().call("PATCH","/api/admin/users/"+disabled.id()+"/status",Map.of("status",0)).expect(200);
        disabled.browser().call("POST",MINE,form()).expect(401);
        assertEquals(0L,count("SELECT COUNT(*) FROM vol_application WHERE user_id=?",disabled.id()));
    }

    @Test
    void rejectsDuplicatePendingApplication() {
        Member member = member("duplicate",true);
        submit(member);
        member.browser().call("POST",MINE,form()).expect(409);
        assertEquals(1L,count("SELECT COUNT(*) FROM vol_application WHERE pending_user_id=?",member.id()));
    }

    @Test
    void concurrentApplicationIsUniqueAcrossTwoSessions() {
        Member member = member("conapply",true);
        Browser second = login(member.name());
        race(Set.of(201,409),() -> member.browser().call("POST",MINE,form()),
                () -> second.call("POST",MINE,form()));
        assertEquals(1L,count("SELECT COUNT(*) FROM vol_application WHERE pending_user_id=?",member.id()));
    }

    @Test
    void approvalCreatesProfileGrantsRoleAndRefreshesAllSessions() {
        Member member = member("approved",true);
        Browser second = login(member.name());
        long id = submit(member);
        long before = version(member);
        var checked = approve(admin(),id).expect(200);
        assertEquals(1,checked.get("status").asInt());
        assertFalse(checked.get("reviewerName").isNull());
        assertFalse(checked.get("reviewedAt").isNull());
        assertEquals(before+1,version(member));
        member.browser().get("/api/volunteer/profile").expect(401);
        second.get("/api/me").expect(401);

        Browser refreshed = login(member.name());
        var profile = refreshed.get("/api/volunteer/profile").expect(200);
        assertTrue(profile.get("volunteerNo").asText().matches("VOL-[a-f0-9]{32}"));
        assertEquals(id,profile.get("applicationId").asLong());
        var session = refreshed.get("/api/auth/session").expect(200);
        assertEquals(Set.of("ADOPTER","DONOR","VOLUNTEER"),values(session.get("roles")));
        Set<String> effective = values(session.get("permissions"));
        assertTrue(effective.containsAll(Set.of("adoption:apply","inventory:read","volunteer:record:own")));
        assertFalse(effective.contains("adoption:review"));
        assertFalse(effective.contains("inventory:outbound:review"));
        assertFalse(effective.contains("system:user:manage"));
        refreshed.get(APPS).expect(403);
        refreshed.get("/api/admin/users").expect(403);
        refreshed.call("POST",MINE,form()).expect(409);
        assertEquals(1L,roleCount(member));
    }

    @Test
    void rejectionRequiresReasonAndAllowsAnotherApplication() {
        Member member = member("reject",true);
        long id = submit(member);
        Browser a = admin();
        a.call("POST",reviewPath(id),Map.of("approved",false,"comment","  ")).expect(400);
        a.call("POST",reviewPath(id),Map.of("approved",false,"comment","D3 合成驳回原因")).expect(200);
        var old = member.browser().get(MINE+"/"+id).expect(200);
        assertEquals(2,old.get("status").asInt());
        assertEquals("D3 合成驳回原因",old.get("reviewComment").asText());
        assertEquals(0L,count("SELECT COUNT(*) FROM vol_profile WHERE user_id=?",member.id()));
        assertEquals(0L,roleCount(member));
        assertNotEquals(id,submit(member));
        assertEquals(2,member.browser().get(MINE).expect(200).get("total").asInt());
        assertEquals(2,member.browser().get(MINE+"/"+id).expect(200).get("status").asInt());
        assertEquals(1,a.get(APPS+"?q="+member.name()+"&reviewed=true").expect(200).get("total").asInt());
        assertEquals(1,a.get(APPS+"?q="+member.name()+"&status=0").expect(200).get("total").asInt());
    }

    @Test
    void concurrentAndRepeatedReviewMutateTheApplicationOnce() {
        Member member = member("race",true);
        long id = submit(member);
        Browser a = admin(), b = admin();
        long before = version(member);
        race(Set.of(200,409),() -> approve(a,id),() -> approve(b,id));
        approve(a,id).expect(409);
        assertEquals(before+1,version(member));
        assertEquals(1L,roleCount(member));
        assertEquals(1L,count("SELECT COUNT(*) FROM vol_profile WHERE user_id=?",member.id()));
        assertEquals(1L,count("SELECT COUNT(*) FROM sys_operation_log WHERE business_type='VOL_APPLICATION' "
                + "AND business_id=? AND operation_type='APPROVE_VOL_APPLICATION' AND result=1",id));
    }

    @Test
    void administratorCannotReviewOwnApplication() {
        Member member = member("ownreview",true);
        db.update("INSERT INTO sys_user_role(user_id,role_id) SELECT ?,id FROM sys_role WHERE role_code='ADMIN'",member.id());
        long id = submit(member);
        approve(member.browser(),id).expect(403);
        member.browser().call("POST",reviewPath(id),Map.of("approved",false,"comment","D3 合成意见")).expect(403);
        assertEquals(0,member.browser().get(MINE+"/"+id).expect(200).get("status").asInt());
    }

    @Test
    void serviceRequiresCurrentAdministratorPermissionForQualificationChanges() {
        Member member = member("review-authority",true);
        Member operator = member("unassigned",false);
        long id = submit(member);
        var service = app.getBean(VolunteerService.class);
        Problem denied = assertThrows(Problem.class,
                () -> service.review(operator.id(),id,new VolunteerRequests.Review(true,null)));
        assertEquals(HttpStatus.FORBIDDEN,denied.status());
        assertEquals(0,member.browser().get(MINE+"/"+id).expect(200).get("status").asInt());
        approve(admin(),id).expect(200);
        long profile = count("SELECT id FROM vol_profile WHERE user_id=?",member.id());
        Problem revokeDenied = assertThrows(Problem.class,
                () -> service.revoke(operator.id(),profile,new VolunteerRequests.Revoke("合成取消原因")));
        assertEquals(HttpStatus.FORBIDDEN,revokeDenied.status());
        assertEquals(1L,roleCount(member));
    }

    @Test
    void incompleteHistoricalApplicationCanBeRejectedButNotApproved() {
        Member member = member("incomplete",true);
        long id = submit(member);
        db.update("UPDATE vol_application SET application_reason=' ' WHERE id=?",id);
        Browser a = admin();
        approve(a,id).expect(409);
        assertEquals(0,member.browser().get(MINE+"/"+id).expect(200).get("status").asInt());
        assertEquals(0L,roleCount(member));
        a.call("POST",reviewPath(id),Map.of("approved",false,"comment","请补充申请原因")).expect(200);
    }

    @Test
    void applicantCannotReviewOrBypassQualificationThroughRoleAssignment() {
        Member member = member("bypass",true);
        long id = submit(member);
        approve(member.browser(),id).expect(403);
        String grants = "/api/admin/users/" + member.id() + "/roles";
        member.browser().call("POST",grants,Map.of("roleCode","VOLUNTEER")).expect(403);
        Browser a = admin();
        a.call("POST",grants,Map.of("roleCode","VOLUNTEER")).expect(403);
        a.call("DELETE",grants+"/VOLUNTEER",null).expect(403);
        assertEquals(0L,roleCount(member));
    }

    @Test
    void revocationInvalidatesSessionsAndKeepsPublicRoles() {
        Member member = member("revoked",true);
        long id = submit(member);
        Browser a = admin();
        approve(a,id).expect(200);
        Browser one = login(member.name()), two = login(member.name());
        long profile = one.get("/api/volunteer/profile").expect(200).get("id").asLong();
        long version = version(member);
        a.call("DELETE","/api/admin/users/"+member.id()+"/roles/DONOR",null).expect(409);
        revoke(a,profile,"D3 合成取消原因").expect(200);
        revoke(a,profile,"D3 重复取消").expect(409);
        assertEquals(version+1,version(member));
        one.get("/api/volunteer/profile").expect(401);
        two.get("/api/me").expect(401);
        Browser refreshed = login(member.name());
        refreshed.get("/api/volunteer/profile").expect(403);
        refreshed.get("/api/me").expect(200);
        assertEquals(Set.of("ADOPTER","DONOR"),values(refreshed.get("/api/auth/session").expect(200).get("roles")));
        var state = refreshed.get(ME+"/qualification").expect(200);
        assertEquals("REVOKED",state.get("state").asText());
        assertTrue(state.get("canApply").asBoolean());
        var record = refreshed.get(ME+"/revocations").expect(200).get("items").get(0);
        assertEquals("D3 合成取消原因",record.get("reason").asText());
        assertEquals(id,record.get("applicationId").asLong());
        assertNotNull(record.get("revokedAt").asText());
        assertEquals(0L,roleCount(member));
    }

    @Test
    void reapprovalRestoresSameProfileAndPreservesBothHistories() {
        Member member = member("restore",true);
        Browser a = admin();
        long first = submit(member);
        approve(a,first).expect(200);
        Browser volunteer = login(member.name());
        var original = volunteer.get("/api/volunteer/profile").expect(200);
        long id = original.get("id").asLong();
        revoke(a,id,"D3 历史取消保留").expect(200);
        Browser candidate = login(member.name());
        long second = candidate.call("POST",MINE,form()).expect(201).get("id").asLong();
        assertNotEquals(first,second);
        candidate.get("/api/volunteer/profile").expect(403);
        approve(a,second).expect(200);
        assertFalse(candidate.get("/api/auth/session").expect(200).get("authenticated").asBoolean());
        var restored = login(member.name()).get("/api/volunteer/profile").expect(200);
        assertEquals(id,restored.get("id").asLong());
        assertEquals(second,restored.get("applicationId").asLong());
        assertEquals(original.get("volunteerNo"),restored.get("volunteerNo"));
        assertEquals(original.get("joinedAt"),restored.get("joinedAt"));
        assertTrue(restored.get("revokeReason").isNull());
        assertEquals(2,a.get(PROFILES+"/"+id+"/applications").expect(200).get("total").asInt());
        assertEquals("D3 历史取消保留",a.get(PROFILES+"/"+id+"/revocations").expect(200)
                .get("items").get(0).get("reason").asText());
    }

    @Test
    void approvalRollsBackIfRoleIsUnavailableAfterProfileWrite() {
        Member member = member("rollback",true);
        long id = submit(member), version = version(member);
        Browser a = admin();
        db.update("UPDATE sys_role SET status=0 WHERE role_code='VOLUNTEER'");
        try {
            approve(a,id).expect(409);
            assertEquals(0,a.get(APPS+"/"+id).expect(200).get("status").asInt());
            assertEquals(0L,count("SELECT COUNT(*) FROM vol_profile WHERE user_id=?",member.id()));
            assertEquals(0L,roleCount(member));
            assertEquals(version,version(member));
            assertEquals(0L,count("SELECT COUNT(*) FROM sys_operation_log WHERE business_type='VOL_APPLICATION' "
                    + "AND business_id=? AND operation_type='APPROVE_VOL_APPLICATION'",id));
        } finally {
            db.update("UPDATE sys_role SET status=1 WHERE role_code='VOLUNTEER'");
        }
        approve(a,id).expect(200);
    }

    @Test
    void revocationRollsBackIfHistoryInsertFails() {
        Member member = member("revrollback",true);
        Browser a = admin();
        long application = submit(member);
        approve(a,application).expect(200);
        Browser established = login(member.name());
        long profile = established.get("/api/volunteer/profile").expect(200).get("id").asLong();
        long version = version(member);
        db.update("INSERT INTO vol_qualification_revocation(user_id,application_id,revoked_by,revocation_reason,revoked_at) "
                + "VALUES(?,?,?,'synthetic conflict fixture',NOW(3))",member.id(),application,reviewer.id());
        try {
            var response = revoke(a,profile,"D3 失败取消模拟");
            response.expect(500);
            assertFalse(response.raw().contains("synthetic conflict fixture"));
            assertEquals(1,established.get("/api/volunteer/profile").expect(200).get("status").asInt());
            assertEquals(version,version(member));
            assertEquals(1L,roleCount(member));
            assertEquals(0L,count("SELECT COUNT(*) FROM sys_operation_log WHERE business_type='VOL_PROFILE' "
                    + "AND business_id=? AND operation_type='REVOKE_VOL_QUALIFICATION' AND result=1",profile));
        } finally {
            db.update("DELETE FROM vol_qualification_revocation WHERE application_id=? AND user_id=?",application,member.id());
        }
    }

    @Test
    void auditCapturesLifecycleWithoutCopyingPrivateInput() {
        Member member = member("audit",true);
        Browser a = admin();
        String privateText = "D3-private-" + RUN;
        long id = member.browser().call("POST",MINE,Map.of("reason",privateText)).expect(201).get("id").asLong();
        approve(a,id).expect(200);
        long profile = login(member.name()).get("/api/volunteer/profile").expect(200).get("id").asLong();
        revoke(a,profile,privateText).expect(200);
        var audit = a.get("/api/admin/logs?module=VOLUNTEER&size=60");
        audit.expect(200);
        assertTrue(audit.raw().contains("SUBMIT_VOL_APPLICATION"));
        assertTrue(audit.raw().contains("APPROVE_VOL_APPLICATION"));
        assertTrue(audit.raw().contains("REVOKE_VOL_QUALIFICATION"));
        assertFalse(audit.raw().contains(privateText));
        assertFalse(audit.raw().contains(member.identity()));
        assertFalse(audit.raw().contains(PASSWORD));
        assertEquals(0L,count("SELECT COUNT(*) FROM sys_operation_log WHERE module_code='VOLUNTEER' AND operation_detail IS NOT NULL"));
    }

    private static void race(Set<Integer> expected, Supplier<Result> one, Supplier<Result> two) {
        var gate = new java.util.concurrent.CountDownLatch(1);
        var first = CompletableFuture.supplyAsync(() -> afterRelease(gate,one));
        var second = CompletableFuture.supplyAsync(() -> afterRelease(gate,two));
        gate.countDown();
        assertEquals(expected,new HashSet<>(java.util.List.of(first.join().status(),second.join().status())));
    }

    private static Result afterRelease(java.util.concurrent.CountDownLatch gate,Supplier<Result> action) {
        try {
            gate.await();
            return action.get();
        } catch (InterruptedException error) {
            Thread.currentThread().interrupt();
            throw new AssertionError("Concurrent request interrupted");
        }
    }

    private static Browser admin() { return login(reviewer.name()); }
    private static String reviewPath(long id) { return APPS+"/"+id+"/review"; }
    private static Result approve(Browser b,long id) {
        return b.call("POST",reviewPath(id),Map.of("approved",true,"comment","D3 合成审核意见"));
    }
    private static Result revoke(Browser b,long id,String reason) {
        return b.call("POST",PROFILES+"/"+id+"/revoke",Map.of("reason",reason));
    }
    private static Map<String,String> form() {
        return Map.of("reason","D3 合成申请原因","experience","D3 合成服务经验");
    }
    private static long submit(Member member) {
        return member.browser().call("POST",MINE,form()).expect(201).get("id").asLong();
    }
    private static long version(Member member) {
        return count("SELECT session_version FROM sys_user WHERE id=?",member.id());
    }
    private static long roleCount(Member member) {
        return count("SELECT COUNT(*) FROM sys_user_role ur JOIN sys_role r ON r.id=ur.role_id "
                + "WHERE ur.user_id=? AND r.role_code='VOLUNTEER'",member.id());
    }
    private static long count(String sql,Object... parameters) {
        return db.queryForObject(sql,Long.class,parameters);
    }
    private static Browser login(String name) {
        Browser browser = new Browser(origin);
        browser.call("POST","/api/auth/login",Map.of("username",name,"password",PASSWORD)).expect(200);
        return browser;
    }
    private record Member(long id,String name,Browser browser,String identity) {}
    private static Member member(String scenario,boolean bind) {
        String user = "d3_"+RUN+"_"+scenario;
        Browser registration = new Browser(origin);
        long id = registration.call("POST","/api/auth/register",
                Map.of("username",user,"nickname","D3 合成 "+scenario,"password",PASSWORD)).expect(201).get("id").asLong();
        Browser browser = login(user);
        String identity = bind ? syntheticId() : null;
        if (bind) browser.call("POST","/api/me/identity",Map.of("realName","合成姓名","idNumber",identity)).expect(200);
        return new Member(id,user,browser,identity);
    }
    private static String syntheticId() {
        var random = ThreadLocalRandom.current();
        String prefix = "989999" + "%04d%02d%02d%03d".formatted(random.nextInt(1880,2010),
                random.nextInt(1,13),random.nextInt(1,29),random.nextInt(1,1000));
        int[] weights = {7,9,10,5,8,4,2,1,6,3,7,9,10,5,8,4,2};
        int sum = 0;
        for (int i=0;i<weights.length;i++) sum += (prefix.charAt(i)-'0')*weights[i];
        return prefix + "10X98765432".charAt(sum%11);
    }
    private static Set<String> values(JsonNode field) {
        Set<String> result = new HashSet<>();
        field.forEach(item -> result.add(item.asText()));
        return result;
    }
}

