package com.rescue;

import static org.junit.jupiter.api.Assertions.*;

import com.rescue.D2IntegrationTest.Browser;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import org.junit.jupiter.api.*;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.web.server.servlet.context.ServletWebServerApplicationContext;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.jdbc.core.JdbcTemplate;

class D7WorkbenchIntegrationTest {
    private static final String SCHEMA="animal_rescue_system_d2_test_20261201";
    private static final String SECRET="D7-synthetic-"+UUID.randomUUID();
    private static ConfigurableApplicationContext context;
    private static JdbcTemplate sql;
    private static String base;
    private static Member manager, owner, visitor, assistant, otherAssistant;

    @BeforeAll
    static void start() {
        assertEquals(SCHEMA,System.getenv("AR_DB_SCHEMA"));
        assertEquals("animal_rescue_d2_test",System.getenv("AR_DB_USER"));
        context=SpringApplication.run(AnimalRescueApplication.class,"--server.port=0","--spring.main.banner-mode=off");
        base="http://127.0.0.1:"+((ServletWebServerApplicationContext)context).getWebServer().getPort();
        sql=context.getBean(JdbcTemplate.class);
        assertEquals(SCHEMA,sql.queryForObject("SELECT DATABASE()",String.class));
        assertEquals(D2IntegrationTest.TEST_PORT,scalar("SELECT @@port"));
        manager=member("ADMIN");
        owner=member(null);
        visitor=member(null);
        assistant=member("VOLUNTEER");
        otherAssistant=member("VOLUNTEER");
    }

    @AfterAll
    static void stop() { if (context!=null) context.close(); }

    @Test
    void queueRespondsOnlyToEachAuthorizedRoleAndHtmlDenialKeeps403() {
        var guest=new Browser(base);
        guest.get("/api/workbench/admin").expect(401);
        guest.get("/api/workbench/volunteer").expect(401);
        visitor.browser.get("/api/workbench/admin").expect(403);
        visitor.browser.get("/api/workbench/volunteer").expect(403);
        assistant.browser.get("/api/workbench/admin").expect(403);
        manager.browser.get("/api/workbench/volunteer").expect(403);
        var denied=visitor.browser.get("/inventory.html");
        assertEquals(403,denied.status());
        assertTrue(denied.raw().contains("当前账号无权访问"));
        visitor.browser.raw("POST","/api/me/volunteer/applications",Map.of("reason","D7 合成 CSRF"),null,null).expect(403);
    }

    @Test
    void managementQueueMatchesEveryFilteredDestination() {
        Map<String,String> destinations=Map.ofEntries(
            Map.entry("qualification","/api/admin/volunteer/applications?status=0"),
            Map.entry("rescue","/api/staff/animals/rescues?mine=false&status=0"),
            Map.entry("medical","/api/staff/animals/medical?mine=false&status=0"),
            Map.entry("initial","/api/admin/adoption/applications?status=0"),
            Map.entry("homeAssign","/api/admin/adoption/applications?unassigned=true"),
            Map.entry("homeReview","/api/admin/adoption/applications?status=2"),
            Map.entry("agreement","/api/admin/adoption/applications?status=3"),
            Map.entry("homeReassign","/api/admin/adoption/homes?queue=reassign"),
            Map.entry("followReview","/api/admin/adoption/followups?queue=review"),
            Map.entry("followReassign","/api/admin/adoption/followups?queue=reassign"),
            Map.entry("inbound","/api/inventory/inbounds?mine=false&status=0"),
            Map.entry("outbound","/api/inventory/outbounds?mine=false&status=0&type=1"),
            Map.entry("disposal","/api/inventory/outbounds?mine=false&status=0&type=2"),
            Map.entry("donationReview","/api/admin/donations?status=0"),
            Map.entry("donationFunds","/api/admin/donations?kind=1&status=1"),
            Map.entry("donationGoods","/api/admin/donations?kind=2&status=1"),
            Map.entry("donationInbound","/api/donation/inbound")
        );
        var board=manager.browser.get("/api/workbench/admin").expect(200);
        assertEquals(destinations.size(),board.size());
        destinations.forEach((key,path)->assertEquals(manager.browser.get(path).expect(200).get("total").asLong(),
            board.get(key).asLong(),key));
    }

    @Test
    void volunteerQueueIsOwnedAndTracksStockReviewAndQualificationRevocation() {
        long category=scalar("SELECT id FROM sys_dict_item WHERE item_code='FOOD'");
        long unit=scalar("SELECT id FROM sys_dict_item WHERE item_code='PIECE'");
        long material=manager.browser.call("POST","/api/inventory/materials",Map.of(
            "name","D7 物资","categoryId",category,"unitId",unit,"specification","演示规格",
            "storageLocation","合成库","safetyStock",0,"status",1)).expect(201).get("id").asLong();
        long in=assistant.browser.call("POST","/api/inventory/inbounds",Map.of("materialId",material,
            "quantity","1.250","sourceType",1,"sourceDescription","D7 合成入库","storageLocation","合成库")).expect(201).get("id").asLong();
        assertEquals(1,assistant.browser.get("/api/workbench/volunteer").expect(200).get("inbound").asLong());
        assertEquals(0,otherAssistant.browser.get("/api/workbench/volunteer").expect(200).get("inbound").asLong());
        otherAssistant.browser.get("/api/inventory/inbounds/"+in).expect(404);
        manager.browser.call("POST","/api/inventory/inbounds/"+in+"/review",Map.of("approved",true)).expect(200);
        assertEquals(0,assistant.browser.get("/api/workbench/volunteer").expect(200).get("inbound").asLong());
        long profile=scalar("SELECT id FROM vol_profile WHERE user_id=?",assistant.id);
        manager.browser.call("POST","/api/admin/volunteer/profiles/"+profile+"/revoke",Map.of("reason","D7 合成资格取消")).expect(200);
        assistant.browser.get("/api/workbench/volunteer").expect(401);
        assistant.browser.call("POST","/api/auth/login",Map.of("username",assistant.name,"password",SECRET)).expect(200);
        assistant.browser.get("/api/workbench/volunteer").expect(403);
        assertEquals(2,assistant.browser.get("/api/auth/session").expect(200).get("roles").size());
    }

