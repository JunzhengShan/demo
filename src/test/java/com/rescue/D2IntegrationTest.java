package com.rescue;

import static org.junit.jupiter.api.Assertions.*;

import java.net.CookieManager;
import java.net.CookiePolicy;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import org.junit.jupiter.api.*;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.web.server.servlet.context.ServletWebServerApplicationContext;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

class D2IntegrationTest {
    static final int TEST_PORT=Integer.parseInt(System.getenv().getOrDefault("AR_TEST_PORT","3307"));
    private static final JsonMapper JSON = new JsonMapper();
    private static final String PASSWORD = "test-" + UUID.randomUUID();
    private static final String RUN = UUID.randomUUID().toString().replace("-", "").substring(0, 12);
    private static ConfigurableApplicationContext app;
    private static JdbcTemplate db;
    private static String origin;
    private static String adminUser;
    private static long adminId;

    @BeforeAll
    static void boot() {
        assertEquals("animal_rescue_system_d2_test_20261201",System.getenv("AR_DB_SCHEMA"),
                "Integration tests require the isolated D2 schema");
        assertEquals("animal_rescue_d2_test",System.getenv("AR_DB_USER"),"Integration tests require the test account");
        app = SpringApplication.run(AnimalRescueApplication.class,"--server.port=0","--spring.main.banner-mode=off");
        origin = "http://127.0.0.1:" + ((ServletWebServerApplicationContext) app).getWebServer().getPort();
        db = app.getBean(JdbcTemplate.class);
        assertEquals("animal_rescue_system_d2_test_20261201",db.queryForObject("SELECT DATABASE()",String.class));
        assertEquals(Integer.toString(TEST_PORT),db.queryForObject("SELECT @@port",String.class));
        adminUser = user("admin");
        adminId = register(new Browser(),adminUser);
        rawGrant(adminId,"ADMIN");
    }

    @AfterAll
    static void stop() {
        if (app != null) app.close();
    }

    @Test
    void registrationLoginSessionLogout() {
        Browser b = new Browser();
        String username = user("lifecycle");
        register(b,username);
        login(b,username,PASSWORD);
        JsonNode state = b.get("/api/auth/session").expect(200);
        assertTrue(state.get("authenticated").asBoolean());
        assertEquals(Set.of("ADOPTER","DONOR"),set(state.get("roles")));
        b.call("POST","/api/auth/logout",null).expect(200);
        assertFalse(b.get("/api/auth/session").expect(200).get("authenticated").asBoolean());
    }

    @Test
    void duplicateUsernameAndHashedPassword() {
        Browser b = new Browser();
        String username = user("duplicate");
        long id = register(b,username);
        b.call("POST","/api/auth/register",registration(username.toUpperCase())).expect(409);
        String stored = db.queryForObject("SELECT password_hash FROM sys_user WHERE id=?",String.class,id);
        assertTrue(stored.startsWith("$2") && !stored.contains(PASSWORD));
        assertTrue(app.getBean(PasswordEncoder.class).matches(PASSWORD,stored));
    }

    @Test
    void wrongPasswordAndLoginSessionRotation() {
        Browser b = new Browser();
        String username = user("incorrect");
        register(b,username);
        b.call("POST","/api/auth/login",Map.of("username",username,"password",PASSWORD+"x")).expect(401);
        String old = b.cookie();
        login(b,username,PASSWORD);
        assertNotEquals(old,b.cookie());
    }

    @Test
    void guestPublicAndUnauthenticatedProtected() {
        Browser guest = new Browser();
        assertEquals(200,guest.get("/").status());
        assertEquals(200,guest.get("/notices.html").status());
        guest.get("/api/public/notices").expect(200);
        guest.get("/api/me").expect(401);
        guest.get("/api/admin/users").expect(401);
        assertEquals(302,guest.get("/profile.html").status());
    }

