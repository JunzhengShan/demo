package com.rescue;

import static org.junit.jupiter.api.Assertions.*;
import com.rescue.D2IntegrationTest.Browser;
import com.rescue.D2IntegrationTest.Result;
import java.io.ByteArrayInputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.zip.ZipInputStream;
import org.junit.jupiter.api.*;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.web.server.servlet.context.ServletWebServerApplicationContext;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.JdbcTemplate;
import tools.jackson.databind.JsonNode;

class V20IntegrationTest {
    private static final ZoneId SHANGHAI=ZoneId.of("Asia/Shanghai");
    private static final LocalDate DAY=LocalDate.now(SHANGHAI);
    private static final LocalDateTime ANCHOR=DAY.atTime(10,0);
    private static final String PASSWORD="V20-synthetic-"+UUID.randomUUID();
    private static final String STOCK="/api/admin/stock/counts", SERVICE="/api/admin/service",
        VOL="/api/volunteer/service", REPORTS="/api/admin/operations/reports/";
    private static final TestClock CLOCK=new TestClock();
    private static ConfigurableApplicationContext context;
    private static JdbcTemplate sql;
    private static String base;
    private static Member manager,second,vol,other,publicUser;

    @TestConfiguration(proxyBeanMethods=false)
    static class ClockConfig {
        @Bean @Primary Clock verificationClock() { return CLOCK; }
    }

    static class TestClock extends Clock {
        private volatile Instant instant=ANCHOR.atZone(SHANGHAI).toInstant();
        void set(LocalDateTime when) { instant=when.atZone(SHANGHAI).toInstant(); }
        @Override public Instant instant() { return instant; }
        @Override public ZoneId getZone() { return SHANGHAI; }
        @Override public Clock withZone(ZoneId zone) { return Clock.fixed(instant,zone); }
    }

    @BeforeAll
    static void boot() {
        assertEquals("animal_rescue_system_d2_test_20261201",System.getenv("AR_DB_SCHEMA"));
        assertEquals("animal_rescue_d2_test",System.getenv("AR_DB_USER"));
        context=new SpringApplication(AnimalRescueApplication.class,ClockConfig.class)
            .run("--server.port=0","--spring.main.banner-mode=off");
        base="http://127.0.0.1:"+((ServletWebServerApplicationContext)context).getWebServer().getPort();
        sql=context.getBean(JdbcTemplate.class);
        assertEquals("animal_rescue_system_d2_test_20261201",sql.queryForObject("SELECT DATABASE()",String.class));
        assertEquals(D2IntegrationTest.TEST_PORT,scalar("SELECT @@port"));
        manager=person("ADMIN"); second=person("ADMIN"); vol=person("VOLUNTEER");
        other=person("VOLUNTEER"); publicUser=person(null);
    }

    @BeforeEach void resetClock() { CLOCK.set(ANCHOR); }
    @AfterAll static void stop() { if (context!=null) context.close(); }

    @Test
    void d11OneConcurrentLastSeatAndNoOverlap() throws Exception {
        long task=task(ANCHOR.plusHours(1),ANCHOR.plusHours(2),1);
        var ready=new CyclicBarrier(2);
        ExecutorService pool=Executors.newFixedThreadPool(2);
        try {
            var a=pool.submit(() -> { ready.await(4,TimeUnit.SECONDS); return post(vol,VOL+"/tasks/"+task+"/booking",null).status(); });
            var b=pool.submit(() -> { ready.await(4,TimeUnit.SECONDS); return post(other,VOL+"/tasks/"+task+"/booking",null).status(); });
            assertEquals(List.of(200,409),java.util.stream.Stream.of(a.get(10,TimeUnit.SECONDS),b.get(10,TimeUnit.SECONDS)).sorted().toList());
        } finally { pool.shutdownNow(); }
        long winner=scalar("SELECT user_id FROM vol_service_booking WHERE task_id=? AND status='BOOKED'",task);
        Member selected=winner==vol.id() ? vol : other;
        post(selected,VOL+"/tasks/"+task+"/booking",null).expect(409);
        long concurrent=task(ANCHOR.plusMinutes(90),ANCHOR.plusHours(3),2);
        post(selected,VOL+"/tasks/"+concurrent+"/booking",null).expect(409);
        post(selected,VOL+"/tasks/"+task+"/booking?cancel=true",null).expect(200);
        post(selected,VOL+"/tasks/"+concurrent+"/booking",null).expect(200);
        post(selected,VOL+"/tasks/"+concurrent+"/booking?cancel=true",null).expect(200);
    }

