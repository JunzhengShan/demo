package com.rescue;

import static org.junit.jupiter.api.Assertions.*;

import com.rescue.D2IntegrationTest.Browser;
import com.rescue.D2IntegrationTest.Result;
import java.math.BigDecimal;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;
import org.junit.jupiter.api.*;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.web.server.servlet.context.ServletWebServerApplicationContext;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import tools.jackson.databind.JsonNode;

class D6InventoryIntegrationTest {
    private static final String SCHEMA="animal_rescue_system_d2_test_20261201";
    private static final String API="/api/inventory";
    private static final String PASSWORD="D6-synthetic-"+UUID.randomUUID();
    private static final LocalDate DAY=LocalDate.now(ZoneId.of("Asia/Shanghai"));
    private static ConfigurableApplicationContext context;
    private static JdbcTemplate sql;
    private static String base;
    private static Member manager, second, volunteer, otherVolunteer, ordinary;
    private static long category, unit;

    @BeforeAll
    static void start() {
        assertEquals(SCHEMA,System.getenv("AR_DB_SCHEMA"));
        assertEquals("animal_rescue_d2_test",System.getenv("AR_DB_USER"));
        context=SpringApplication.run(AnimalRescueApplication.class,"--server.port=0","--spring.main.banner-mode=off");
        base="http://127.0.0.1:"+((ServletWebServerApplicationContext)context).getWebServer().getPort();
        sql=context.getBean(JdbcTemplate.class);
        assertEquals(SCHEMA,sql.queryForObject("SELECT DATABASE()",String.class));
        assertEquals(D2IntegrationTest.TEST_PORT,scalar("SELECT @@port"));
        assertEquals("+08:00",sql.queryForObject("SELECT @@session.time_zone",String.class));
        category=dict("MATERIAL_CATEGORY","FOOD");
        unit=dict("MATERIAL_UNIT","PIECE");
        manager=member("ADMIN");
        second=member("ADMIN");
        volunteer=member("VOLUNTEER");
        otherVolunteer=member("VOLUNTEER");
        ordinary=member(null);
    }

    @AfterAll
    static void stop() { if (context!=null) context.close(); }

    @Test
    void materialMaintenanceValidatesDictionariesAndCannotSetStock() {
        var body=materialData();
        body.put("categoryId",unit);
        post(manager,"/materials",body).expect(400);
        body.put("categoryId",category);
        body.put("unitId",category);
        post(manager,"/materials",body).expect(400);
        body.put("unitId",unit);
        body.put("remainingQuantity",77);
        post(volunteer,"/materials",body).expect(403);
        long id=created(post(manager,"/materials",body));
        var detail=material(id);
        assertTrue(detail.get("materialNo").asText().startsWith("MAT"));
        amount(detail,"total","0");
        assertEquals(DAY.toString(),detail.get("businessDate").asText());
        body.put("name",unique("D6_changed"));
        body.put("safetyStock","1.250");
        manager.browser().call("PUT",API+"/materials/"+id,body).expect(200);
        assertEquals(body.get("name"),material(id).get("name").asText());
        amount(material(id),"safetyStock","1.250");
        assertEquals(id,get(volunteer,"/materials?category="+category+"&status=1&q="+body.get("name"))
            .get("items").get(0).get("id").asLong());
        receive(id,"6.125",DAY.plusDays(1));
        amount(material(id),"total","6.125");
        body.put("unitId",dict("MATERIAL_UNIT","KG"));
        manager.browser().call("PUT",API+"/materials/"+id,body).expect(409);
        for (int invalid : new int[]{-1,999}) {
            var violation=assertThrows(DataAccessException.class,
                ()->sql.update("UPDATE inv_batch SET remaining_quantity=? WHERE material_id=?",invalid,id));
            assertEquals(3819,assertInstanceOf(SQLException.class,violation.getMostSpecificCause()).getErrorCode());
        }
        amount(material(id),"total","6.125");
    }

