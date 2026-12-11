package com.rescue.service;

import com.rescue.common.Problem;
import jakarta.annotation.PostConstruct;
import java.io.IOException;
import java.io.OutputStream;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.DigestInputStream;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.UUID;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import javax.sql.DataSource;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

@Service
public class SystemBackup {
    private static final Logger LOG=LoggerFactory.getLogger(SystemBackup.class);
    private static final String MODULE="SYSTEM";
    private final JdbcClient db;
    private final TransactionTemplate transactions;
    private final AuditService audit;
    private final Clock clock;
    private final String url;
    private final String username;
    private final String password;
    private final String dumpExecutable;
    private final String recoveryKey;
    private final String encryptionKey;
    private final String hmacKey;
    private final Path root;
    private final Path uploads;
    private final Semaphore job=new Semaphore(1);

    public SystemBackup(DataSource source,TransactionTemplate transactions,AuditService audit,Clock inventoryClock,
                        @Value("${spring.datasource.url}") String url,@Value("${spring.datasource.username}") String username,
                        @Value("${spring.datasource.password}") String password,
                        @Value("${rescue.backup.dump-executable:}") String dumpExecutable,
                        @Value("${rescue.backup.recovery-key:}") String recoveryKey,
                        @Value("${rescue.backup.root:backups}") String root,@Value("${rescue.upload-root}") String uploads,
                        @Value("${rescue.identity.encryption-key}") String encryptionKey,
                        @Value("${rescue.identity.hmac-key}") String hmacKey) {
        db=JdbcClient.create(source);
        this.transactions=transactions;
        this.audit=audit;
        clock=inventoryClock;
        this.url=url;
        this.username=username;
        this.password=password;
        this.dumpExecutable=dumpExecutable;
        this.recoveryKey=recoveryKey;
        this.encryptionKey=encryptionKey;
        this.hmacKey=hmacKey;
        this.root=Path.of(root).toAbsolutePath().normalize();
        this.uploads=Path.of(uploads).toAbsolutePath().normalize();
    }

    @PostConstruct
    void recoverInterrupted() {
        db.sql("UPDATE sys_backup SET status='FAILED',finished_at=? WHERE status='RUNNING'").param(now()).update();
    }

    public record Result(String id,long bytes,String sha256) {}

    public List<Map<String,Object>> list(int page) {
        if (page<1 || page>10000) throw Problem.invalid("页码无效");
        return db.sql("""
            SELECT b.id,b.started_at,b.finished_at,b.status,b.file_size,b.sha256,u.nickname AS operator
            FROM sys_backup b JOIN sys_user u ON u.id=b.operator_id ORDER BY b.started_at DESC,b.id DESC LIMIT 51 OFFSET ?
            """).param((page-1)*50).query(V2Rows.MAP).list();
    }

    public boolean configured() { return !dumpExecutable.isBlank() && !recoveryKey.isBlank(); }

    public Result create(long actor) {
        if (!configured()) throw Problem.conflict("尚未配置备份工具和独立恢复密钥");
        if (!job.tryAcquire()) throw Problem.conflict("备份正在执行，请稍候");
        var id=UUID.randomUUID();
        Path archive=root.resolve(id+".zip");
        Path temporary=null;
        try {
            db.sql("INSERT INTO sys_backup(id,operator_id,started_at,status) VALUES (?,?,?,'RUNNING')")
                .params(id.toString(),actor,now()).update();
            if (root.startsWith(uploads) || uploads.startsWith(root)) throw new IOException("Backup and upload directories overlap");
            Files.createDirectories(root);
            if (Files.exists(uploads) && (root.toRealPath().startsWith(uploads.toRealPath())
                    || uploads.toRealPath().startsWith(root.toRealPath()))) throw new IOException("Backup and upload locations overlap");
            temporary=Files.createTempDirectory(root,"work-");
            Path sql=temporary.resolve("database.sql");
            runDump(sql,temporary.resolve("mysqldump.err"));
            Path files=temporary.resolve("attachments.zip");
            archiveUploads(files);
            Path staged=temporary.resolve("archive.zip");
            try (var zip=new ZipOutputStream(Files.newOutputStream(staged))) {
                add(zip,"database.sql",sql);
                add(zip,"attachments.zip",files);
                zip.putNextEntry(new ZipEntry("protected-config.bin"));
                writeConfig(zip);
                zip.closeEntry();
            }
            long size=Files.size(staged);
            var digest=MessageDigest.getInstance("SHA-256");
            try (var file=new DigestInputStream(Files.newInputStream(staged),digest)) { file.transferTo(OutputStream.nullOutputStream()); }
            String sha=HexFormat.of().formatHex(digest.digest());
            Files.move(staged,archive,StandardCopyOption.ATOMIC_MOVE);
            transactions.executeWithoutResult(tx -> {
                db.sql("UPDATE sys_backup SET status='SUCCESS',finished_at=?,file_size=?,sha256=? WHERE id=?")
                    .params(now(),size,sha,id.toString()).update();
                long object=db.sql("SELECT audit_id FROM sys_backup WHERE id=?").param(id.toString()).query(Long.class).single();
                audit.success(actor,MODULE,"CREATE_BACKUP","SYS_BACKUP",object);
            });
            return new Result(id.toString(),size,sha);
        } catch (IOException | GeneralSecurityException | InterruptedException | RuntimeException failure) {
            if (failure instanceof InterruptedException) Thread.currentThread().interrupt();
            LOG.warn("Backup {} failed ({})",id,failure.getClass().getSimpleName());
            remove(archive);
            db.sql("UPDATE sys_backup SET status='FAILED',finished_at=? WHERE id=?")
                .params(now(),id.toString()).update();
            throw Problem.conflict("备份执行失败，请核对本机备份配置、连接及磁盘空间");
        } finally {
            if (temporary!=null) {
                remove(temporary.resolve("mysqldump.err"));
                remove(temporary.resolve("database.sql"));
                remove(temporary.resolve("attachments.zip"));
                remove(temporary.resolve("archive.zip"));
                remove(temporary);
            }
            job.release();
        }
    }