    @Test
    void d11AttendanceAnomalyCorrectionEvaluationAndCertificate() {
        long task=task(ANCHOR.plusHours(3),ANCHOR.plusHours(4),5);
        post(vol,VOL+"/tasks/"+task+"/booking",null).expect(200);
        post(other,VOL+"/tasks/"+task+"/booking",null).expect(200);
        long booking=scalar("SELECT id FROM vol_service_booking WHERE task_id=? AND user_id=?",task,vol.id());
        long missing=scalar("SELECT id FROM vol_service_booking WHERE task_id=? AND user_id=?",task,other.id());
        String path=VOL+"/history/"+booking+"/attendance";
        post(vol,path+"?out=false",null).expect(409);
        CLOCK.set(ANCHOR.plusHours(3).plusMinutes(4));
        post(other,path+"?out=false",null).expect(404);
        post(vol,path+"?out=true",null).expect(409);
        post(vol,path+"?out=false",null).expect(200);
        post(vol,path+"?out=false",null).expect(409);
        assertNull(sql.queryForObject("SELECT minutes FROM vol_service_booking WHERE id=?",Integer.class,booking));
        CLOCK.set(ANCHOR.plusHours(3).plusMinutes(53).plusSeconds(55));
        post(vol,path+"?out=true",null).expect(200);
        post(vol,path+"?out=true",null).expect(409);
        assertEquals(49,scalar("SELECT minutes FROM vol_service_booking WHERE id=?",booking));
        CLOCK.set(ANCHOR.plusHours(5));
        var history=other.web().get(VOL+"/history").expect(200);
        assertTrue(history.path("items").get(0).path("anomaly").asText().contains("签到"));
        post(manager,SERVICE+"/bookings/"+missing+"/correction",Map.of("minutes",61,"reason","测试上界")).expect(400);
        post(manager,SERVICE+"/bookings/"+missing+"/correction",Map.of("minutes",47,"reason","签到设备故障")).expect(200);
        assertEquals(1,scalar("SELECT COUNT(*) FROM vol_service_correction WHERE booking_id=? AND old_minutes IS NULL AND new_minutes=47 AND operator_id=?",missing,manager.id()));
        post(manager,SERVICE+"/bookings/"+missing+"/evaluation",Map.of("value","完成照护")).expect(200);
        var cert=post(other,VOL+"/certificates",Map.of("from",DAY.toString(),"through",DAY.toString())).expect(200);
        assertEquals(47,cert.path("minutes").asInt());
        assertEquals(other.name(),cert.path("public_name").asText());
        assertEquals(36,cert.path("id").asText().length());
        assertEquals(DAY.toString(),cert.path("from_date").asText());
    }

    @Test
    void d12LowStockAndExpiryBoundaries() {
        long material=material(13);
        inbound(material,8,DAY);
        inbound(material,4,DAY.plusDays(30));
        inbound(material,10,DAY.minusDays(1));
        var rows=manager.web().get("/api/admin/stock/alerts?material="+material).expect(200);
        assertEquals(3,rows.size());
        assertEquals(Set.of("EXPIRED","DUE","NEAR"),
            new HashSet<>(java.util.stream.StreamSupport.stream(rows.spliterator(),false).map(r -> r.path("expiry_status").asText()).toList()));
        for (var row : rows) {
            assertEquals(22,row.path("total").asInt()); assertEquals(12,row.path("available").asInt());
            assertEquals(10,row.path("expired").asInt()); assertTrue(row.path("low_stock").asBoolean());
        }
    }