    @Test
    void permissionAndObjectIsolationWithMaskedAdminView() {
        Browser one = new Browser(), two = new Browser();
        String first = user("owner");
        long id = register(one,first);
        String second = user("other");
        register(two,second);
        login(one,first,PASSWORD);
        login(two,second,PASSWORD);
        one.call("PATCH","/api/me",Map.of("nickname","合成账号","phone","000-000-0000","email","private@example.invalid")).expect(200);
        two.get("/api/admin/users/"+id).expect(403);
        two.get("/api/me/"+id).expect(404);
        two.call("PATCH","/api/me",Map.of("id",id,"nickname","本账号")).expect(200);
        assertEquals("合成账号",one.get("/api/me").expect(200).get("nickname").asText());
        assertEquals("***@example.invalid",admin().get("/api/admin/users/"+id).expect(200).get("email").asText());
    }

    @Test
    void identityUniqueMaskedAndEncrypted() {
        Browser one = new Browser(), two = new Browser();
        String first = user("ident"), second = user("ident2");
        long id = register(one,first); register(two,second);
        login(one,first,PASSWORD); login(two,second,PASSWORD);
        String number = syntheticId(0);
        var data = Map.of("realName","合成姓名","idNumber"," " + number.toLowerCase() + " ");
        one.call("POST","/api/me/identity",data).expect(200);
        var view = one.get("/api/me/identity");
        assertTrue(view.expect(200).get("maskedIdNumber").asText().endsWith(number.substring(14)));
        assertFalse(view.raw().contains(number));
        assertFalse(view.raw().contains("合成姓名"));
        assertTrue(view.raw().contains("官方认证"));
        one.call("POST","/api/me/identity",data).expect(409);
        two.call("POST","/api/me/identity",data).expect(409);
        assertEquals(47,db.queryForObject("SELECT OCTET_LENGTH(id_card_encrypted) FROM sys_user_identity WHERE user_id=?",Integer.class,id));
        assertEquals(64,db.queryForObject("SELECT LENGTH(id_card_digest) FROM sys_user_identity WHERE user_id=?",Integer.class,id));
    }

    @Test
    void identityRejectsIncorrectChecksumAndDates() {
        Browser browser = member("checksum");
        String number = syntheticId(1);
        String wrong = number.substring(0,17) + (number.endsWith("0") ? "1" : "0");
        var invalid = browser.call("POST","/api/me/identity",Map.of("realName","合成信息","idNumber",wrong));
        invalid.expect(400);
        assertFalse(invalid.raw().contains(wrong));
        browser.call("POST","/api/me/identity",Map.of("realName","合成信息","idNumber","990000200002310010")).expect(400);
    }

    @Test
    void concurrentIdentityRace() {
        Browser one = member("race1"), two = member("race2");
        String number = syntheticId(3);
        Map<String,String> payload = Map.of("realName","合成并发","idNumber",number);
        var a = CompletableFuture.supplyAsync(() -> one.call("POST","/api/me/identity",payload));
        var b = CompletableFuture.supplyAsync(() -> two.call("POST","/api/me/identity",payload));
        assertEquals(Set.of(200,409),Set.of(a.join().status(),b.join().status()));
    }

    @Test
    void roleUnionRequiresVolunteerQualification() {
        Browser b = new Browser();
        String username = user("volunteer");
        long id = register(b,username); login(b,username,PASSWORD);
        rawGrant(id,"VOLUNTEER");
        b.get("/api/volunteer/entry").expect(403);
        db.update("INSERT INTO vol_application(application_no,user_id,application_reason,status) VALUES(?,?,'synthetic fixture',0)",username,id);
        long application = db.queryForObject("SELECT id FROM vol_application WHERE application_no=?",Long.class,username);
        db.update("INSERT INTO vol_profile(volunteer_no,user_id,application_id,joined_at,status) VALUES(?,?,?,NOW(3),1)",username,id,application);
        b.get("/api/volunteer/entry").expect(403);
        db.update("UPDATE vol_application SET status=1,reviewer_id=?,reviewed_at=NOW(3) WHERE id=?",adminId,application);
        var state = b.get("/api/auth/session").expect(200);
        assertEquals(Set.of("ADOPTER","DONOR","VOLUNTEER"),set(state.get("roles")));
        assertTrue(set(state.get("permissions")).containsAll(Set.of("account:self","adoption:apply","animal:care:create")));
        b.get("/api/volunteer/entry").expect(200);
        db.update("UPDATE vol_profile SET status=0,revoked_at=NOW(3),revoke_reason='synthetic test' WHERE user_id=?",id);
        b.get("/api/volunteer/entry").expect(403);
    }