    @Test
    void adoptionListsExcludePrivateFieldsAndPreserveAuthorizedDetails() {
        var marker=UUID.randomUUID().toString().substring(0,8);
        long animal=animal(marker);
        var random=ThreadLocalRandom.current();
        var prefix="979999"+"%04d%02d%02d%03d".formatted(random.nextInt(1880,2005),random.nextInt(1,13),
            random.nextInt(1,29),random.nextInt(1,1000));
        int[] weights={7,9,10,5,8,4,2,1,6,3,7,9,10,5,8,4,2};
        int sum=0;
        for (int i=0;i<weights.length;i++) sum+=(prefix.charAt(i)-'0')*weights[i];
        String synthetic=prefix+"10X98765432".charAt(sum%11);
        owner.browser.call("POST","/api/me/identity",Map.of("realName","合成姓名","idNumber",synthetic)).expect(200);
        String address="D7 合成地址 "+marker;
        long id=owner.browser.multipart("/api/me/adoption/applications",Map.of("animalId",animal,"phone","00000000000",
            "address",address,"environment","D7 合成环境","experience","D7 合成经验","reason","D7 合成申请","commitment","D7 合成承诺"))
            .expect(201).get("id").asLong();
        for (var list : new String[]{"/api/admin/adoption/applications?status=0","/api/me/adoption/applications"}) {
            var browser=list.startsWith("/api/admin") ? manager.browser : owner.browser;
            var entries=browser.get(list).expect(200).get("items");
            assertFalse(entries.isEmpty());
            boolean found=false;
            for (var row:entries) {
                found|=row.get("id").asLong()==id;
                for (var field : new String[]{"address","phone","environment","experience","commitment"}) assertFalse(row.has(field));
            }
            assertTrue(found);
        }
        assertEquals(address,manager.browser.get("/api/admin/adoption/applications/"+id).expect(200).get("address").asText());
        assertEquals(address,owner.browser.get("/api/me/adoption/applications/"+id).expect(200).get("address").asText());
        visitor.browser.get("/api/me/adoption/applications/"+id).expect(404);
        otherAssistant.browser.get("/api/adoption/tasks/homes?queue=reassign").expect(403);
    }

    private static long animal(String marker) {
        long species=scalar("SELECT id FROM sys_dict_item WHERE item_code='CAT'");
        String rescue="D7RES-"+marker;
        sql.update("INSERT INTO ani_rescue_application(application_no,applicant_id,animal_name,species_id,gender,rescue_time,"
            +"rescue_location,health_description,status,reviewer_id,reviewed_at) VALUES(?,?,?, ?,0,NOW(3),'test','test',1,?,NOW(3))",
            rescue,otherAssistant.id,"D7 合成动物 "+marker,species,manager.id);
        long source=scalar("SELECT id FROM ani_rescue_application WHERE application_no=?",rescue);
        sql.update("INSERT INTO ani_animal(animal_no,rescue_application_id,animal_name,species_id,gender,rescue_time,rescue_location,status,created_by) "
            +"VALUES(?,?,?, ?,0,NOW(3),'test',1,?)","D7ANI-"+marker,source,"D7 合成动物 "+marker,species,manager.id);
        return scalar("SELECT id FROM ani_animal WHERE rescue_application_id=?",source);
    }

    private static long scalar(String statement,Object... args) {
        return sql.queryForObject(statement,Long.class,args);
    }

    private static Member member(String role) {
        String name="d7_"+UUID.randomUUID().toString().substring(0,8);
        var browser=new Browser(base);
        long id=browser.call("POST","/api/auth/register",Map.of("username",name,"nickname",name,"password",SECRET)).expect(201).get("id").asLong();
        if ("VOLUNTEER".equals(role)) {
            sql.update("INSERT INTO vol_application(application_no,user_id,application_reason,status,reviewer_id,reviewed_at) "
                +"VALUES(?,?,'D7 synthetic qualification',1,?,NOW(3))",name,id,manager.id);
            sql.update("INSERT INTO vol_profile(volunteer_no,user_id,application_id,joined_at,status) VALUES(?,?,?,NOW(3),1)",name,
                id,scalar("SELECT id FROM vol_application WHERE user_id=?",id));
        }
        if (role!=null) sql.update("INSERT INTO sys_user_role(user_id,role_id) SELECT ?,id FROM sys_role WHERE role_code=?",id,role);
        browser.call("POST","/api/auth/login",Map.of("username",name,"password",SECRET)).expect(200);
        return new Member(id,name,browser);
    }

    private record Member(long id,String name,Browser browser) {}
}

