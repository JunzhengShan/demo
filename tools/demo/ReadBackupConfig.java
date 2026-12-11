import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.Arrays;
import java.util.Base64;
import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

/** Run on the operator's local machine against the authenticated recovery envelope. */
public class ReadBackupConfig {
    public static void main(String[] args) throws Exception {
        byte[] envelope=Files.readAllBytes(Path.of(args[0]));
        if (envelope.length<32 || !new String(envelope,0,4,StandardCharsets.US_ASCII).equals("ARV2"))
            throw new IllegalArgumentException("无效的 V2.0 备份配置");
        String secret=System.getenv("AR_BACKUP_RECOVERY_KEY");
        if (secret==null) throw new IllegalArgumentException("请在本机进程中提供 AR_BACKUP_RECOVERY_KEY");
        byte[] key=Base64.getDecoder().decode(secret);
        var cipher=Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.DECRYPT_MODE,new SecretKeySpec(key,"AES"),new GCMParameterSpec(128,envelope,4,12));
        byte[] properties=cipher.doFinal(envelope,16,envelope.length-16);
        try { Files.write(Path.of(args[1]),properties,StandardOpenOption.CREATE_NEW); }
        finally { Arrays.fill(properties,(byte)0); Arrays.fill(key,(byte)0); }
    }
}