    @Test
    void grantRejectsDuplicatesUnknownAndVolunteerBypass() {
        Browser b = admin();
        long id = register(new Browser(),user("grant"));
        String path = "/api/admin/users/"+id+"/roles";
        b.call("POST",path,Map.of("roleCode","DONOR")).expect(409);
        b.call("POST",path,Map.of("roleCode","UNKNOWN")).expect(400);
        b.call("POST",path,Map.of("roleCode","VOLUNTEER")).expect(403);
        b.call("DELETE",path+"/VOLUNTEER",null).expect(403);
        b.get(path).expect(200);
    }

    @Test
    void roleRevocationInvalidatesOldSessionsAndPreservesOtherRoles() {
        Browser a = admin(), member = new Browser(), second = new Browser();
        String name = user("revoke");
        long id = register(member,name);
        login(member,name,PASSWORD);
        login(second,name,PASSWORD);
        String path = "/api/admin/users/"+id+"/roles";
        a.call("POST",path,Map.of("roleCode","ADMIN")).expect(200);
        member.get("/api/admin/users").expect(200);
        long before = db.queryForObject("SELECT session_version FROM sys_user WHERE id=?",Long.class,id);
        a.call("DELETE",path+"/ADMIN",null).expect(200);
        assertEquals(before+1,db.queryForObject("SELECT session_version FROM sys_user WHERE id=?",Long.class,id));
        member.get("/api/admin/users").expect(401);
        second.get("/api/me").expect(401);
        login(member,name,PASSWORD);
        assertEquals(Set.of("ADOPTER","DONOR"),set(member.get("/api/auth/session").expect(200).get("roles")));
        member.get("/api/admin/users").expect(403);
        member.get("/api/me").expect(200);
    }

    @Test
    void disableAndReenableDoesNotReviveSession() {
        Browser a = admin(), member = new Browser();
        String name = user("disable");
        long id = register(member,name); login(member,name,PASSWORD);
        String path = "/api/admin/users/"+id+"/status";
        a.call("PATCH",path,Map.of("status",0)).expect(200);
        member.get("/api/me").expect(401);
        a.call("PATCH",path,Map.of("status",1)).expect(200);
        member.get("/api/me").expect(401);
        login(member,name,PASSWORD);
    }

    @Test
    void ownPasswordChangeAndAdminResetInvalidateSessions() {
        Browser a = admin(), one = new Browser(), two = new Browser();
        String name = user("password");
        long id = register(one,name);
        login(one,name,PASSWORD); login(two,name,PASSWORD);
        String next = "Test-next-" + UUID.randomUUID(), reset = "Test-reset-" + UUID.randomUUID();
        one.call("PUT","/api/me/password",Map.of("currentPassword",PASSWORD,"newPassword",next)).expect(200);
        two.get("/api/me").expect(401);
        login(two,name,next);
        a.call("PUT","/api/admin/users/"+id+"/password",Map.of("newPassword",reset)).expect(200);
        two.get("/api/me").expect(401);
        login(one,name,reset);
    }

    @Test
    void rolePermissionScopeAuditAndImmediateChange() {
        Browser a = admin(), b = member("changeperm");
        String path = "/api/admin/roles/ADOPTER/permissions";
        Set<String> original = set(a.get(path).expect(200).get("permissions"));
        a.call("PUT",path,Map.of("permissions",Set.of("system:user:manage"))).expect(403);
        a.call("PUT","/api/admin/roles/ADMIN/permissions",Map.of("permissions",Set.of())).expect(403);
        try {
            a.call("PUT",path,Map.of("permissions",Set.of("account:self"))).expect(200);
            b.get("/api/me/identity").expect(403);
            b.get("/api/me").expect(200);
            assertTrue(a.get("/api/admin/logs?size=30").raw().contains("UPDATE_ROLE_PERMISSIONS"));
        } finally {
            a.call("PUT",path,Map.of("permissions",original)).expect(200);
        }
    }

