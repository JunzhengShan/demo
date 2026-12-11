import java.io.ByteArrayOutputStream;
import java.net.CookieManager;
import java.net.CookiePolicy;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Exercises the deployed application API to create related synthetic fixtures. */
public final class PackageSeed {
    private static final JsonMapper JSON=JsonMapper.builder().build();
    private static final String VOL="/api/admin/volunteer", ANI="/api/staff/animals", AD="/api/admin/adoption",
        ME="/api/me/adoption", TASK="/api/adoption/tasks", INV="/api/inventory";
    private static final LocalDate TODAY=LocalDate.now(ZoneId.of("Asia/Shanghai"));
    private static final String NOW=TODAY+"T10:00", YESTERDAY=TODAY.minusDays(1)+"T09:00";
    private static String origin, password;
    private static byte[] photo;
    private static Browser admin;
    private static int identitySequence;

    public static void main(String[] args) {
        try {
            origin="http://127.0.0.1:"+Integer.parseInt(args[0]);
            String marker=args[1];
            if (!marker.matches("[0-9a-f]{32}")) throw new IllegalArgumentException();
            password=System.getenv("D8_DEMO_PASSWORD");
            photo=Files.readAllBytes(Path.of(args[2]));
            seed(marker,args[3],args[4],args[5]);
        } catch (Exception failure) {
            System.err.println(failure instanceof SeedError ? failure.getMessage() : "合成演示初始化失败，未切换当前演示库。");
            System.exit(1);
        }
    }