    @Test
    void procurementAndDonationsCreditOnlyOnceAndCannotBeSelfReviewed() {
        long mat=materialCreate();
        long procurement=created(post(volunteer,"/inbounds",inbound(mat,"3.125",DAY.plusDays(3))));
        var donationData=inbound(mat,"2",null);
        donationData.put("sourceType",2);
        long donation=created(post(manager,"/inbounds",donationData));
        amount(material(mat),"total","0");
        assertEquals(0,scalar("SELECT COUNT(*) FROM inv_batch WHERE material_id=?",mat));
        review(manager,"inbounds",donation,true,"自审").expect(403);
        review(manager,"inbounds",donation,false,"自审驳回").expect(403);
        review(manager,"inbounds",procurement,true,"采购数量现场确认").expect(200);
        review(second,"inbounds",donation,true,"实际收到捐赠").expect(200);
        review(second,"inbounds",procurement,true,"重复审核").expect(409);
        assertEquals(2,scalar("SELECT COUNT(*) FROM inv_batch WHERE material_id=?",mat));
        assertEquals(2,scalar("SELECT COUNT(*) FROM inv_stock_log WHERE material_id=? AND change_quantity>0",mat));
        assertEquals(1,scalar("SELECT COUNT(*) FROM sys_operation_log WHERE module_code='INVENTORY' AND operation_type='APPROVE_INBOUND' "
            +"AND business_type='INV_INBOUND' AND business_id=? AND operator_id=? AND result=1 AND operated_at IS NOT NULL",procurement,manager.id()));
        amount(material(mat),"total","5.125");
        assertEquals(2,doc(manager,"inbounds",donation,true).get("sourceType").asInt());
    }

    @Test
    void quantitiesDatesAndSingleMaterialAreValidated() {
        var material=materialData();
        material.put("shelfLifeDays",30);
        long mat=created(post(manager,"/materials",material));
        for (String invalid : List.of("0","-1","1.0001","1000000000")) {
            post(volunteer,"/inbounds",inbound(mat,invalid,DAY)).expect(400);
            post(volunteer,"/outbounds",outbound(mat,invalid)).expect(400);
        }
        post(volunteer,"/inbounds",inbound(mat,"1",null)).expect(400);
        var future=inbound(mat,"1",DAY.plusDays(3));
        future.put("productionDate",DAY.plusDays(1).toString());
        post(volunteer,"/inbounds",future).expect(400);
        future.put("productionDate",DAY.toString());
        future.put("expiryDate",DAY.minusDays(1).toString());
        post(volunteer,"/inbounds",future).expect(400);
        future.put("materialId",List.of(mat,mat));
        post(volunteer,"/inbounds",future).expect(400);
        var out=outbound(mat,"1");
        out.put("targetBatchId",99);
        post(volunteer,"/outbounds",out).expect(400);
        amount(material(mat),"total","0");
    }

    @Test
    void rejectedInboundCanBeResubmittedWithoutReplacingHistory() {
        long mat=materialCreate();
        long original=created(post(volunteer,"/inbounds",inbound(mat,"7",null)));
        review(manager,"inbounds",original,false," ").expect(400);
        review(manager,"inbounds",original,false,"核对后补充实际库位").expect(200);
        assertEquals("核对后补充实际库位",doc(volunteer,"inbounds",original,true).get("reviewComment").asText());
        assertEquals(0,scalar("SELECT COUNT(*) FROM inv_stock_log WHERE inbound_id=?",original));
        var retry=inbound(mat,"3",null);
        retry.put("previousId",original);
        post(second,"/inbounds",retry).expect(404);
        long fresh=created(post(volunteer,"/inbounds",retry));
        post(volunteer,"/inbounds",retry).expect(409);
        assertEquals(original,doc(volunteer,"inbounds",fresh,true).get("previousId").asLong());
        review(manager,"inbounds",fresh,true,"已补充").expect(200);
        assertEquals(2,state("inv_inbound",original));
        assertEquals(1,state("inv_inbound",fresh));
        amount(material(mat),"total","3");
    }