    @Test
    void seededCoreDictionaryProtectedAndCustomDictionaryMaintained() {
        Browser a = admin();
        String base = "/api/admin/dictionary/types";
        long core = a.get(base+"?q=ANIMAL_STATUS").expect(200).get("items").get(0).get("id").asLong();
        a.call("PUT",base+"/"+core,Map.of("name","动物状态","status",0)).expect(409);
        a.call("POST",base+"/"+core+"/items",Map.of("code","EXTRA","label","合成","status",1,"sortOrder",20)).expect(409);
        long custom = a.call("POST",base,Map.of("code","D2_"+RUN,"name","合成字典","status",1)).expect(201).get("id").asLong();
        long item = a.call("POST",base+"/"+custom+"/items",Map.of("code","SYNTHETIC","label","合成","status",1,"sortOrder",9)).expect(201).get("id").asLong();
        a.call("PUT",base+"/"+custom+"/items/"+item,Map.of("label","合成测试","status",0,"sortOrder",3)).expect(200);
        var itemView = a.get(base+"/"+custom+"/items").expect(200).get("items").get(0);
        assertEquals(0,itemView.get("status").asInt());
        assertEquals(3,itemView.get("sortOrder").asInt());
    }

    @Test
    void noticeDraftPublishUpdateWithdrawAndContentSecurityPolicy() {
        Browser a = admin(), guest = new Browser();
        String base = "/api/admin/notices", content = "<script>synthetic()</script>";
        long id = a.call("POST",base,Map.of("title","Synthetic "+RUN,"content",content,"noticeType","GENERAL")).expect(201).get("id").asLong();
        String pub = "/api/public/notices/"+id;
        guest.get(pub).expect(404);
        a.call("POST",base+"/"+id+"/publish",null).expect(200);
        assertEquals(content,guest.get(pub).expect(200).get("content").asText());
        assertTrue(guest.get("/notice.html?id="+id).header("Content-Security-Policy").contains("script-src 'self'"));
        a.call("PUT",base+"/"+id,Map.of("title","Synthetic revised "+RUN,"content","updated","noticeType","GENERAL")).expect(200);
        assertEquals("updated",guest.get(pub).expect(200).get("content").asText());
        a.call("POST",base+"/"+id+"/withdraw",null).expect(200);
        guest.get(pub).expect(404);
    }

    @Test
    void csrfAndInputValidation() {
        Browser b = new Browser();
        b.raw("POST","/api/auth/register",registration(user("csrf")),null,null).expect(403);
        b.call("POST","/api/auth/register",Map.of("username","<svg>","nickname","合成","password",PASSWORD)).expect(400);
        b.call("POST","/api/auth/register",Map.of("username",user("short"),"nickname","合成","password","short")).expect(400);
        b.get("/api/public/notices?page=0").expect(400);
    }

    @Test
    void loggingAndSensitiveResponses() {
        Browser a = admin(), member = member("privacy");
        String number = syntheticId(4);
        member.call("POST","/api/me/identity",Map.of("realName","合成日志","idNumber",number)).expect(200);
        var log = a.get("/api/admin/logs?size=50");
        log.expect(200);
        assertTrue(log.raw().contains("BIND_IDENTITY"));
        assertFalse(log.raw().contains(PASSWORD));
        assertFalse(log.raw().contains(number));
        assertFalse(log.raw().contains("合成日志"));
        assertFalse(log.raw().contains("passwordHash"));
        a.call("DELETE","/api/admin/logs/1",null).expect(404);
    }

    @Test
    void registerTransactionRollsBackAfterPartialWork() {
        Browser b = new Browser();
        String name = user("rollback");
        db.update("UPDATE sys_role SET status=0 WHERE role_code='DONOR'");
        try {
            b.call("POST","/api/auth/register",registration(name)).expect(409);
            assertEquals(0L,db.queryForObject("SELECT COUNT(*) FROM sys_user WHERE username=?",Long.class,name));
        } finally {
            db.update("UPDATE sys_role SET status=1 WHERE role_code='DONOR'");
        }
        register(b,name);
    }