    private static void seed(String marker,String port,String schema,String account) throws Exception {
        admin=new Browser();
        admin.login("demo_admin");
        var people=new LinkedHashMap<String,Person>();
        String[] users={"public","vol","helper","pending","rejected","revoked","observer","blocked"};
        String[] nicknames={"公众领养者","志愿者一","志愿者二","待审志愿者","驳回志愿者","历史志愿者","第二位公众","历史黑名单"};
        for (int i=0;i<users.length;i++) {
            var user=new Browser();
            String username="demo_"+users[i];
            long id=id(user.post("/api/auth/register",201,data("username",username,"password",password,
                "nickname","合成 · "+nicknames[i])));
            user.login(username);
            user.post("/api/me/identity",200,data("realName","合成姓名"+(i+1),"idNumber",identitySample()));
            people.put(users[i],new Person(id,username,user));
        }
        Person volunteer=people.get("vol"), helper=people.get("helper"), publicUser=people.get("public"), observer=people.get("observer");
        for (String suffix:List.of("vol","helper","pending","rejected","revoked")) {
            Person person=people.get(suffix);
            long application=id(person.web.post("/api/me/volunteer/applications",201,data("reason","演示志愿资格申请",
                "experience","合成社区服务经历")));
            if (!suffix.equals("pending")) {
                admin.post(VOL+"/applications/"+application+"/review",200,data("approved",!suffix.equals("rejected"),"comment",
                    suffix.equals("rejected") ? "合成驳回示例，请补充服务安排" : "合成人工审核完成"));
            }
            if (suffix.equals("revoked")) {
                var profiles=admin.get(VOL+"/profiles?q="+person.name+"&size=20");
                long profile=id(profiles.get("items").get(0));
                admin.post(VOL+"/profiles/"+profile+"/revoke",200,note("合成资格取消记录"));
            } else if (!suffix.equals("pending") && !suffix.equals("rejected")) {
                person.web.login(person.name);
            }
        }

        long reviewer=id(admin.post("/api/admin/users",201,data("username","demo_reviewer","password",password,"nickname","合成 · 独立审核员")));
        admin.post("/api/admin/users/"+reviewer+"/roles",200,data("roleCode","ADMIN"));

        long notice=id(admin.post("/api/admin/notices",201,data("noticeType","GENERAL","title","测试版开放日公告",
             "content","这是一条合成公告。请使用测试账号练习浏览、领养、志愿服务和物资管理。")));
        admin.post("/api/admin/notices/"+notice+"/publish",200,null);
        long species=choice(admin.get("/api/public/animals/species"),"猫");
        long heal=animal(volunteer,species,"阿福 · 救治中",0);
        long open=animal(volunteer,species,"栗子 · 可申请",1);
        long initial=animal(volunteer,species,"豆包 · 待初审",1);
        long home=animal(volunteer,species,"团团 · 待家访",1);
        long verify=animal(volunteer,species,"花卷 · 待家访复核",1);
        long agreement=animal(volunteer,species,"云朵 · 待协议",1);
        long adopted=animal(volunteer,species,"米粒 · 已领养",1);
        animal(volunteer,species,"远星 · 离世档案",3);
        long history=animal(volunteer,species,"贝壳 · 历史申请",1);
        rescue(volunteer,species,"新芽 · 建档待审");

        long medical=id(volunteer.web.multipart(ANI+"/medical",201,data("animalId",heal,"medicalType","TREATMENT",
            "medicalTime",YESTERDAY,"medicalTitle","合成诊疗与观察","medicalDescription","合成病历，供受控附件核对"),true));
        admin.post(ANI+"/medical/"+medical+"/review",200,approve("合成医疗审批"));
        volunteer.web.multipart(ANI+"/medical",201,data("animalId",heal,"medicalType","DEWORMING","medicalTime",YESTERDAY,
            "medicalTitle","合成驱虫待审","medicalDescription","演示待审核资料"),false);
        volunteer.web.post(ANI+"/care",201,data("animalId",heal,"careTime",YESTERDAY,
            "careContent","合成喂食和养护","abnormal",true,"abnormalDescription","食量偏少，建议继续观察"));

        apply(publicUser,initial);
        long homeApplication=apply(publicUser,home);
        stage(homeApplication,1,true);
        assignHome(homeApplication,volunteer);
        long reviewApplication=apply(observer,verify);
        stage(reviewApplication,1,true);
        doHome(assignHome(reviewApplication,volunteer),volunteer);
        long agreementApplication=apply(publicUser,agreement);
        stage(agreementApplication,1,true);
        doHome(assignHome(agreementApplication,helper),helper);
        stage(agreementApplication,2,true);
        long completed=apply(publicUser,adopted);
        stage(completed,1,true);
        doHome(assignHome(completed,helper),helper);
        stage(completed,2,true);
        long relation=admin.multipart(AD+"/applications/"+completed+"/review/3",200,data("approved",true,"reason","合成协议核对",
            "agreementNo","D8A-DEMO-001","agreementDate",TODAY.toString()),true).asLong();
        admin.post(AD+"/relations/"+relation+"/followups",201,data("plannedDate",TODAY.plusDays(2).toString(),
            "assignee",volunteer.id,"reason","合成回访计划"));
        long reviewFollow=admin.post(AD+"/relations/"+relation+"/followups",201,data("plannedDate",TODAY.toString(),
            "assignee",helper.id,"reason","合成需要审核的回访")).asLong();
        helper.web.multipart(TASK+"/followups/"+reviewFollow+"/submit",200,data("actualDate",TODAY.toString(),
            "condition","合成动物适应状态","content","合成回访材料，等待管理员审核","abnormal",false),true);
        long rejection=apply(observer,history);
        stage(rejection,1,false);
        long withdrawal=apply(publicUser,history);
        publicUser.web.post(ME+"/applications/"+withdrawal+"/withdraw",200,note("合成撤回历史"));
        long block=admin.post(AD+"/blacklist",201,data("userId",people.get("blocked").id,"reason","合成历史限制演练")).asLong();
        admin.post(AD+"/blacklist/"+block+"/release",200,note("合成历史限制解除"));

        long food=material("合成猫粮","食品","件",null);
        long supplies=material("合成棉垫","耗材","件",null);
        material("合成护理用品","药品","件",30);
        long aged=receipt(volunteer,food,"10",TODAY.minusDays(1),true,2);
        receipt(volunteer,food,"4",TODAY.plusDays(2),true,1);
        receipt(volunteer,food,"4",null,true,2);
        receipt(volunteer,supplies,"8",null,true,1);
        long historical=issue(volunteer,supplies,"2",1,null);
        admin.post(INV+"/outbounds/"+historical+"/review",200,approve("合成出库台账"));
        receipt(volunteer,food,"6",TODAY.plusDays(25),false,2);
        issue(volunteer,food,"6",1,null);
        long expired=admin.get(INV+"/inbounds/"+aged+"?mine=false").get("batchId").asLong();
        issue(volunteer,food,"2",2,expired);

        donations(publicUser,volunteer);
        long vaccine=id(volunteer.web.multipart(ANI+"/medical",201,data("animalId",heal,"medicalType","VACCINE",
            "medicalTime",YESTERDAY,"medicalTitle","合成疫苗接种","medicalDescription","合成例行接种记录",
            "nextDueDate",TODAY.plusDays(5).toString()),false));
        admin.post(ANI+"/medical/"+vaccine+"/review",200,approve("合成接种审核"));
        String service="/api/admin/service/tasks";
        admin.post(service,200,data("title","周末猫舍例行养护","roleName","日常养护","startsAt",TODAY.plusDays(2)+"T09:00",
            "endsAt",TODAY.plusDays(2)+"T11:00","capacity",4,"content","清洁猫舍并检查饮水","location","合成救助站猫舍"));
        long task=id(admin.get(service).get(0));
        admin.post(service+"/"+task+"/state?publish=true",200,null);
        volunteer.web.post("/api/volunteer/service/tasks/"+task+"/booking",200,null);
        historyFixture(port,schema,account,volunteer.id,reviewer);
        long stocktake=id(admin.post("/api/admin/stock/counts?material="+supplies,200,null));
        var snapshot=admin.get("/api/admin/stock/counts/"+stocktake);
        for (var batch:snapshot.path("lines")) {
            admin.put("/api/admin/stock/counts/"+stocktake+"/batches/"+batch.path("batch_id").asLong(),
                data("quantity",batch.path("book_quantity").asDouble()+1));
        }
        admin.post("/api/admin/stock/counts/"+stocktake+"/submit",200,null);
        var board=admin.get("/api/workbench/admin");
        for (String key:List.of("qualification","rescue","medical","initial","homeReview","agreement","followReview",
                "inbound","outbound","disposal","donationReview","donationFunds","donationGoods","donationInbound")) {
            if (board.path(key).asLong()<1) throw new SeedError("演示待办缺失："+key);
        }
        var stock=admin.get(INV+"/materials/"+food);
        if (stock.path("total").asInt()!=18 || stock.path("expired").asInt()!=10 || stock.path("usable").asInt()!=8) {
            throw new SeedError("演示库存未达到 18／10／8 初始数据");
        }
        var reconciliation=admin.get(INV+"/reconciliation");
        for (String key:List.of("balanceMismatches","chainMismatches","approvedInboundMismatches","approvedOutboundMismatches")) {
            if (reconciliation.path(key).asLong()!=0) throw new SeedError("演示库存对账失败");
        }
        var guest=new Browser();
        if (!guest.get("/api/public/animals/"+initial).get("occupied").asBoolean()
                || guest.get("/api/public/animals/"+open).get("occupied").asBoolean()) throw new SeedError("公开状态不一致");
        long photoId=guest.get("/api/public/animals/"+open+"/photos").get(0).asLong();
        guest.bytes("/api/public/animal-photos/"+photoId,200);
        admin.post("/api/admin/notices",201,data("noticeType","GENERAL","title","D8-A 演示环境校验","content",marker));
        System.out.println("演示场景、已发布公告、受控照片、库存与账号校验完成。");
    }