    @Test
    void d12BulkDraftIsAtomicAndRestrictedToItsOwner() {
        long material=material(0),a=inbound(material,3,null),b=inbound(material,4,null);
        long otherMaterial=material(0),foreignBatch=inbound(otherMaterial,1,null);
        long id=post(manager,STOCK+"?material="+material,null).expect(200).path("id").asLong();
        String path=STOCK+"/"+id+"/batches";
        var payload=Map.of("items",List.of(Map.of("batchId",a,"quantity","0"),Map.of("batchId",b,"quantity","4.125")));
        manager.web().call("PUT",path,payload).expect(200);
        assertEquals(0,scalar("SELECT actual_quantity FROM inv_stocktake_line WHERE stocktake_id=? AND batch_id=?",id,a));
        var invalid=Map.of("items",List.of(Map.of("batchId",a,"quantity","9"),Map.of("batchId",foreignBatch,"quantity","1")));
        manager.web().call("PUT",path,invalid).expect(404);
        assertEquals(0,scalar("SELECT actual_quantity FROM inv_stocktake_line WHERE stocktake_id=? AND batch_id=?",id,a));
        second.web().call("PUT",path,payload).expect(403);
        manager.web().call("PUT",path,Map.of("items",List.of(Map.of("batchId",a,"quantity","1"),Map.of("batchId",a,"quantity","2")))).expect(400);
        post(manager,STOCK+"/"+id+"/submit",null).expect(200);
        manager.web().call("PUT",path,payload).expect(409);
    }

    @Test
    void d11TaskFiltersIncludeOwnBookingAndValidateDateRange() {
        long id=task(ANCHOR.plusHours(1),ANCHOR.plusHours(2),2);
        post(vol,VOL+"/tasks/"+id+"/booking",null).expect(200);
        var rows=vol.web().get(VOL+"/tasks?scope=booked").expect(200);
        var selected=java.util.stream.StreamSupport.stream(rows.spliterator(),false)
            .filter(row -> row.path("id").asLong()==id).findFirst().orElseThrow();
        assertEquals("BOOKED",selected.path("own_status").asText());
        assertFalse(selected.path("server_time").asText().isBlank());
        vol.web().get(VOL+"/tasks?from=2030-02-01&to=2030-01-01").expect(400);
        vol.web().get(VOL+"/tasks?scope=unknown").expect(400);
        CLOCK.set(ANCHOR.plusHours(3));
        var future=vol.web().get(VOL+"/tasks?scope=upcoming").expect(200);
        assertTrue(java.util.stream.StreamSupport.stream(future.spliterator(),false).noneMatch(row -> row.path("id").asLong()==id));
    }

    @Test
    void d12ApprovalAdjustsBothDirectionsAndRejectsStaleSnapshots() {
        long material=material(0);
        long gain=inbound(material,6,DAY.plusDays(10)), loss=inbound(material,5,null);
        long old=stocktake(material,gain,7,loss,4);
        long sheet=stocktake(material,gain,9,loss,3);
        post(manager,STOCK+"/"+sheet+"/review",Map.of("approved",true)).expect(403);
        post(second,STOCK+"/"+sheet+"/review",Map.of("approved",true)).expect(200);
        post(second,STOCK+"/"+sheet+"/review",Map.of("approved",true)).expect(409);
        post(second,STOCK+"/"+old+"/review",Map.of("approved",true)).expect(409);
        assertEquals(9,scalar("SELECT remaining_quantity FROM inv_batch WHERE id=?",gain));
        assertEquals(3,scalar("SELECT remaining_quantity FROM inv_batch WHERE id=?",loss));
        assertEquals(2,scalar("SELECT COUNT(*) FROM inv_stock_log WHERE stocktake_id=?",sheet));
        var reconciliation=manager.web().get("/api/inventory/reconciliation").expect(200);
        assertEquals(0,reconciliation.path("balanceMismatches").asInt());
        assertEquals(0,reconciliation.path("chainMismatches").asInt());
    }

    @Test
    void d12ConcurrentApprovalsApplyOneSnapshot() throws Exception {
        long material=material(0);
        long a=inbound(material,3,null), b=inbound(material,4,null);
        long first=stocktake(material,a,5,b,6), secondSheet=stocktake(material,a,7,b,8);
        Member third=person("ADMIN");
        var gate=new CyclicBarrier(2);
        ExecutorService pool=Executors.newFixedThreadPool(2);
        try {
            var left=pool.submit(() -> { gate.await(4,TimeUnit.SECONDS); return post(second,STOCK+"/"+first+"/review",Map.of("approved",true)).status(); });
            var right=pool.submit(() -> { gate.await(4,TimeUnit.SECONDS); return post(third,STOCK+"/"+secondSheet+"/review",Map.of("approved",true)).status(); });
            assertEquals(List.of(200,409),java.util.stream.Stream.of(left.get(10,TimeUnit.SECONDS),right.get(10,TimeUnit.SECONDS)).sorted().toList());
        } finally { pool.shutdownNow(); }
        assertEquals(2,scalar("SELECT COUNT(*) FROM inv_stock_log WHERE stocktake_id IN (?,?)",first,secondSheet));
    }