    @Test
    void exactT59AndExpiryDayCutoffUseShanghaiDate() {
        long mat=materialCreate();
        long expired=receive(mat,"10",DAY.minusDays(1));
        long today=receive(mat,"8",DAY);
        var summary=material(mat);
        amount(summary,"total","18");
        amount(summary,"expired","10");
        amount(summary,"usable","8");
        assertTrue(get(volunteer,"/batches/"+expired).get("expired").asBoolean());
        assertFalse(get(volunteer,"/batches/"+today).get("expired").asBoolean());
        var preview=get(volunteer,"/availability?material="+mat+"&quantity=8");
        assertTrue(preview.get("sufficient").asBoolean());
        assertEquals(today,preview.get("allocations").get(0).get("batchId").asLong());
        assertEquals(1,get(volunteer,"/batches?material="+mat+"&expired=true").get("total").asLong());
        System.out.println("D6_RULE T59 Shanghai "+DAY+" total=18 usable=8 expired=10");
    }

    @Test
    void datedAndUndatedBatchesUseExpiryThenTimestampThenIdAndAccurateDecimals() {
        long mat=materialCreate();
        long oldNoDate=receive(mat,"2.250",null);
        long nextNoDate=receive(mat,"6",null);
        long tomorrow=receive(mat,"1.250",DAY.plusDays(1));
        long laterSameDate=receive(mat,"1.500",DAY);
        long firstSameTime=receive(mat,"1.125",DAY);
        long secondSameTime=receive(mat,"1.125",DAY);
        var early=DAY.minusDays(2)+" 08:00:00";
        sql.update("UPDATE inv_batch SET inbound_at=? WHERE id IN (?,?,?)",early,oldNoDate,firstSameTime,secondSameTime);
        sql.update("UPDATE inv_batch SET inbound_at=? WHERE id IN (?,?)",DAY.minusDays(1)+" 08:00:00",nextNoDate,laterSameDate);
        long outbound=order(mat,"8");
        amount(material(mat),"total","13.250");
        var preview=get(manager,"/outbounds/"+outbound+"/preview?mine=false");
        var sequence=List.of(firstSameTime,secondSameTime,laterSameDate,tomorrow,oldNoDate,nextNoDate);
        assertEquals(sequence,ids(preview.get("allocations")));
        review(manager,"outbounds",outbound,true,"混合批次领用").expect(200);
        var allocated=get(manager,"/outbounds/"+outbound+"/allocations?mine=false");
        assertEquals(sequence,ids(allocated));
        amount(allocated.get(5),"quantity","0.750");
        amount(material(mat),"total","5.250");
        var movements=get(manager,"/movements?material="+mat+"&batch="+nextNoDate+"&kind=OUTBOUND&from="+DAY+"&to="+DAY);
        assertEquals(1,movements.get("total").asLong());
        var line=movements.get("items").get(0);
        amount(line,"changeQuantity","-0.750");
        amount(line,"beforeQuantity","6");
        amount(line,"afterQuantity","5.250");
        assertEquals(6,get(volunteer,"/batches?material="+mat).get("total").asLong());
        review(second,"outbounds",outbound,true,"重复批准").expect(409);
    }

    @Test
    void expiredDisposalRejectsInvalidTargetsAndOnlyChangesTheChosenBatch() {
        long mat=materialCreate();
        long expired=receive(mat,"10",DAY.minusDays(1));
        long today=receive(mat,"4",DAY);
        long wrong=receive(materialCreate(),"2",DAY.minusDays(1));
        post(volunteer,"/outbounds",disposal(mat,"1",today)).expect(400);
        post(volunteer,"/outbounds",disposal(mat,"1",wrong)).expect(400);
        post(volunteer,"/outbounds",disposal(mat,"11",expired)).expect(409);
        long normal=order(mat,"5");
        review(manager,"outbounds",normal,true,"不可扣过期库存").expect(409);
        assertPendingOutbound(normal);
        long valid=created(post(volunteer,"/outbounds",disposal(mat,"3",expired)));
        review(manager,"outbounds",valid,true,"确认指定批次处置").expect(200);
        amount(get(volunteer,"/batches/"+expired),"remainingQuantity","7");
        amount(get(volunteer,"/batches/"+today),"remainingQuantity","4");
        var move=get(manager,"/movements?material="+mat+"&kind=DISPOSAL");
        assertEquals(1,move.get("total").asLong());
        assertEquals(expired,move.get("items").get(0).get("batchId").asLong());
        assertEquals(0,get(manager,"/movements?material="+mat+"&kind=OUTBOUND").get("total").asLong());
        assertEquals(1,get(volunteer,"/outbounds?type=2&material="+mat).get("total").asLong());
    }

