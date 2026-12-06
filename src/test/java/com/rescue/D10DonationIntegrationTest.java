package com.rescue;

import static org.junit.jupiter.api.Assertions.*;

import tools.jackson.databind.JsonNode;
import com.rescue.D2IntegrationTest.Browser;
import com.rescue.D2IntegrationTest.Upload;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.*;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.web.server.servlet.context.ServletWebServerApplicationContext;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.jdbc.core.JdbcTemplate;

class D10DonationIntegrationTest {
    private static final String TEST_SCHEMA="animal_rescue_system_d2_test_20261201";
    private static final String PASS="D10-synthetic-"+UUID.randomUUID();
    private static final String ME="/api/me/donations", ADMIN="/api/admin/donations", LINK="/api/donation/inbound";
    private static final String STOCK="/api/inventory";
    private static ConfigurableApplicationContext context;
    private static JdbcTemplate db;
    private static String base;
    private static Member manager,volunteer,donor,other;
    private static long category,unit;

    @BeforeAll
    static void setup() {
        assertEquals(TEST_SCHEMA,System.getenv("AR_DB_SCHEMA"));
        assertEquals("animal_rescue_d2_test",System.getenv("AR_DB_USER"));
        context=SpringApplication.run(AnimalRescueApplication.class,"--server.port=0","--spring.main.banner-mode=off");
        base="http://127.0.0.1:"+((ServletWebServerApplicationContext)context).getWebServer().getPort();
        db=context.getBean(JdbcTemplate.class);
        assertEquals(TEST_SCHEMA,db.queryForObject("SELECT DATABASE()",String.class));
        assertEquals(D2IntegrationTest.TEST_PORT,scalar("SELECT @@port"));
        manager=member("ADMIN");
        volunteer=member("VOLUNTEER");
        donor=member(null);
        other=member(null);
        category=scalar("SELECT id FROM sys_dict_item WHERE item_code='FOOD'");
        unit=scalar("SELECT id FROM sys_dict_item WHERE item_code='PIECE'");
    }

    @AfterAll static void stop() { if (context!=null) context.close(); }