    private static void historyFixture(String port,String schema,String account,long volunteer,long operator) throws Exception {
        if (!schema.matches("animal_rescue_demo_[0-9a-f]{12}") || !account.equals("ar_demo_"+schema.substring(19)))
            throw new SeedError("历史样例要求独立合成演示库");
        String jdbc="jdbc:mysql://127.0.0.1:"+Integer.parseInt(port)+"/"+schema
            +"?sslMode=PREFERRED&allowPublicKeyRetrieval=true&connectionTimeZone=%2B08:00";
        try (var db=java.sql.DriverManager.getConnection(jdbc,account,System.getenv("D8_RUNTIME_SECRET"))) {
            db.setAutoCommit(false);
            var day=TODAY.minusDays(1);
            try (var task=db.prepareStatement("""
                INSERT INTO vol_service_task(title,role_name,starts_at,ends_at,capacity,content,location,status,created_by)
                VALUES ('合成 · 动物照护训练','日常养护',?,?,3,'喂食及清洁','合成救助站','PUBLISHED',?)
                """,java.sql.Statement.RETURN_GENERATED_KEYS)) {
                task.setObject(1,day.atTime(9,0)); task.setObject(2,day.atTime(11,0)); task.setLong(3,operator);
                task.executeUpdate();
                try (var keys=task.getGeneratedKeys(); var booking=db.prepareStatement("""
                    INSERT INTO vol_service_booking(task_id,user_id,checked_in_at,checked_out_at,minutes,evaluation,evaluated_by,evaluated_at)
                    VALUES (?,?,?,?,105,'按要求完成照护和清洁',?,?)
                    """)) {
                    if (!keys.next()) throw new SeedError("志愿服务历史样例写入失败");
                    booking.setLong(1,keys.getLong(1)); booking.setLong(2,volunteer);
                    booking.setObject(3,day.atTime(9,5)); booking.setObject(4,day.atTime(10,50));
                    booking.setLong(5,operator); booking.setObject(6,day.atTime(11,5)); booking.executeUpdate();
                }
            }
            db.commit();
        }
    }