    @Test
    void disabledMaterialsKeepHistoryAndPermitOnlyExpiredDisposal() {
        var body=materialData();
        long mat=created(post(manager,"/materials",body));
        long expired=receive(mat,"2",DAY.minusDays(1));
        receive(mat,"3",DAY.plusDays(1));
        long in=created(post(volunteer,"/inbounds",inbound(mat,"1",null)));
        long out=order(mat,"1");
        body.put("status",0);
        manager.browser().call("PUT",API+"/materials/"+mat,body).expect(200);
        amount(material(mat),"total","5");
        amount(material(mat),"usable","0");
        post(volunteer,"/inbounds",inbound(mat,"1",null)).expect(409);
        post(volunteer,"/outbounds",outbound(mat,"1")).expect(409);
        review(manager,"inbounds",in,true,"暂停入库").expect(409);
        review(manager,"outbounds",out,true,"暂停出库").expect(409);
        review(manager,"inbounds",in,false,"停用后人工驳回").expect(200);
        review(manager,"outbounds",out,false,"停用后人工驳回").expect(200);
        long dispose=created(post(volunteer,"/outbounds",disposal(mat,"1",expired)));
        review(manager,"outbounds",dispose,true,"停用物资已过期").expect(200);
        assertEquals(2,get(manager,"/batches?material="+mat).get("total").asLong());
        amount(material(mat),"total","4");
    }

    @Test
    void insufficientOrderStaysPendingAndCanBeRejectedAndCorrected() {
        long mat=materialCreate();
        receive(mat,"8",DAY);
        long id=order(mat,"9");
        var fail=review(manager,"outbounds",id,true,"测试当前余额");
        fail.expect(409);
        assertTrue(fail.raw().contains("库存不足"));
        assertPendingOutbound(id);
        amount(material(mat),"total","8");
        review(manager,"outbounds",id,false,"实际不足，请重填").expect(200);
        assertEquals(2,state("inv_outbound",id));
        var body=outbound(mat,"8");
        body.put("previousId",id);
        long retry=created(post(volunteer,"/outbounds",body));
        post(volunteer,"/outbounds",body).expect(409);
        assertEquals(id,doc(volunteer,"outbounds",retry,true).get("previousId").asLong());
        review(manager,"outbounds",retry,true,"新单据库存充足").expect(200);
        amount(material(mat),"total","0");
        assertEquals(0,scalar("SELECT COUNT(*) FROM inv_stock_log WHERE outbound_id=?",id));
    }

    @Test
    void stockPermissionsEnforceOwnerReviewerRecipientAndCsrf() {
        long mat=materialCreate();
        long id=order(mat,"1");
        long inbound=created(post(volunteer,"/inbounds",inbound(mat,"2",null)));
        new Browser(base).get(API+"/materials").expect(401);
        ordinary.browser().get(API+"/materials").expect(403);
        ordinary.browser().get(API+"/movements").expect(403);
        assertEquals(403,ordinary.browser().get("/inventory.html").status());
        volunteer.browser().get(API+"/movements").expect(403);
        volunteer.browser().get(API+"/outbounds?mine=false").expect(403);
        review(volunteer,"outbounds",id,true,"越权").expect(403);
        review(volunteer,"inbounds",inbound,true,"越权").expect(403);
        second.browser().get(API+"/outbounds/"+id).expect(404);
        second.browser().get(API+"/inbounds/"+inbound).expect(404);
        second.browser().get(API+"/outbounds/"+id+"/allocations").expect(404);
        assertTrue(get(manager,"/queue").get("outbound").asLong()>0);
        volunteer.browser().raw("POST",API+"/outbounds",outbound(mat,"1"),null,null).expect(403);
        var forged=outbound(mat,"1");
        forged.put("recipientId",second.id());
        post(volunteer,"/outbounds",forged).expect(403);
        forged.put("recipientId",ordinary.id());
        post(manager,"/outbounds",forged).expect(409);
        forged.put("recipientId",volunteer.id());
        forged.put("applicantId",volunteer.id());
        long self=created(post(manager,"/outbounds",forged));
        var saved=doc(manager,"outbounds",self,true);
        assertEquals(manager.id(),saved.get("applicantId").asLong());
        assertEquals(volunteer.id(),saved.get("recipientId").asLong());
        review(manager,"outbounds",self,true,"不能自审").expect(403);
        review(manager,"outbounds",self,false,"不能自审").expect(403);
    }