    @Test
    void signupRoleVolunteerUnionOwnershipAndAttachments() throws Exception {
        var guest=new Browser(base);
        guest.multipart(ME,funds("20",true)).expect(401);
        guest.get("/api/public/donations").expect(200);
        assertEquals(302,guest.get("/my-donations.html").status());
        assertEquals(200,donor.browser.get("/my-donations.html").status());
        assertEquals(200,manager.browser.get("/donation-admin.html").status());
        assertEquals(200,volunteer.browser.get("/donation-staff.html").status());
        assertEquals(403,donor.browser.get("/donation-admin.html").status());
        var png=new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(8,8,BufferedImage.TYPE_INT_RGB),"png",png);
        long id=own(donor,funds("20.50",true),new Upload("synthetic.png",png.toByteArray()));
        assertEquals(0,donor.browser.get(ME+"/"+id).expect(200).get("status").asInt());
        assertTrue(donor.browser.get(ME+"?kind=1&status=0").expect(200).get("total").asInt()>=1);
        other.browser.get(ME+"/"+id).expect(404);
        other.browser.get(ADMIN+"/"+id).expect(403);
        volunteer.browser.get(ADMIN+"/"+id).expect(403);
        var file=donor.browser.get(ME+"/"+id+"/attachments").expect(200).get(0);
        long document=file.get("id").asLong();
        assertEquals(200,manager.browser.get(ADMIN+"/files/"+document).status());
        assertEquals(200,donor.browser.get(ME+"/files/"+document).status());
        other.browser.get(ME+"/files/"+document).expect(404);
        var submitted=own(volunteer,goods());
        assertEquals(2,volunteer.browser.get(ME+"/"+submitted).expect(200).get("kind").asInt());
        donor.browser.call("POST",LINK+"/"+submitted,null).expect(403);
    }

    @Test
    void pendingWithdrawalRejectionResubmissionAndSelfReview() {
        long mine=own(manager,funds("2",false));
        manager.browser.call("POST",ADMIN+"/"+mine+"/review",review(true,"")).expect(403);
        long withdraw=own(other,funds("2",false));
        other.browser.call("POST",ME+"/"+withdraw+"/withdraw",null).expect(200);
        assertEquals(5,detail(withdraw).get("status").asInt());
        other.browser.call("POST",ME+"/"+withdraw+"/withdraw",null).expect(409);
        long rejected=own(other,funds("3",false));
        manager.browser.call("POST",ADMIN+"/"+rejected+"/review",review(false,"")).expect(400);
        manager.browser.call("POST",ADMIN+"/"+rejected+"/review",review(false,"补充合成凭证")).expect(200);
        var resubmit=new LinkedHashMap<>(funds("3",false));
        resubmit.put("previousId",rejected);
        long id=own(other,resubmit);
        assertEquals(rejected,detail(id).get("previousId").asLong());
        other.browser.multipart(ME,resubmit).expect(409);
        donor.browser.multipart(ME,resubmit).expect(404);
        assertEquals(4,detail(rejected).get("status").asInt());
        assertEquals("补充合成凭证",detail(rejected).get("reviewNote").asText());
    }

    @Test
    void fundsRequireApprovalAndActualConfirmationAndRespectPublicationPrivacy() {
        long started=queue("donationReview");
        var before=manager.browser.get(ADMIN+"/stats").expect(200).get("totals");
        long id=own(donor,funds("101.23",true));
        assertEquals(started+1,queue("donationReview"));
        manager.browser.call("POST",ADMIN+"/"+id+"/funds",received("94.75")).expect(409);
        long waiting=queue("donationFunds");
        approve(id);
        assertEquals(waiting+1,queue("donationFunds"));
        assertEquals(before.get("completed").asLong(),manager.browser.get(ADMIN+"/stats").expect(200).get("totals").get("completed").asLong());
        manager.browser.call("POST",ME+"/"+id+"/withdraw",null).expect(404);
        manager.browser.call("POST",ADMIN+"/"+id+"/publication",Map.of("published",true,"purpose","合成用途")).expect(409);
        manager.browser.call("POST",ADMIN+"/"+id+"/funds",received("94.75")).expect(200);
        manager.browser.call("POST",ADMIN+"/"+id+"/funds",received("94.75")).expect(409);
        assertEquals(3,detail(id).get("status").asInt());
        assertEquals(waiting,queue("donationFunds"));
        assertEquals(new BigDecimal("94.75"),decimal(detail(id).get("actualAmount")));
        assertEquals(new BigDecimal("101.23"),decimal(detail(id).get("declaredAmount")));
        var stats=manager.browser.get(ADMIN+"/stats").expect(200).get("totals");
        assertEquals(0,decimal(stats.get("funds")).subtract(decimal(before.get("funds"))).compareTo(new BigDecimal("94.75")));
        String no=detail(id).get("donationNo").asText();
        assertFalse(new Browser(base).get("/api/public/donations").raw().contains(no));
        manager.browser.call("POST",ADMIN+"/"+id+"/publication",Map.of("published",true,"purpose","合成联系电话 12345678901")).expect(400);
        manager.browser.call("POST",ADMIN+"/"+id+"/publication",Map.of("published",true,"publicName","内部名称","purpose","合成诊疗")).expect(200);
        var list=new Browser(base).get("/api/public/donations?month="+LocalDate.now().toString().substring(0,7)).expect(200);
        var row=list.get("items").get(0);
        assertEquals(no,row.get("donationNo").asText());
        assertEquals("匿名",row.get("publicName").asText());
        for (String name:new String[]{"donorId","donorName","contact","reviewNote","filePath","confirmationNote","declaredAmount"}) {
            assertFalse(row.has(name),name);
        }
        manager.browser.call("POST",ADMIN+"/"+id+"/publication",Map.of("published",false)).expect(200);
        assertFalse(new Browser(base).get("/api/public/donations").raw().contains(no));
    }

    @Test
    void numericExtremesHaveNoWriteEffects() {
        long before=scalar("SELECT COUNT(*) FROM donation");
        donor.browser.multipart(ME,funds("1e2147483647",true)).expect(400);
        donor.browser.multipart(ME,funds("0",true)).expect(400);
        donor.browser.multipart(ME,funds("1.001",true)).expect(400);
        var material=goods();
        material.put("declaredQuantity","1e2147483647");
        donor.browser.multipart(ME,material).expect(400);
        material.put("declaredQuantity","999999999.999");
        own(donor,material);
        own(donor,funds("9999999999.99",false));
        assertEquals(before+2,scalar("SELECT COUNT(*) FROM donation"));
    }

    @Test
    void goodsIntakeRetryAndApprovalShareOneStockTransaction() {
        long material=material();
        long id=own(donor,goods());
        long before=queue("donationGoods");
        long inbox=queue("donationInbound");
        approve(id);
        assertEquals(before+1,queue("donationGoods"));
        assertEquals(0,stock(material));
        receive(id,material);
        assertEquals(before,queue("donationGoods"));
        assertEquals(inbox+1,queue("donationInbound"));
        assertEquals(0,stock(material));
        var delivery=volunteer.browser.get(LINK).expect(200).get("items").get(0);
        assertEquals(id,delivery.get("id").asLong());
        assertFalse(delivery.has("contact"));
        long initial=linked(volunteer,id);
        volunteer.browser.call("POST",LINK+"/"+id,null).expect(409);
        assertEquals(0,stock(material));
        manager.browser.call("POST",STOCK+"/inbounds/"+initial+"/review",review(false,"合成需要复核包装")).expect(200);
        assertEquals(2,detail(id).get("status").asInt());
        volunteer.browser.call("POST",STOCK+"/inbounds",Map.of("materialId",material,"sourceType",2,"quantity",3,
            "sourceDescription","通用端点越界重提","storageLocation","测试库位","previousId",initial)).expect(409);
        long retry=linked(volunteer,id);
        assertNotEquals(initial,retry);
        assertEquals(initial,scalar("SELECT previous_inbound_id FROM inv_inbound WHERE id=?",retry));
        manager.browser.call("POST",STOCK+"/inbounds/"+retry+"/review",review(true,"人工核对")).expect(200);
        assertEquals(3,stock(material));
        assertEquals(3,detail(id).get("status").asInt());
        assertEquals(inbox,queue("donationInbound"));
        assertEquals(1,scalar("SELECT COUNT(*) FROM inv_stock_log WHERE inbound_id=?",retry));
        manager.browser.call("POST",STOCK+"/inbounds/"+retry+"/review",review(true,"重复申请")).expect(409);
        volunteer.browser.call("POST",LINK+"/"+id,null).expect(409);
        assertEquals(3,stock(material));
        var group=manager.browser.get(ADMIN+"/stats").expect(200).get("materials");
        boolean exact=false;
        for (JsonNode item:group) {
            if (item.get("materialId").asLong()==material) exact=item.get("unitId").asLong()==unit && item.get("quantity").asInt()==3;
        }
        assertTrue(exact);
    }

    @Test
    void concurrentConfirmAndInboundHaveExactlyOneWinner() throws Exception {
        long payment=own(other,funds("14",true));
        approve(payment);
        var second=login(manager.name);
        race(()->manager.browser.call("POST",ADMIN+"/"+payment+"/funds",received("14")).status(),
                ()->second.call("POST",ADMIN+"/"+payment+"/funds",received("14")).status(),200);
        assertEquals(1,scalar("SELECT COUNT(*) FROM don_history WHERE donation_id=? AND event_code='CONFIRM_FUNDS'",payment));
        long material=material();
        long id=own(other,goods());
        approve(id);
        receive(id,material);
        var staff2=login(volunteer.name);
        race(()->volunteer.browser.call("POST",LINK+"/"+id,null).status(),()->staff2.call("POST",LINK+"/"+id,null).status(),201);
        assertEquals(1,scalar("SELECT COUNT(*) FROM inv_inbound WHERE donation_id=?",id));
    }

    @Test
    void failureAfterBatchAndStockLogRollsBackAllState() {
        long material=material();
        long id=own(other,goods());
        approve(id);
        receive(id,material);
        long inbound=linked(volunteer,id);
        manager.browser.call("POST",STOCK+"/inbounds/"+inbound+"/review",review(true,"D10_TEST_ROLLBACK_LINK")).expect(500);
        assertEquals(0,stock(material));
        assertEquals(0,scalar("SELECT COUNT(*) FROM inv_batch WHERE inbound_id=?",inbound));
        assertEquals(0,scalar("SELECT COUNT(*) FROM inv_stock_log WHERE inbound_id=?",inbound));
        assertEquals(0,scalar("SELECT status FROM inv_inbound WHERE id=?",inbound));
        assertEquals(2,detail(id).get("status").asInt());
        assertEquals(0,scalar("SELECT COUNT(*) FROM don_history WHERE donation_id=? AND event_code='INBOUND_COMPLETE'",id));
        manager.browser.call("POST",STOCK+"/inbounds/"+inbound+"/review",review(true,"回滚后正常处理")).expect(200);
        assertEquals(3,stock(material));
    }

    private static void race(Callable<Integer> first,Callable<Integer> second,int success) throws Exception {
        var pool=Executors.newFixedThreadPool(2);
        try {
            var a=pool.submit(first); var b=pool.submit(second);
            assertEquals(java.util.Set.of(success,409),java.util.Set.of(a.get(25,TimeUnit.SECONDS),b.get(25,TimeUnit.SECONDS)));
        } finally { pool.shutdownNow(); }
    }

    private static Member member(String role) {
        String name="d10_"+UUID.randomUUID().toString().substring(0,8);
        var browser=new Browser(base);
        long id=browser.call("POST","/api/auth/register",Map.of("username",name,"nickname","合成 "+name,"password",PASS)).expect(201).get("id").asLong();
        if ("VOLUNTEER".equals(role)) {
            db.update("INSERT INTO vol_application(application_no,user_id,application_reason,status,reviewer_id,reviewed_at) VALUES(?,?,'D10 synthetic',1,?,NOW(3))",name,id,manager.id);
            db.update("INSERT INTO vol_profile(volunteer_no,user_id,application_id,joined_at,status) VALUES(?,?,?,NOW(3),1)",name,id,scalar("SELECT id FROM vol_application WHERE user_id=?",id));
        }
        if (role!=null) db.update("INSERT INTO sys_user_role(user_id,role_id) SELECT ?,id FROM sys_role WHERE role_code=?",id,role);
        return new Member(id,name,login(name));
    }
    private static Browser login(String name) {
        Browser browser=new Browser(base);
        browser.call("POST","/api/auth/login",Map.of("username",name,"password",PASS)).expect(200);
        return browser;
    }
    private record Member(long id,String name,Browser browser) {}
    private static long own(Member member,Map<String,Object> value,Upload... files) { return member.browser.multipart(ME,value,files).expect(201).get("id").asLong(); }
    private static Map<String,Object> funds(String amount,boolean anonymous) {
        return Map.of("kind",1,"contact","虚构站点联络","declaredAmount",amount,"anonymous",anonymous);
    }
    private static Map<String,Object> goods() {
        return new LinkedHashMap<>(Map.of("kind",2,"contact","虚构站点联络","anonymous",true,"materialName","合成一件物资",
            "categoryId",category,"unitId",unit,"declaredQuantity","4","specification","盒装","handoff","线下交接"));
    }
    private static Map<String,Object> received(String amount) {
        return Map.of("amount",amount,"receivedAt",LocalDate.now().minusDays(1)+"T12:30","note","合成确认编号");
    }
    private static Map<String,Object> review(boolean approved,String why) { return Map.of("approved",approved,"reason",why); }
    private static void approve(long id) { manager.browser.call("POST",ADMIN+"/"+id+"/review",review(true,"合成审核")).expect(200); }
    private static void receive(long id,long material) {
        manager.browser.call("POST",ADMIN+"/"+id+"/goods",Map.of("materialId",material,"quantity",3,"specification","实际盒装",
            "storageLocation","测试库位","receivedAt",LocalDate.now().minusDays(1)+"T12:30")).expect(200);
    }
    private static long linked(Member who,long id) { return who.browser.call("POST",LINK+"/"+id,null).expect(201).get("id").asLong(); }
    private static JsonNode detail(long id) { return manager.browser.get(ADMIN+"/"+id).expect(200); }
    private static long stock(long material) { return manager.browser.get(STOCK+"/materials/"+material).expect(200).get("total").asLong(); }
    private static long queue(String key) { return manager.browser.get("/api/workbench/admin").expect(200).get(key).asLong(); }
    private static long scalar(String sql,Object... args) { return db.queryForObject(sql,Long.class,args); }
    private static BigDecimal decimal(JsonNode value) { return new BigDecimal(value.asText()); }
    private static long material() {
        return manager.browser.call("POST",STOCK+"/materials",Map.of(
            "name","D10 合成物资 "+UUID.randomUUID(),"categoryId",category,"unitId",unit,"specification","合成包装",
            "storageLocation","测试库位","status",1,"safetyStock",1)).expect(201).get("id").asLong();
    }
}