    @Test
    void firstAdministratorCannotBeBootstrappedAgain() {
        var accounts = app.getBean(com.rescue.service.Accounts.class);
        assertThrows(com.rescue.common.Problem.class,() -> accounts.firstAdministrator(
                new com.rescue.dto.Requests.Register(user("extraadmin"),"合成管理员",PASSWORD)));
    }

    @Test
    void adminCreatesAccountWithBaseRolesAndCanSearch() {
        Browser a = admin();
        String username = user("created");
        var created = a.call("POST","/api/admin/users",registration(username)).expect(201);
        long id = created.get("id").asLong();
        assertEquals(username,a.get("/api/admin/users/"+id).expect(200).get("username").asText());
        assertEquals(1,a.get("/api/admin/users?q="+username+"&status=1").expect(200).get("total").asInt());
        var b = new Browser();
        login(b,username,PASSWORD);
        assertEquals(Set.of("ADOPTER","DONOR"),set(b.get("/api/auth/session").expect(200).get("roles")));
    }

    @Test
    void lastActiveAdministratorCannotBeDisabledOrRevoked() {
        var activeOthers = db.queryForList("""
                SELECT u.id FROM sys_user u JOIN sys_user_role ur ON ur.user_id=u.id
                JOIN sys_role r ON r.id=ur.role_id
                WHERE u.id<>? AND u.status=1 AND r.role_code='ADMIN'
                """,Long.class,adminId);
        try {
            activeOthers.forEach(id -> db.update("UPDATE sys_user SET status=0 WHERE id=?",id));
            Browser a = admin();
            a.call("PATCH","/api/admin/users/"+adminId+"/status",Map.of("status",0)).expect(409);
            a.call("DELETE","/api/admin/users/"+adminId+"/roles/ADMIN",null).expect(409);
            a.get("/api/admin/users").expect(200);
        } finally {
            activeOthers.forEach(id -> db.update("UPDATE sys_user SET status=1 WHERE id=?",id));
        }
    }

    @Test
    void roleConfigurationRollsBackWhenAnyRequestedPermissionIsUnavailable() {
        Browser a = admin();
        String path = "/api/admin/roles/ADOPTER/permissions";
        Set<String> before = set(a.get(path).expect(200).get("permissions"));
        db.update("UPDATE sys_permission SET status=0 WHERE permission_code='adoption:own:read'");
        try {
            a.call("PUT",path,Map.of("permissions",Set.of("account:self","adoption:own:read"))).expect(409);
            assertEquals(before,set(a.get(path).expect(200).get("permissions")));
        } finally {
            db.update("UPDATE sys_permission SET status=1 WHERE permission_code='adoption:own:read'");
        }
    }

    private static String syntheticId(int n) {
        String middle = RUN.replaceAll("[a-f]","6");
        int month = 1 + Integer.parseInt(middle.substring(0,2)) % 12;
        int day = 1 + Integer.parseInt(middle.substring(2,4)) % 28;
        int year = 1880 + Integer.parseInt(middle.substring(4,7)) % 123;
        int serial = 1 + (Integer.parseInt(middle.substring(7,12)) + n) % 999;
        String prefix = "990000" + "%04d%02d%02d%03d".formatted(year,month,day,serial);
        int[] weights = {7,9,10,5,8,4,2,1,6,3,7,9,10,5,8,4,2};
        int check = 0;
        for (int i=0;i<weights.length;i++) check += (prefix.charAt(i)-'0')*weights[i];
        return prefix + "10X98765432".charAt(check%11);
    }

    private static String user(String caseName) { return "d2_" + RUN + "_" + caseName; }
    private static Map<String,String> registration(String username) {
        return Map.of("username",username,"nickname","D2 合成测试账号","password",PASSWORD);
    }
    private static long register(Browser browser,String username) {
        return browser.call("POST","/api/auth/register",registration(username)).expect(201).get("id").asLong();
    }
    private static void login(Browser browser,String username,String password) {
        browser.call("POST","/api/auth/login",Map.of("username",username,"password",password)).expect(200);
    }
    private static Browser member(String label) {
        Browser b = new Browser(); String name = user(label);
        register(b,name); login(b,name,PASSWORD); return b;
    }
    private static Browser admin() { Browser a = new Browser(); login(a,adminUser,PASSWORD); return a; }
    private static void rawGrant(long id,String roleCode) {
        db.update("INSERT INTO sys_user_role(user_id,role_id) SELECT ?,id FROM sys_role WHERE role_code=?",id,roleCode);
    }
    private static Set<String> set(JsonNode field) {
        Set<String> values = new HashSet<>();
        field.forEach(node -> values.add(node.asText()));
        return values;
    }