    @Test
    void d12SecondLedgerFailureRollsBackBothAdjustments() {
        long material=material(0);
        long a=inbound(material,3,null), b=inbound(material,4,null);
        long sheet=stocktake(material,a,5,b,"987.321");
        post(second,STOCK+"/"+sheet+"/review",Map.of("approved",true)).expect(500);
        assertEquals(3,scalar("SELECT remaining_quantity FROM inv_batch WHERE id=?",a));
        assertEquals(4,scalar("SELECT remaining_quantity FROM inv_batch WHERE id=?",b));
        assertEquals(0,scalar("SELECT COUNT(*) FROM inv_stock_log WHERE stocktake_id=?",sheet));
        assertEquals("SUBMITTED",sql.queryForObject("SELECT status FROM inv_stocktake WHERE id=?",String.class,sheet));
    }

    @Test
    void d13VaccinesSupersedeOnlyOnApprovalAndFollowupsLeaveQueue() {
        long animal=animal(DAY.minusDays(8));
        long first=vaccine(animal,DAY.minusDays(3),DAY.minusDays(1),1);
        long fresh=vaccine(animal,DAY.minusDays(1),DAY.plusDays(4),0);
        String vaccines="/api/admin/reminders/vaccines?animal="+animal;
        var overdue=manager.web().get(vaccines).expect(200).get(0);
        assertEquals(first,overdue.path("id").asLong());
        assertEquals("OVERDUE",overdue.path("due_status").asText());
        sql.update("UPDATE ani_medical SET status=1,reviewer_id=?,reviewed_at=NOW(3) WHERE id=?",manager.id(),fresh);
        var updated=manager.web().get(vaccines).expect(200);
        assertEquals(1,updated.size());
        assertEquals(fresh,updated.get(0).path("id").asLong());
        assertEquals("UPCOMING",updated.get(0).path("due_status").asText());
        long relation=relation(animal,DAY.minusDays(3),1);
        long follow=follow(relation,vol.id(),DAY);
        String endpoint="/api/admin/reminders/follows?assignee="+vol.id()+"&due=DUE";
        assertTrue(hasId(manager.web().get(endpoint).expect(200),follow));
        assertFalse(hasId(manager.web().get(endpoint.replace("DUE","OVERDUE")).expect(200),follow));
        sql.update("""
            UPDATE adp_followup SET status=3,actual_date=?,executed_by=?,reviewer_id=?,reviewed_at=NOW(3) WHERE id=?
            """,DAY,vol.id(),manager.id(),follow);
        assertFalse(hasId(manager.web().get(endpoint).expect(200),follow));
        long ended=follow(relation,vol.id(),DAY);
        sql.update("UPDATE adp_relation SET status=2,ended_at=NOW(3),end_reason='合成退养' WHERE id=?",relation);
        assertFalse(hasId(manager.web().get(endpoint).expect(200),ended));
    }