    @Test
    void revocationInvalidatesOldVolunteerSessionAndBlocksPendingApproval() {
        Member staff=member("VOLUNTEER");
        long mat=materialCreate();
        long in=created(post(staff,"/inbounds",inbound(mat,"1",null)));
        long out=created(post(staff,"/outbounds",outbound(mat,"1")));
        long profile=scalar("SELECT id FROM vol_profile WHERE user_id=?",staff.id());
        manager.browser().call("POST","/api/admin/volunteer/profiles/"+profile+"/revoke",Map.of("reason","D6 合成资格取消")).expect(200);
        staff.browser().get(API+"/materials").expect(401);
        post(staff,"/outbounds",outbound(mat,"1")).expect(401);
        review(manager,"inbounds",in,true,"取消资格不得通过").expect(409);
        review(manager,"outbounds",out,true,"取消资格不得通过").expect(409);
        review(manager,"inbounds",in,false,"申请人资格已取消").expect(200);
        review(manager,"outbounds",out,false,"申请人资格已取消").expect(200);
        amount(material(mat),"total","0");
    }

    @Test
    void concurrentInboundReviewsProduceOneBatchAndOneCredit() {
        long mat=materialCreate();
        long in=created(post(volunteer,"/inbounds",inbound(mat,"5",null)));
        var result=race(()->review(manager,"inbounds",in,true,"审核 A"),()->review(second,"inbounds",in,true,"审核 B"));
        expectRace("same-inbound",result,200,409);
        assertEquals(1,scalar("SELECT COUNT(*) FROM inv_batch WHERE inbound_id=?",in));
        assertEquals(1,scalar("SELECT COUNT(*) FROM inv_stock_log WHERE inbound_id=?",in));
        amount(material(mat),"total","5");
        System.out.println("D6_FINAL same-inbound batches=1 movements=1 balance=5");
    }

    @Test
    void concurrentOutboundReviewsCannotDuplicateAllocations() {
        long mat=materialCreate();
        receive(mat,"10",DAY);
        long out=order(mat,"4");
        var result=race(()->review(manager,"outbounds",out,true,"审核 A"),()->review(second,"outbounds",out,true,"审核 B"));
        expectRace("same-outbound",result,200,409);
        assertEquals(1,scalar("SELECT COUNT(*) FROM inv_batch_allocation WHERE outbound_id=?",out));
        assertEquals(1,scalar("SELECT COUNT(*) FROM inv_stock_log WHERE outbound_id=?",out));
        amount(material(mat),"total","6");
        System.out.println("D6_FINAL same-outbound allocations=1 movements=1 balance=6");
    }

    @Test
    void competingOutboundDocumentsCannotOverdrawOneBatch() {
        long mat=materialCreate();
        receive(mat,"10",DAY);
        long a=order(mat,"8"), b=created(post(otherVolunteer,"/outbounds",outbound(mat,"8")));
        var result=race(()->review(manager,"outbounds",a,true,"竞争 A"),()->review(second,"outbounds",b,true,"竞争 B"));
        expectRace("competing-outbounds",result,200,409);
        assertPendingOutbound(result.get(0).status()==409 ? a : b);
        assertEquals(1,scalar("SELECT COUNT(*) FROM inv_stock_log WHERE material_id=? AND outbound_id IS NOT NULL",mat));
        amount(material(mat),"total","2");
        System.out.println("D6_FINAL competing-outbounds approved=1 pending=1 balance=2");
    }