    record Result(int status,String raw,HttpResponse<String> response) {
        JsonNode expect(int expected) {
            assertEquals(expected,status,() -> "Unexpected response at " + response.uri().getPath());
            return JSON.readTree(raw).get("data");
        }
        String header(String name) { return response.headers().firstValue(name).orElse(""); }
    }
    static final class Browser {
        private final String base;
        private final CookieManager cookies = new CookieManager(null,CookiePolicy.ACCEPT_ALL);
        private final HttpClient client = HttpClient.newBuilder().cookieHandler(cookies)
                .connectTimeout(Duration.ofSeconds(5)).build();

        Browser() { this(origin); }
        Browser(String base) { this.base = base; }

        Result get(String path) { return raw("GET",path,null,null,null); }
        String cookie() { return cookies.getCookieStore().getCookies().get(0).getValue(); }
        Result call(String method,String path,Object data) {
            JsonNode csrf = get("/api/auth/csrf").expect(200);
            return raw(method,path,data,csrf.get("header").asText(),csrf.get("token").asText());
        }
        Result multipart(String path,Object data,Upload... uploads) {
            JsonNode csrf = get("/api/auth/csrf").expect(200);
            String key = "test-" + UUID.randomUUID();
            try {
                var bytes = new java.io.ByteArrayOutputStream();
                if (data != null) {
                    bytes.write(("--"+key+"\r\nContent-Disposition: form-data; name=\"data\"\r\n"
                            +"Content-Type: application/json\r\n\r\n"+JSON.writeValueAsString(data)+"\r\n")
                            .getBytes(java.nio.charset.StandardCharsets.UTF_8));
                }
                for (Upload upload : uploads) {
                    bytes.write(("--"+key+"\r\nContent-Disposition: form-data; name=\"files\"; filename=\""
                            +upload.name()+"\"\r\nContent-Type: image/png\r\n\r\n").getBytes(java.nio.charset.StandardCharsets.UTF_8));
                    bytes.write(upload.bytes());
                    bytes.write("\r\n".getBytes(java.nio.charset.StandardCharsets.UTF_8));
                }
                bytes.write(("--"+key+"--\r\n").getBytes(java.nio.charset.StandardCharsets.UTF_8));
                var request = HttpRequest.newBuilder(URI.create(base+path)).timeout(Duration.ofSeconds(18))
                        .header("Accept","application/json").header(csrf.get("header").asText(),csrf.get("token").asText())
                        .header("Content-Type","multipart/form-data; boundary="+key)
                        .POST(HttpRequest.BodyPublishers.ofByteArray(bytes.toByteArray())).build();
                var response = client.send(request,HttpResponse.BodyHandlers.ofString());
                return new Result(response.statusCode(),response.body(),response);
            } catch (Exception e) {
                throw new AssertionError("Multipart request failed at "+path,e);
            }
        }
        Result raw(String method,String path,Object data,String header,String token) {
            try {
                var request = HttpRequest.newBuilder(URI.create(base + path)).timeout(Duration.ofSeconds(15))
                        .header("Accept",path.startsWith("/api/") ? "application/json" : "text/html");
                if (header != null) request.header(header,token);
                if (data != null) request.header("Content-Type","application/json");
                var response = client.send(request.method(method,data == null ? HttpRequest.BodyPublishers.noBody()
                        : HttpRequest.BodyPublishers.ofString(JSON.writeValueAsString(data))).build(),HttpResponse.BodyHandlers.ofString());
                return new Result(response.statusCode(),response.body(),response);
            } catch (Exception e) {
                throw new AssertionError("Local API unavailable at " + path,e);
            }
        }
    }
    record Upload(String name,byte[] bytes) {}
}

