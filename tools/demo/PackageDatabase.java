import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Properties;
import tools.jackson.databind.json.JsonMapper;

/** Provisions only a new randomly named demonstration database on a local MySQL server. */
public final class PackageDatabase {
    private static final JsonMapper JSON=JsonMapper.builder().build();
    private static final String PREFIX="animal_rescue_demo_";
    private static final String MARKER="D8-A 演示环境校验";
    private static final String LOOPBACK="@'127.0.0.1'";

    public static void main(String[] args) {
        try {
            String mode=args[0];
            int port=Integer.parseInt(args[1]);
            if (port<1 || port>65535) throw new IllegalArgumentException("MySQL 端口无效");
            if (mode.equals("probe")) {
                try (var connection=connect(port,"",secret("D8_DB_ADMIN"),secret("D8_DB_ADMIN_SECRET"))) {
                    server(connection);
                }
                return;
            }
            String schema=args[2], account=args[3], marker=args[4];
            if (!schema.matches(PREFIX+"[0-9a-f]{12}") || !account.equals("ar_demo_"+schema.substring(PREFIX.length()))
                    || !marker.matches("[0-9a-f]{32}")) throw new IllegalArgumentException("演示库环境标识不匹配");
            String runtimeSecret=secret("D8_RUNTIME_SECRET");
            if (mode.equals("provision")) {
                if (!runtimeSecret.matches("[A-Za-z0-9_+/-]{20,64}")) throw new IllegalArgumentException("运行凭据格式无效");
                provision(port,schema,account,marker,runtimeSecret,Path.of(args[5]));
            } else if (!mode.equals("verify")) {
                throw new IllegalArgumentException("配置工具动作无效");
            }
            try (var db=connect(port,schema,account,runtimeSecret)) {
                verify(db,schema,account,mode.equals("verify") ? marker : null);
            }
        } catch (SQLException failure) {
            System.err.printf("MySQL 操作失败（错误码 %d，SQLState %s）。请核对端口、管理员授权或版本。%n",
                failure.getErrorCode(),failure.getSQLState());
            System.exit(1);
        } catch (Exception failure) {
            System.err.println(failure instanceof IllegalArgumentException ? failure.getMessage() : "数据库准备失败，请检查演示配置和安装文件。");
            System.exit(2);
        }
    }

    private static void provision(int port,String schema,String account,String marker,String password,Path plan)
            throws Exception {
        var commands=JSON.readTree(Files.readAllBytes(plan));
        try (var db=connect(port,"",secret("D8_DB_ADMIN"),secret("D8_DB_ADMIN_SECRET"))) {
            server(db);
            if (!"0".equals(count(db,"SELECT COUNT(*) FROM INFORMATION_SCHEMA.SCHEMATA WHERE SCHEMA_NAME='"+schema+"'"))) {
                throw new IllegalArgumentException("同名数据库已存在，当前初始化停止");
            }
            String database="`"+schema+"`";
            String principal="'"+account+"'"+LOOPBACK;
            execute(db,"CREATE DATABASE "+database+" CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci");
            execute(db,"USE "+database);
            for (var entry:commands) {
                execute(db,entry.get("sql").asText().replace("`animal_rescue_system`",database));
            }
            schema(db);
            execute(db,"CREATE USER "+principal+" IDENTIFIED BY '"+password+"'");
            try (var statement=db.createStatement();
                 var rows=statement.executeQuery("SELECT TABLE_NAME FROM INFORMATION_SCHEMA.TABLES WHERE TABLE_SCHEMA=DATABASE() AND TABLE_TYPE='BASE TABLE'")) {
                while (rows.next()) {
                    String table=rows.getString(1);
                    boolean append=java.util.Set.of("sys_operation_log","inv_stock_log","ani_status_log","adp_review","adp_task_history",
                        "vol_qualification_revocation","don_history","don_attachment","vol_service_correction","vol_service_certificate").contains(table);
                    String privileges=append ? "SELECT,INSERT" : "SELECT,INSERT,UPDATE";
                    if (table.equals("sys_user_role") || table.equals("sys_role_permission")) privileges+=",DELETE";
                    execute(db,"GRANT "+privileges+" ON "+database+".`"+table+"` TO "+principal);
                }
            }
            System.out.println("已应用基础表和 V002–V012，创建项目演示账号。");
        }
    }