    private static void donations(Person donor,Person volunteer) throws Exception {
        String mine="/api/me/donations", desk="/api/admin/donations";
        var funds=data("kind",1,"anonymous",true,"declaredAmount","150.00","intent","合成动物诊疗支持",
            "contact","00000000000","remarks","演示资金登记");
        long done=id(donor.web.multipart(mine,201,funds,true));
        admin.post(desk+"/"+done+"/review",200,approve("合成登记审核"));
        admin.post(desk+"/"+done+"/funds",200,data("amount","125.50","receivedAt",YESTERDAY,"note","合成到账流水编号"));
        admin.post(desk+"/"+done+"/publication",200,data("published",true,"purpose","救助动物诊疗"));
        long waiting=id(donor.web.multipart(mine,201,funds,false));
        admin.post(desk+"/"+waiting+"/review",200,approve("待人工核实到账"));
        donor.web.multipart(mine,201,funds,false);
        long rejected=id(donor.web.multipart(mine,201,funds,false));
        admin.post(desk+"/"+rejected+"/review",200,data("approved",false,"reason","合成登记须补充资料"));
        long withdrawn=id(donor.web.multipart(mine,201,funds,false));
        donor.web.post(mine+"/"+withdrawn+"/withdraw",200,null);

        long blankets=material("合成捐赠保暖毯","耗材","件",null);
        long category=choice(admin.get(INV+"/dictionaries/MATERIAL_CATEGORY"),"耗材");
        long unit=choice(admin.get(INV+"/dictionaries/MATERIAL_UNIT"),"件");
        var goods=data("kind",2,"anonymous",false,"materialName","保暖毯","categoryId",category,"unitId",unit,
            "declaredQuantity","5","specification","独立封装","handoff","站点交接","contact","00000000000");
        var received=data("materialId",blankets,"quantity","4","specification","独立包装","storageLocation","演示交接区",
            "receivedAt",YESTERDAY,"note","合成实际收货");
        long goodsDone=id(donor.web.multipart(mine,201,goods,true));
        admin.post(desk+"/"+goodsDone+"/review",200,approve("合成物资初审"));
        admin.post(desk+"/"+goodsDone+"/goods",200,received);
        long inbound=id(volunteer.web.post("/api/donation/inbound/"+goodsDone,201,null));
        admin.post(INV+"/inbounds/"+inbound+"/review",200,approve("合成物资入库审核"));
        admin.post(desk+"/"+goodsDone+"/publication",200,data("published",true,"publicName","合成公益支持者","purpose","站内保暖"));
        long goodsReceived=id(donor.web.multipart(mine,201,goods,false));
        admin.post(desk+"/"+goodsReceived+"/review",200,approve("待安排关联入库"));
        admin.post(desk+"/"+goodsReceived+"/goods",200,received);
        long goodsWaiting=id(donor.web.multipart(mine,201,goods,false));
        admin.post(desk+"/"+goodsWaiting+"/review",200,approve("待实际收货确认"));
        var stats=admin.get(desk+"/stats").get("totals");
        if (stats.get("completed").asInt()!=2 || stats.get("funds").decimalValue().compareTo(new java.math.BigDecimal("125.50"))!=0) {
            throw new SeedError("捐赠演示统计不一致");
        }
        if (new Browser().get("/api/public/donations").get("total").asInt()!=2) throw new SeedError("捐赠演示公示不一致");
    }

