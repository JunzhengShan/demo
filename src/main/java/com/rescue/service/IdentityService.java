package com.rescue.service;

import com.rescue.common.Input;
import com.rescue.common.Problem;
import com.rescue.entity.Rows;
import com.rescue.mapper.SystemMapper;
import com.rescue.vo.Views;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.Arrays;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Locale;
import javax.crypto.Cipher;
import javax.crypto.Mac;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class IdentityService {
    public static final String NOTICE = "本系统仅完成本地身份信息登记及唯一性校验，不代表身份真实性已经获得官方认证。";
    private static final int[] WEIGHTS = {7,9,10,5,8,4,2,1,6,3,7,9,10,5,8,4,2};
    private static final String CHECKS = "10X98765432";
    private final SystemMapper mapper;
    private final AuditService audit;
    private final SecureRandom random = new SecureRandom();
    private final SecretKeySpec encryption;
    private final SecretKeySpec hmac;

    public IdentityService(SystemMapper mapper, AuditService audit,
                           @Value("${rescue.identity.encryption-key}") String encryptionKey,
                           @Value("${rescue.identity.hmac-key}") String hmacKey) {
        this.mapper = mapper;
        this.audit = audit;
        byte[] enc = decodeKey(encryptionKey);
        byte[] mac = decodeKey(hmacKey);
        if (Arrays.equals(enc, mac)) throw new IllegalStateException("实名两项密钥必须独立");
        this.encryption = new SecretKeySpec(enc, "AES");
        this.hmac = new SecretKeySpec(mac, "HmacSHA256");
    }

    private static byte[] decodeKey(String encoded) {
        try {
            byte[] key = Base64.getDecoder().decode(encoded);
            if (key.length == 32) return key;
        } catch (IllegalArgumentException ignored) {
            // The secret value is never part of the exception message.
        }
        throw new IllegalStateException("实名密钥须为 Base64 编码的 32 字节随机值");
    }

    @Transactional
    public Views.Identity bind(long id, String name, String rawNumber) {
        name = Input.text(name, 50, "姓名");
        String number = normalize(rawNumber);
        Rows.User user = Accounts.requireUser(mapper.lockUser(id));
        if (user.status() != 1) throw Problem.forbidden("账号已禁用");
        if (mapper.hasIdentity(id)) throw Problem.conflict("当前账号已登记实名信息");
        byte[] clear = number.getBytes(StandardCharsets.US_ASCII);
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(hmac);
            byte[] nonce = new byte[12];
            random.nextBytes(nonce);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, encryption, new GCMParameterSpec(128, nonce));
            cipher.updateAAD(aad(id));
            byte[] cipherText = cipher.doFinal(clear);
            byte[] envelope = ByteBuffer.allocate(1+nonce.length+cipherText.length)
                    .put((byte)1).put(nonce).put(cipherText).array();
            mapper.bindIdentity(id,name,envelope,HexFormat.of().formatHex(mac.doFinal(clear)));
        } catch (DuplicateKeyException duplicate) {
            throw Problem.conflict("该身份登记信息已绑定账号");
        } catch (GeneralSecurityException failure) {
            throw new IllegalStateException("实名登记加密失败");
        } finally {
            Arrays.fill(clear,(byte)0);
        }
        audit.success(id,"SYSTEM","BIND_IDENTITY","USER",id);
        return identity(id);
    }

    @Transactional(readOnly = true)
    public Views.Identity identity(long id) {
        Rows.Identity row = mapper.getIdentity(id);
        if (row == null) return new Views.Identity(false,null,null,null,NOTICE);
        byte[] envelope = row.idCardEncrypted();
        if (row.cipherKeyVersion() != 1 || envelope.length != 47 || envelope[0] != 1) {
            throw new IllegalStateException("当前密钥版本无法读取实名登记");
        }
        try {
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE,encryption,new GCMParameterSpec(128,Arrays.copyOfRange(envelope,1,13)));
            cipher.updateAAD(aad(id));
            byte[] clear = cipher.doFinal(Arrays.copyOfRange(envelope,13,envelope.length));
            try {
                String maskedNumber = "**************" + new String(clear,14,4,StandardCharsets.US_ASCII);
                int first = row.realName().offsetByCodePoints(0,1);
                return new Views.Identity(true,row.realName().substring(0,first)+"**",maskedNumber,row.boundAt(),NOTICE);
            } finally {
                Arrays.fill(clear,(byte)0);
            }
        } catch (GeneralSecurityException failure) {
            throw new IllegalStateException("无法读取实名登记");
        }
    }

    private static byte[] aad(long id) { return ByteBuffer.allocate(Long.BYTES).putLong(id).array(); }

    static String normalize(String raw) {
        String digits = raw == null ? "" : raw.strip().toUpperCase(Locale.ROOT);
        if (!digits.matches("[1-9][0-9]{16}[0-9X]")) throw Problem.invalid("身份证号码格式不正确");
        try {
            LocalDate birthDate = LocalDate.parse(digits.substring(6,14),DateTimeFormatter.BASIC_ISO_DATE);
            if (birthDate.getYear() < 1800 || birthDate.isAfter(LocalDate.now(java.time.ZoneId.of("Asia/Shanghai")))) {
                throw Problem.invalid("身份证号码中的日期不正确");
            }
        } catch (DateTimeParseException ignored) {
            throw Problem.invalid("身份证号码中的日期不正确");
        }
        int sum = 0;
        for (int i=0; i<WEIGHTS.length; i++) sum += (digits.charAt(i)-'0')*WEIGHTS[i];
        if (digits.charAt(17) != CHECKS.charAt(sum%11)) throw Problem.invalid("身份证号码校验位不正确");
        return digits;
    }
}