    @Test
    void simultaneousReceiptAndIssueObserveOneConsistentBalance() {
        long mat=materialCreate();
        receive(mat,"5",DAY);
        long in=created(post(volunteer,"/inbounds",inbound(mat,"4",DAY)));
        long out=created(post(otherVolunteer,"/outbounds",outbound(mat,"3")));
        var result=race(()->review(manager,"inbounds",in,true,"并发入库"),()->review(second,"outbounds",out,true,"并发出库"));
        expectRace("inbound-outbound",result,200,200);
        amount(material(mat),"total","6");
        assertEquals(3,scalar("SELECT COUNT(*) FROM inv_stock_log WHERE material_id=?",mat));
        System.out.println("D6_FINAL inbound-outbound approved=2 materialMovements=3 balance=6");
    }

    @Test
    void simultaneousNormalIssueAndDisposalStayInSeparateBatches() {
        long mat=materialCreate();
        long expired=receive(mat,"7",DAY.minusDays(1)), normal=receive(mat,"6",DAY);
        long out=order(mat,"4"), dispose=created(post(otherVolunteer,"/outbounds",disposal(mat,"3",expired)));
        var result=race(()->review(manager,"outbounds",out,true,"正常领用"),()->review(second,"outbounds",dispose,true,"到期处置"));
        expectRace("normal-disposal",result,200,200);
        amount(get(volunteer,"/batches/"+normal),"remainingQuantity","2");
        amount(get(volunteer,"/batches/"+expired),"remainingQuantity","4");
        assertEquals(normal,scalar("SELECT batch_id FROM inv_batch_allocation WHERE outbound_id=?",out));
        assertEquals(expired,scalar("SELECT batch_id FROM inv_batch_allocation WHERE outbound_id=?",dispose));
        System.out.println("D6_FINAL normal-disposal approved=2 normalBalance=2 expiredBalance=4");
    }

    @Test
    void permissionRemovalRacingWithApprovalIsSerializedAtAccountBoundary() {
        Member reviewer=member("ADMIN");
        long mat=materialCreate();
        receive(mat,"5",DAY);
        long out=order(mat,"3");
        var result=race(()->review(reviewer,"outbounds",out,true,"同步资格竞争"),
            ()->manager.browser().call("DELETE","/api/admin/users/"+reviewer.id()+"/roles/ADMIN",null));
        result.get(1).expect(200);
        int outcome=result.get(0).status();
        assertTrue(Set.of(200,401,403).contains(outcome));
        if (outcome==200) {
            assertEquals(1,state("inv_outbound",out));
            amount(material(mat),"total","2");
        } else {
            assertPendingOutbound(out);
            amount(material(mat),"total","5");
        }
        reviewer.browser().get(API+"/materials").expect(401);
        System.out.println("D6_FINAL permission-removal review="+outcome+" removal=200 finalBalance="+(outcome==200 ? 2 : 5));
    }

    @Test
    void failureWritingSecondMovementRollsBackFirstBatchAndEveryOtherWrite() {
        long mat=materialCreate();
        long first=receive(mat,"5",DAY), secondBatch=receive(mat,"7",DAY.plusDays(1));
        var order=outbound(mat,"8");
        order.put("purpose","D6_FAULT_LEDGER_SECOND");
        long id=created(post(volunteer,"/outbounds",order));
        var result=review(manager,"outbounds",id,true,"真实 MySQL 第二条流水故障");
        result.expect(500);
        assertFalse(result.raw().contains("synthetic second movement failure"));
        assertPendingOutbound(id);
        amount(get(volunteer,"/batches/"+first),"remainingQuantity","5");
        amount(get(volunteer,"/batches/"+secondBatch),"remainingQuantity","7");
        System.out.println("D6_FAULT second-movement HTTP=500 rollback balances=5,7 status=pending allocations=0 movements=0 successAudit=0");
    }