    @Test
    void d14ReportsAndWorkbookUseSameRowsAndHideSensitiveFields() throws Exception {
        var target=LocalDate.of(2001,1,1).plusDays(Math.floorMod(UUID.randomUUID().getLeastSignificantBits(),6000));
        long animal=animal(target);
        relation(animal,target.plusDays(1),2);
        relation(animal,target.plusDays(2),1);
        String range="?from="+target+"&through="+target.plusDays(2);
        long mat=material(0);
        CLOCK.set(target.atTime(10,0));
        inbound(mat,8,null);
        long out=post(vol,"/api/inventory/outbounds",Map.of("materialId",mat,"quantity",3,"purpose","V20 合成领用","outboundType",1))
            .expect(201).path("id").asLong();
        post(manager,"/api/inventory/outbounds/"+out+"/review",Map.of("approved",true)).expect(200);
        long volunteerTask=task(target.atTime(11,0),target.atTime(12,0),2);
        post(vol,VOL+"/tasks/"+volunteerTask+"/booking",null).expect(200);
        long booking=scalar("SELECT id FROM vol_service_booking WHERE task_id=?",volunteerTask);
        CLOCK.set(target.atTime(13,0));
        post(manager,SERVICE+"/bookings/"+booking+"/correction",Map.of("minutes",38,"reason","合成时长样例")).expect(200);
        sql.update("""
            INSERT INTO donation(donation_no,donor_id,kind,status,contact,anonymous,declared_amount,reviewer_id,reviewed_at,
                actual_amount,handler_id,actual_at,completed_at)
            VALUES (?,?,1,3,'PRIVATE-TEST-CONTACT',1,70,?,?,?,?,?,?)
            """,name("funds"),publicUser.id(),manager.id(),target.atTime(10,0),48.55,manager.id(),target.atTime(10,0),target.atTime(10,0));
        var consumption=manager.web().get(REPORTS+"consumption"+range+"&material="+mat).expect(200).path("rows");
        assertEquals(3,consumption.get(0).path("quantity").asInt());
        assertEquals(38,manager.web().get(REPORTS+"volunteer"+range).expect(200).path("rows").get(0).path("quantity").asInt());
        assertEquals(48.55,manager.web().get(REPORTS+"donation"+range).expect(200).path("rows").get(0).path("amount").asDouble());
        var adoption=manager.web().get(REPORTS+"adoption"+range).expect(200).path("rows");
        assertEquals(1,adoption.size());
        assertEquals(1,adoption.get(0).path("rescued").asInt());
        assertEquals(1,adoption.get(0).path("adopted").asInt());
        assertEquals(100,adoption.get(0).path("rate").asInt());
        for (String key : List.of("rescue","adoption","consumption","donation","volunteer")) {
            var report=manager.web().get(REPORTS+key+range).expect(200);
            var response=getBytes(manager,REPORTS+key+"/xlsx"+range);
            assertEquals(200,response.statusCode());
            assertTrue(response.headers().firstValue("Content-Type").orElseThrow().contains("spreadsheetml"));
            var workbook=zip(response.body());
            String xlsx=new String(workbook.get("xl/worksheets/sheet1.xml"),StandardCharsets.UTF_8);
            assertTrue(workbook.containsKey("[Content_Types].xml"));
            assertTrue(xlsx.contains(report.path("title").asText()));
            assertFalse(xlsx.contains(publicUser.name()));
            assertFalse(xlsx.contains("PRIVATE-TEST-CONTACT"));
            assertEquals(2+report.path("rows").size(),xlsx.split("<row>",-1).length-1);
        }
        var empty=manager.web().get(REPORTS+"rescue?from=2000-01-01&through=2000-01-01").expect(200);
        assertTrue(empty.path("rows").isEmpty());
        manager.web().get(REPORTS+"rescue?from=2000-01-02&through=2000-01-01").expect(400);
    }

    @Test
    void d15BackupIsAuthorizedAndContainsSeparateAttachmentsAndProtectedConfig() throws Exception {
        var list=manager.web().get("/api/admin/backups").expect(200);
        if (!list.path("configured").asBoolean()) {
            post(manager,"/api/admin/backups",null).expect(409);
            return;
        }
        var result=post(manager,"/api/admin/backups",null).expect(200);
        String path="/api/admin/backups/"+result.path("id").asText()+"/file";
        var backup=getBytes(manager,path);
        assertEquals(200,backup.statusCode());
        assertEquals(backup.body().length,result.path("bytes").asLong());
        assertEquals(Set.of("database.sql","attachments.zip","protected-config.bin"),zip(backup.body()).keySet());
        assertEquals(403,getBytes(vol,path).statusCode());
        manager.web().get("/api/admin/backups/invalid/file").expect(400);
    }