    private static long animal(Person submitter,long species,String label,int target) throws Exception {
        long request=rescue(submitter,species,label);
        long id=admin.post(ANI+"/rescues/"+request+"/review",200,approve("合成建档审批")).get("animalId").asLong();
        if (target>0) {
            long photo=id(admin.get(ANI+"/archives/"+id+"/photos").get(0));
            if (target==1) admin.put(ANI+"/archives/"+id+"/photos/"+photo,data("cover",true,"visible",true,"sortOrder",0));
            admin.post(ANI+"/archives/"+id+"/status",200,data("status",target,"reason","合成历史状态"));
        }
        return id;
    }

    private static long rescue(Person submitter,long species,String label) throws Exception {
        return id(submitter.web.multipart(ANI+"/rescues",201,data("details",data("animalName",label,"speciesId",species,
            "gender",2,"estimatedAgeMonths",7,"rescueTime",YESTERDAY,"rescueLocation","虚构的演示巡查点",
            "healthDescription","合成观察记录","personality","演示配图，不对应特定真实动物")),true));
    }

    private static long apply(Person who,long animal) throws Exception {
        return id(who.web.multipart(ME+"/applications",201,data("animalId",animal,"phone","00000000000","address","虚构演示地点",
            "environment","合成居住描述","experience","合成照护经历","reason","演示领养申请","commitment","测试承诺"),false));
    }
    private static void stage(long application,int stage,boolean approved) throws Exception {
        admin.multipart(AD+"/applications/"+application+"/review/"+stage,200,
            data("approved",approved,"reason",approved ? "合成审批通过" : "合成驳回，资料待补齐"),false);
    }
    private static long assignHome(long application,Person volunteer) throws Exception {
        return admin.post(AD+"/applications/"+application+"/home",200,data("assignee",volunteer.id,"scheduledAt",NOW,
            "reason","合成家访分配")).asLong();
    }
    private static void doHome(long task,Person volunteer) throws Exception {
        volunteer.web.multipart(TASK+"/homes/"+task+"/submit",200,data("visitAt",NOW,"content","合成家访记录",
            "environment","虚构照护条件","recommendation",1),true);
    }
    private static long material(String name,String category,String unit,Integer life) throws Exception {
        var value=data("name",name,"categoryId",choice(admin.get(INV+"/dictionaries/MATERIAL_CATEGORY"),category),
            "unitId",choice(admin.get(INV+"/dictionaries/MATERIAL_UNIT"),unit),
            "specification","测试包装","storageLocation","合成库位 A 区","status",1,"safetyStock",2);
        if (life!=null) value.put("shelfLifeDays",life);
        return id(admin.post(INV+"/materials",201,value));
    }
    private static long receipt(Person who,long material,String quantity,LocalDate expiry,boolean approved,int source) throws Exception {
        var request=data("materialId",material,"quantity",quantity,"sourceType",source,"sourceDescription","合成入库来源",
            "storageLocation","合成库位 A 区");
        if (expiry!=null) request.put("expiryDate",expiry.toString());
        long id=id(who.web.post(INV+"/inbounds",201,request));
        if (approved) admin.post(INV+"/inbounds/"+id+"/review",200,approve("合成实物验收"));
        return id;
    }
    private static long issue(Person who,long material,String quantity,int type,Long target) throws Exception {
        var request=data("materialId",material,"quantity",quantity,"outboundType",type,"purpose","合成领用或处置");
        if (target!=null) request.put("targetBatchId",target);
        return id(who.web.post(INV+"/outbounds",201,request));
    }
    private static long choice(JsonNode data,String label) {
        for (var row:data) if (label.equals(row.get("label").asText())) return id(row);
        throw new SeedError("基础字典缺少 "+label);
    }
    private static long id(JsonNode data) { return data.get("id").asLong(); }
    private static Map<String,Object> note(String reason) { return data("reason",reason); }
    private static Map<String,Object> approve(String reason) { return data("approved",true,"reason",reason); }
    private static Map<String,Object> data(Object... pairs) {
        var map=new LinkedHashMap<String,Object>();
        for (int i=0;i<pairs.length;i+=2) map.put((String)pairs[i],pairs[i+1]);
        return map;
    }