    @Test
    void failureWritingFinalApprovalRollsBackBalancesAllocationsAndLedger() {
        long mat=materialCreate();
        receive(mat,"5",DAY);
        receive(mat,"7",DAY.plusDays(1));
        long id=order(mat,"8");
        review(manager,"outbounds",id,true,"D6_FAULT_STATUS").expect(500);
        assertPendingOutbound(id);
        amount(material(mat),"total","12");
        long approvedLog=scalar("SELECT COUNT(*) FROM sys_operation_log WHERE module_code='INVENTORY' AND business_type='INV_OUTBOUND' AND business_id=? AND operation_type='APPROVE_OUTBOUND'",id);
        assertEquals(0,approvedLog);
        review(manager,"outbounds",id,true,"故障解除后的再次审核").expect(200);
        amount(material(mat),"total","4");
        var reconciliation=get(manager,"/reconciliation");
        for (String key:List.of("balanceMismatches","chainMismatches","approvedInboundMismatches","approvedOutboundMismatches")) {
            assertEquals(0,reconciliation.get(key).asLong(),key);
        }
        System.out.println("D6_FAULT final-state HTTP=500 rollback balance=12 then retry=200 balance=4 discrepancy=0/0/0/0");
    }

    @Test
    void failureWritingSuccessAuditRollsBackInboundStatusBatchAndMovement() {
        long mat=materialCreate();
        var request=inbound(mat,"5",DAY);
        request.put("sourceDescription","D6_FAULT_SUCCESS_AUDIT");
        long id=created(post(volunteer,"/inbounds",request));
        review(manager,"inbounds",id,true,"数据库审计写入故障").expect(500);
        assertEquals(0,state("inv_inbound",id));
        assertEquals(0,scalar("SELECT COUNT(*) FROM inv_batch WHERE inbound_id=?",id));
        assertEquals(0,scalar("SELECT COUNT(*) FROM inv_stock_log WHERE inbound_id=?",id));
        assertEquals(0,scalar("SELECT COUNT(*) FROM sys_operation_log WHERE module_code='INVENTORY' AND business_type='INV_INBOUND' AND business_id=? "
            +"AND operation_type='APPROVE_INBOUND' AND result=1",id));
        amount(material(mat),"total","0");
        review(manager,"inbounds",id,false,"D6 合成故障单结束").expect(200);
        System.out.println("D6_FAULT success-audit HTTP=500 rollback status=pending batches=0 movements=0 successAudit=0 balance=0");
    }

    private record Member(long id,Browser browser) {}

    private static Member member(String role) {
        String username=unique("d6_user");
        Browser browser=new Browser(base);
        long id=created(browser.call("POST","/api/auth/register",Map.of("username",username,"nickname",username,"password",PASSWORD)));
        if ("VOLUNTEER".equals(role)) {
            sql.update("INSERT INTO vol_application(application_no,user_id,application_reason,status,reviewer_id,reviewed_at) "
                +"VALUES(?,?,'D6 synthetic qualification',1,?,NOW(3))",username,id,manager.id());
            sql.update("INSERT INTO vol_profile(volunteer_no,user_id,application_id,joined_at,status) VALUES(?,?,?,NOW(3),1)",
                username,id,scalar("SELECT id FROM vol_application WHERE application_no=?",username));
        }
        if (role!=null) sql.update("INSERT INTO sys_user_role(user_id,role_id) SELECT ?,id FROM sys_role WHERE role_code=?",id,role);
        browser.call("POST","/api/auth/login",Map.of("username",username,"password",PASSWORD)).expect(200);
        return new Member(id,browser);
    }