    @Test
    void threePortalsKeepNewAdminAndVolunteerFeaturesPrivate() {
        for (String path : List.of(SERVICE+"/tasks",STOCK,"/api/admin/reminders/follows",REPORTS+"rescue","/api/admin/backups")) {
            new Browser(base).get(path).expect(401);
            vol.web().get(path).expect(403);
            publicUser.web().get(path).expect(403);
        }
        publicUser.web().get(VOL+"/history").expect(403);
        manager.web().get(VOL+"/history").expect(403);
        for (String page : List.of("/service-admin.html","/stock-admin.html","/reminders.html","/operations.html","/backups.html")) {
            assertEquals(302,new Browser(base).get(page).status());
            assertEquals(403,vol.web().get(page).status());
            assertEquals(200,manager.web().get(page).status());
        }
        assertEquals(200,vol.web().get("/service.html").status());
        assertEquals(403,publicUser.web().get("/service.html").status());
    }

    private static long task(LocalDateTime from,LocalDateTime to,int capacity) {
        String title=name("task");
        post(manager,SERVICE+"/tasks",Map.of("title",title,"roleName","养护","startsAt",from.toString(),"endsAt",to.toString(),
            "capacity",capacity,"content","合成照护","location","合成地点")).expect(200);
        long id=scalar("SELECT id FROM vol_service_task WHERE created_by=? AND title=?",manager.id(),title);
        post(manager,SERVICE+"/tasks/"+id+"/state?publish=true",null).expect(200);
        return id;
    }

    private static long material(int floor) {
        long category=dict("MATERIAL_CATEGORY","FOOD"),unit=dict("MATERIAL_UNIT","PIECE");
        return post(manager,"/api/inventory/materials",Map.of("name",name("物资"),"categoryId",category,"unitId",unit,
            "specification","测试规格","storageLocation","合成库位","safetyStock",floor,"status",1)).expect(201).path("id").asLong();
    }

    private static long inbound(long material,int quantity,LocalDate exp) {
        var values=new HashMap<String,Object>(Map.of("materialId",material,"quantity",quantity,"sourceType",1,
            "sourceDescription","V20 合成采购","storageLocation","合成库位"));
        if (exp!=null) values.put("expiryDate",exp.toString());
        long id=post(vol,"/api/inventory/inbounds",values).expect(201).path("id").asLong();
        return post(manager,"/api/inventory/inbounds/"+id+"/review",Map.of("approved",true)).expect(200).asLong();
    }

    private static long stocktake(long material,long first,Object a,long secondBatch,Object b) {
        long id=post(manager,STOCK+"?material="+material,null).expect(200).path("id").asLong();
        manager.web().call("PUT",STOCK+"/"+id+"/batches/"+first,Map.of("quantity",a)).expect(200);
        manager.web().call("PUT",STOCK+"/"+id+"/batches/"+secondBatch,Map.of("quantity",b)).expect(200);
        post(manager,STOCK+"/"+id+"/submit",null).expect(200);
        return id;
    }

    private static long animal(LocalDate date) {
        long species=dict("ANIMAL_SPECIES","CAT");
        String code=name("rescue");
        sql.update("""
            INSERT INTO ani_rescue_application(application_no,applicant_id,animal_name,species_id,gender,rescue_time,rescue_location,health_description,status,reviewer_id,reviewed_at)
            VALUES (?,?,?,?,0,?,'合成地点','合成观察',1,?,NOW(3))
            """,code,vol.id(),code,species,date.atTime(12,0),manager.id());
        long application=scalar("SELECT id FROM ani_rescue_application WHERE application_no=?",code);
        sql.update("""
            INSERT INTO ani_animal(animal_no,rescue_application_id,animal_name,species_id,gender,rescue_time,rescue_location,health_description,status,created_by)
            VALUES (?,?,?,?,0,?,'合成地点','合成观察',1,?)
            """,code,application,code,species,date.atTime(12,0),manager.id());
        return scalar("SELECT id FROM ani_animal WHERE animal_no=?",code);
    }

    private static long vaccine(long animal,LocalDate event,LocalDate due,int status) {
        String code=name("vax");
        sql.update("""
            INSERT INTO ani_medical(medical_no,animal_id,medical_type,medical_time,medical_title,medical_description,next_due_date,submitted_by,status,reviewer_id,reviewed_at)
            VALUES (?,?,'VACCINE',?,'例行接种','合成记录',?,?,?,?,IF(?=1,NOW(3),NULL))
            """,code,animal,event.atTime(9,0),due,vol.id(),status,status==1 ? manager.id() : null,status);
        return scalar("SELECT id FROM ani_medical WHERE medical_no=?",code);
    }