    private static String identitySample() {
        String prefix="99000019960101"+"%03d".formatted(++identitySequence);
        int[] weights={7,9,10,5,8,4,2,1,6,3,7,9,10,5,8,4,2};
        int sum=0;
        for (int i=0;i<weights.length;i++) sum+=(prefix.charAt(i)-'0')*weights[i];
        return prefix+"10X98765432".charAt(sum%11);
    }
    private record Person(long id,String name,Browser web) {}
    private static final class SeedError extends RuntimeException { SeedError(String message){ super(message); } }

    private static final class Browser {
        private final HttpClient client=HttpClient.newBuilder().cookieHandler(new CookieManager(null,CookiePolicy.ACCEPT_ALL))
            .connectTimeout(Duration.ofSeconds(4)).build();
        void login(String username) throws Exception { post("/api/auth/login",200,data("username",username,"password",password)); }
        JsonNode get(String path) throws Exception { return json(path,"GET",200,null,null); }
        JsonNode post(String path,int status,Object request) throws Exception {
            return json(path,"POST",status,"application/json",request==null ? null : JSON.writeValueAsBytes(request));
        }
        void put(String path,Object request) throws Exception {
            json(path,"PUT",200,"application/json",JSON.writeValueAsBytes(request));
        }
        JsonNode multipart(String path,int status,Object values,boolean attach) throws Exception {
            String boundary="D8-"+UUID.randomUUID();
            var buffer=new ByteArrayOutputStream();
            buffer.write(("--"+boundary+"\r\nContent-Disposition: form-data; name=\"data\"\r\nContent-Type: application/json\r\n\r\n")
                .getBytes(StandardCharsets.UTF_8));
            buffer.write(JSON.writeValueAsBytes(values));
            if (attach) {
                buffer.write(("\r\n--"+boundary+"\r\nContent-Disposition: form-data; name=\"files\"; filename=\"animal-demo.png\"\r\n"
                    +"Content-Type: image/png\r\n\r\n").getBytes(StandardCharsets.UTF_8));
                buffer.write(photo);
            }
            buffer.write(("\r\n--"+boundary+"--\r\n").getBytes(StandardCharsets.UTF_8));
            return json(path,"POST",status,"multipart/form-data; boundary="+boundary,buffer.toByteArray());
        }
        void bytes(String path,int status) throws Exception { request(path,"GET",status,null,null); }
        private JsonNode json(String path,String method,int status,String contentType,byte[] body) throws Exception {
            var result=request(path,method,status,contentType,body);
            return JSON.readTree(result).get("data");
        }
        private byte[] request(String path,String method,int status,String contentType,byte[] body) throws Exception {
            var builder=HttpRequest.newBuilder(URI.create(origin+path)).timeout(Duration.ofSeconds(18)).header("Accept","application/json");
            if (!method.equals("GET")) {
                var csrf=get("/api/auth/csrf");
                builder.header(csrf.get("header").asText(),csrf.get("token").asText());
            }
            if (contentType!=null) builder.header("Content-Type",contentType);
            var request=builder.method(method,body==null ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofByteArray(body)).build();
            var response=client.send(request,HttpResponse.BodyHandlers.ofByteArray());
            if (response.statusCode()!=status) throw new SeedError(method+" "+path+" 返回 HTTP "+response.statusCode()+"，预期 "+status);
            return response.body();
        }
    }
}