    public record FileRecord(long auditId,long fileSize) {}

    public Path download(UUID id,long actor) {
        var stored=db.sql("SELECT audit_id,file_size FROM sys_backup WHERE id=? AND status='SUCCESS'")
            .param(id.toString()).query(FileRecord.class).optional().orElseThrow(() -> Problem.missing("备份文件不存在"));
        Path file=root.resolve(id+".zip");
        try {
            if (!Files.isRegularFile(file,LinkOption.NOFOLLOW_LINKS) || Files.size(file)!=stored.fileSize())
                throw Problem.missing("备份文件不可用");
        } catch (IOException e) { throw Problem.missing("备份文件不可用"); }
        audit.success(actor,MODULE,"DOWNLOAD_BACKUP","SYS_BACKUP",stored.auditId());
        return file;
    }

    private void runDump(Path sql,Path errors) throws IOException,InterruptedException {
        Path executable=Path.of(dumpExecutable);
        String file=executable.getFileName().toString().toLowerCase(java.util.Locale.ROOT);
        if (!executable.isAbsolute() || !(file.equals("mysqldump") || file.equals("mysqldump.exe"))
                || !Files.isRegularFile(executable)) throw new IOException("Invalid executable");
        URI connection=URI.create(url.substring("jdbc:".length()));
        String schema=connection.getPath().substring(1);
        if (!"mysql".equals(connection.getScheme()) || connection.getHost()==null || !schema.matches("[A-Za-z0-9_]{1,64}"))
            throw new IOException("Unsupported database URL");
        var command=new ProcessBuilder(executable.toString(),"--no-defaults","--no-login-paths","--protocol=TCP",
            "--host="+connection.getHost(),"--port="+(connection.getPort()==-1 ? 3306 : connection.getPort()),
            "--user="+username,"--single-transaction","--quick","--skip-lock-tables","--skip-triggers","--no-tablespaces",
            "--set-gtid-purged=OFF","--column-statistics=0","--hex-blob","--default-character-set=utf8mb4","--",schema);
        command.environment().put("MYSQL_PWD",password);
        Process process=command.redirectOutput(sql.toFile()).redirectError(errors.toFile()).start();
        try {
            if (!process.waitFor(120,TimeUnit.SECONDS) || process.exitValue()!=0 || Files.size(sql)==0)
                throw new IOException("Database dump failed");
        } finally {
            if (process.isAlive()) process.destroyForcibly();
        }
    }

    private void archiveUploads(Path out) throws IOException {
        try (var zip=new ZipOutputStream(Files.newOutputStream(out))) {
            if (!Files.isDirectory(uploads)) return;
            try (var stream=Files.walk(uploads)) {
                var files=stream.iterator();
                while (files.hasNext()) {
                    Path file=files.next();
                    if (Files.isRegularFile(file,LinkOption.NOFOLLOW_LINKS))
                        add(zip,uploads.relativize(file).toString().replace('\\','/'),file);
                }
            }
        }
    }

    private void writeConfig(OutputStream stream) throws IOException,GeneralSecurityException {
        byte[] key=Base64.getDecoder().decode(recoveryKey);
        if (key.length!=32) throw new GeneralSecurityException("Invalid recovery key");
        byte[] nonce=new byte[12];
        new SecureRandom().nextBytes(nonce);
        var configuration=new Properties();
        configuration.setProperty("AR_ENCRYPTION_KEY",encryptionKey);
        configuration.setProperty("AR_HMAC_KEY",hmacKey);
        var plain=new java.io.ByteArrayOutputStream();
        configuration.store(plain,"V2.0 protected recovery configuration");
        var cipher=Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.ENCRYPT_MODE,new SecretKeySpec(key,"AES"),new GCMParameterSpec(128,nonce));
        stream.write("ARV2".getBytes(StandardCharsets.US_ASCII));
        stream.write(nonce);
        stream.write(cipher.doFinal(plain.toByteArray()));
    }

    private static void add(ZipOutputStream zip,String name,Path source) throws IOException {
        zip.putNextEntry(new ZipEntry(name));
        Files.copy(source,zip);
        zip.closeEntry();
    }

    private static void remove(Path file) {
        try { Files.deleteIfExists(file); }
        catch (IOException failure) { LOG.warn("Cannot remove a temporary backup file"); }
    }

    private LocalDateTime now() { return LocalDateTime.now(clock); }
}