    private static String unique(String prefix) { return prefix+"_"+UUID.randomUUID().toString().substring(0,8); }
    private static long scalar(String query,Object... args) { return sql.queryForObject(query,Long.class,args); }
    private static long dict(String type,String code) {
        return scalar("SELECT i.id FROM sys_dict_item i JOIN sys_dict_type t ON t.id=i.dict_type_id WHERE t.dict_code=? AND i.item_code=?",type,code);
    }
    private static Map<String,Object> materialData() {
        return new LinkedHashMap<>(Map.of("name",unique("D6_合成物资"),"categoryId",category,"unitId",unit,
            "specification","测试标准规格","storageLocation","D6 合成库位","safetyStock","0","status",1));
    }
    private static Map<String,Object> inbound(long mat,String qty,LocalDate expiration) {
        var body=new LinkedHashMap<String,Object>(Map.of("materialId",mat,"quantity",qty,"sourceType",1,
            "sourceDescription","D6 虚构采购","storageLocation","D6 合成库位"));
        if (expiration!=null) body.put("expiryDate",expiration.toString());
        return body;
    }
    private static Map<String,Object> outbound(long mat,String qty) {
        return new LinkedHashMap<>(Map.of("materialId",mat,"quantity",qty,"purpose","D6 合成领用","outboundType",1));
    }
    private static Map<String,Object> disposal(long mat,String qty,long target) {
        var body=outbound(mat,qty);
        body.put("outboundType",2);
        body.put("targetBatchId",target);
        body.put("purpose","D6 合成过期处置");
        return body;
    }
    private static long materialCreate() { return created(post(manager,"/materials",materialData())); }
    private static long created(Result result) { return result.expect(201).get("id").asLong(); }
    private static Result post(Member user,String path,Map<String,Object> body) { return user.browser().call("POST",API+path,body); }
    private static JsonNode get(Member user,String path) { return user.browser().get(API+path).expect(200); }
    private static JsonNode material(long id) { return get(volunteer,"/materials/"+id); }
    private static JsonNode doc(Member user,String type,long id,boolean mine) { return get(user,"/"+type+"/"+id+"?mine="+mine); }
    private static Result review(Member user,String collection,long id,boolean approved,String reason) {
        return post(user,"/"+collection+"/"+id+"/review",Map.of("approved",approved,"reason",reason));
    }
    private static long receive(long material,String qty,LocalDate expiry) {
        long inbound=created(post(volunteer,"/inbounds",inbound(material,qty,expiry)));
        return review(manager,"inbounds",inbound,true,"D6 合成收货确认").expect(200).asLong();
    }
    private static long order(long material,String quantity) { return created(post(volunteer,"/outbounds",outbound(material,quantity))); }
    private static long state(String table,long id) { return scalar("SELECT status FROM "+table+" WHERE id=?",id); }
    private static void amount(JsonNode row,String name,String expected) {
        assertEquals(0,new BigDecimal(expected).compareTo(row.get(name).decimalValue()),()->name+" actual="+row.get(name));
    }
    private static List<Long> ids(JsonNode rows) {
        var list=new ArrayList<Long>();
        rows.forEach(row->list.add(row.get("batchId").asLong()));
        return list;
    }
    private static void assertPendingOutbound(long id) {
        assertEquals(0,state("inv_outbound",id));
        assertEquals(0,scalar("SELECT COUNT(*) FROM inv_batch_allocation WHERE outbound_id=?",id));
        assertEquals(0,scalar("SELECT COUNT(*) FROM inv_stock_log WHERE outbound_id=?",id));
        assertEquals(0,scalar("SELECT COUNT(*) FROM sys_operation_log WHERE module_code='INVENTORY' AND business_type='INV_OUTBOUND' AND business_id=? "
            +"AND operation_type IN ('APPROVE_OUTBOUND','APPROVE_EXPIRED_DISPOSAL') AND result=1",id));
    }
    private static List<Result> race(Supplier<Result> left,Supplier<Result> right) {
        var start=new CyclicBarrier(2);
        var a=CompletableFuture.supplyAsync(()->afterBarrier(start,"A",left));
        var b=CompletableFuture.supplyAsync(()->afterBarrier(start,"B",right));
        return List.of(a.orTimeout(20,TimeUnit.SECONDS).join(),b.orTimeout(20,TimeUnit.SECONDS).join());
    }
    private static Result afterBarrier(CyclicBarrier start,String lane,Supplier<Result> call) {
        try { start.await(3,TimeUnit.SECONDS); }
        catch (Exception failure) { throw new AssertionError("D6 race fixture barrier",failure); }
        OffsetDateTime started=OffsetDateTime.now(ZoneId.of("Asia/Shanghai"));
        Result result=call.get();
        System.out.println("D6_HTTP client="+lane+" start="+started+" end="+OffsetDateTime.now(ZoneId.of("Asia/Shanghai"))
            +" request="+result.response().request().method()+" "+result.response().uri().getPath()+" result="+result.status());
        return result;
    }
    private static void expectRace(String label,List<Result> results,int first,int second) {
        var actual=results.stream().map(Result::status).sorted().toList();
        assertEquals(List.of(first,second),actual,label);
        System.out.println("D6_RACE "+label+" firstClient="+results.get(0).status()+" secondClient="+results.get(1).status());
    }
}