    private static Connection connect(int port,String schema,String username,String password) throws SQLException {
        var properties=new Properties();
        properties.setProperty("user",username);
        properties.setProperty("password",password);
        return DriverManager.getConnection("jdbc:mysql://127.0.0.1:"+port+"/"+schema+
            "?sslMode=PREFERRED&allowPublicKeyRetrieval=true&connectionTimeZone=%2B08:00&connectTimeout=4000&socketTimeout=20000",
            properties);
    }

    private static void server(Connection db) throws SQLException {
        String version=count(db,"SELECT VERSION()");
        if (!version.matches("(8\\.[4-9]\\.[0-9]+|9\\.[0-9]+\\.[0-9]+)([-+].*)?") || version.contains("MariaDB")) {
            throw new IllegalArgumentException("需要兼容的 MySQL 8.4 LTS 或 MySQL 9.x。实测版本为 9.7.4。");
        }
        if (!"1".equals(count(db,"SELECT @@foreign_key_checks")) ||
                !"1".equals(count(db,"SELECT COUNT(*) FROM INFORMATION_SCHEMA.ENGINES WHERE ENGINE='InnoDB' AND SUPPORT IN ('YES','DEFAULT')"))) {
            throw new IllegalArgumentException("实例需启用 InnoDB 和外键检查");
        }
        System.out.println("MySQL "+version+"，InnoDB 和外键检查可用。");
    }

    private static void verify(Connection db,String expected,String user,String marker) throws SQLException {
        if (!expected.equals(count(db,"SELECT DATABASE()")) || !(user+"@127.0.0.1").equals(count(db,"SELECT CURRENT_USER()"))) {
            throw new IllegalArgumentException("数据库与专用演示账号不匹配");
        }
        schema(db);
        if (marker!=null && !"1".equals(count(db,"SELECT COUNT(*) FROM sys_notice WHERE status=0 AND title='"+MARKER+
                "' AND content='"+marker+"'"))) {
            throw new IllegalArgumentException("演示环境标识未验证，当前库保持原状");
        }
    }

    private static void schema(Connection db) throws SQLException {
        if (!"44".equals(count(db,"SELECT COUNT(*) FROM INFORMATION_SCHEMA.TABLES WHERE TABLE_SCHEMA=DATABASE() AND ENGINE='InnoDB'")) ||
            !"119".equals(count(db,"SELECT COUNT(*) FROM INFORMATION_SCHEMA.REFERENTIAL_CONSTRAINTS WHERE CONSTRAINT_SCHEMA=DATABASE()")) ||
            !"111".equals(count(db,"SELECT COUNT(*) FROM INFORMATION_SCHEMA.TABLE_CONSTRAINTS WHERE TABLE_SCHEMA=DATABASE() AND CONSTRAINT_TYPE='CHECK' AND ENFORCED='YES'"))) {
            throw new IllegalArgumentException("演示库实际结构与 V012 不一致");
        }
    }

    private static String secret(String key) {
        String value=System.getenv(key);
        if (value==null || value.isBlank()) throw new IllegalArgumentException("未提供当前运行所需的本地凭据");
        return value;
    }

    private static String count(Connection db,String sql) throws SQLException {
        try (var statement=db.createStatement();var result=statement.executeQuery(sql)) {
            if (!result.next()) throw new IllegalArgumentException("缺少数据库验证结果");
            return result.getString(1);
        }
    }

    private static void execute(Connection db,String sql) throws SQLException {
        try (Statement statement=db.createStatement()) { statement.execute(sql); }
    }
}