    private static long relation(long animal,LocalDate day,int status) {
        String code=name("adoption");
        sql.update("""
            INSERT INTO adp_application(application_no,animal_id,applicant_id,real_name,phone,address,living_environment,pet_experience,adoption_reason,commitment,status,finished_at)
            VALUES (?,?,?,'合成申请人','00000000000','合成地址','合成环境','合成经验','合成原因','合成承诺',4,NOW(3))
            """,code,animal,publicUser.id());
        long application=scalar("SELECT id FROM adp_application WHERE application_no=?",code);
        sql.update("""
            INSERT INTO adp_relation(relation_no,application_id,animal_id,adopter_id,agreement_no,agreement_date,adopted_at,status,created_by,ended_at,end_reason)
            VALUES (?,?,?,?,?,?,?,?,?,IF(?=2,NOW(3),NULL),IF(?=2,'合成退养',NULL))
            """,code,application,animal,publicUser.id(),code,day,day.atTime(10,0),status,manager.id(),status,status);
        return scalar("SELECT id FROM adp_relation WHERE relation_no=?",code);
    }

    private static long follow(long relation,long who,LocalDate day) {
        sql.update("INSERT INTO adp_followup(relation_id,volunteer_id,assigned_by,planned_date,is_abnormal,status) VALUES (?,?,?,?,0,1)",
            relation,who,manager.id(),day);
        return scalar("SELECT MAX(id) FROM adp_followup WHERE relation_id=?",relation);
    }

    private static Member person(String role) {
        var browser=new Browser(base);
        String username=name("v20");
        long id=browser.call("POST","/api/auth/register",Map.of("username",username,"nickname",username,"password",PASSWORD))
            .expect(201).path("id").asLong();
        if ("VOLUNTEER".equals(role)) {
            sql.update("INSERT INTO vol_application(application_no,user_id,application_reason,status,reviewer_id,reviewed_at) VALUES (?,?,'合成资格',1,?,NOW(3))",
                username,id,manager.id());
            sql.update("INSERT INTO vol_profile(volunteer_no,user_id,application_id,joined_at,status) VALUES (?,?,?,NOW(3),1)",
                username,id,scalar("SELECT id FROM vol_application WHERE application_no=?",username));
        }
        if (role!=null) sql.update("INSERT INTO sys_user_role(user_id,role_id) SELECT ?,id FROM sys_role WHERE role_code=?",id,role);
        browser.call("POST","/api/auth/login",Map.of("username",username,"password",PASSWORD)).expect(200);
        return new Member(id,username,browser);
    }

    private static HttpResponse<byte[]> getBytes(Member user,String path) throws Exception {
        return HttpClient.newHttpClient().send(HttpRequest.newBuilder(URI.create(base+path))
            .header("Cookie","RESCUE_SESSION="+user.web().cookie()).build(),HttpResponse.BodyHandlers.ofByteArray());
    }
    private static Map<String,byte[]> zip(byte[] data) throws Exception {
        var entries=new HashMap<String,byte[]>();
        try (var zip=new ZipInputStream(new ByteArrayInputStream(data))) {
            for (var part=zip.getNextEntry();part!=null;part=zip.getNextEntry()) entries.put(part.getName(),zip.readAllBytes());
        }
        return entries;
    }
    private static boolean hasId(JsonNode rows,long id) {
        return java.util.stream.StreamSupport.stream(rows.spliterator(),false).anyMatch(row -> row.path("id").asLong()==id);
    }
    private static long dict(String type,String code) {
        return scalar("SELECT i.id FROM sys_dict_item i JOIN sys_dict_type t ON t.id=i.dict_type_id WHERE t.dict_code=? AND i.item_code=?",type,code);
    }
    private static long scalar(String query,Object... values) { return sql.queryForObject(query,Long.class,values); }
    private static String name(String prefix) { return prefix+"_"+UUID.randomUUID().toString().substring(0,10); }
    private static Result post(Member who,String path,Object value) { return who.web().call("POST",path,value); }
    private record Member(long id,String name,Browser web) {}
}
