package com.oneplus.countdownwidget;

import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import javax.crypto.Cipher;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.PBEKeySpec;
import javax.crypto.spec.SecretKeySpec;

/**
 * 纯 Java 端到端加密工具（PBKDF2WithHmacSHA256 + AES-256-GCM，零 Android/org.json 依赖）。
 * 密文信封格式：{"v":1,"alg":"AES-256-GCM-PBKDF2","iter":100000,"salt":"...","iv":"...","ct":"..."}
 */
public final class BackupCrypto {

    private static final String ALG_NAME = "AES-256-GCM-PBKDF2";
    private static final int DEFAULT_ITERATIONS = 100_000;
    private static final int SALT_BYTES = 16;
    private static final int IV_BYTES = 12;
    private static final int KEY_BITS = 256;
    private static final int GCM_TAG_BITS = 128;
    private static final SecureRandom RANDOM = new SecureRandom();

    private BackupCrypto() {
    }

    /**
     * 使用用户口令加密明文字符串，返回可安全存储于云端的 JSON 密文信封。
     */
    public static String encrypt(String plaintext, String passphrase) {
        if (passphrase == null || passphrase.isEmpty()) {
            throw new IllegalArgumentException("加密口令不能为空");
        }
        String safePlain = plaintext == null ? "" : plaintext;
        try {
            byte[] salt = new byte[SALT_BYTES];
            RANDOM.nextBytes(salt);
            byte[] iv = new byte[IV_BYTES];
            RANDOM.nextBytes(iv);

            SecretKeySpec key = deriveKey(passphrase, salt, DEFAULT_ITERATIONS);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, key, new GCMParameterSpec(GCM_TAG_BITS, iv));
            byte[] cipherBytes = cipher.doFinal(safePlain.getBytes(StandardCharsets.UTF_8));

            Base64.Encoder encoder = Base64.getEncoder();
            return "{\"v\":1,\"alg\":\"" + ALG_NAME + "\","
                    + "\"iter\":" + DEFAULT_ITERATIONS + ","
                    + "\"salt\":\"" + encoder.encodeToString(salt) + "\","
                    + "\"iv\":\"" + encoder.encodeToString(iv) + "\","
                    + "\"ct\":\"" + encoder.encodeToString(cipherBytes) + "\"}";
        } catch (Exception e) {
            throw new IllegalStateException("加密备份失败：" + safeMsg(e), e);
        }
    }

    /**
     * 使用用户口令解密 JSON 密文信封，口令错误或密文损坏时抛出明确中文异常。
     */
    public static String decrypt(String envelopeText, String passphrase) {
        if (passphrase == null || passphrase.isEmpty()) {
            throw new IllegalArgumentException("加密口令不能为空");
        }
        if (envelopeText == null || envelopeText.trim().isEmpty()) {
            throw new IllegalArgumentException("备份文件内容为空");
        }
        String alg = extractJsonString(envelopeText, "alg");
        String saltB64 = extractJsonString(envelopeText, "salt");
        String ivB64 = extractJsonString(envelopeText, "iv");
        String ctB64 = extractJsonString(envelopeText, "ct");
        int iter = extractJsonInt(envelopeText, "iter", DEFAULT_ITERATIONS);
        if (!ALG_NAME.equals(alg) || saltB64.isEmpty() || ivB64.isEmpty() || ctB64.isEmpty() || iter < 10_000) {
            throw new IllegalArgumentException("备份文件格式不正确或已损坏");
        }
        try {
            Base64.Decoder decoder = Base64.getDecoder();
            byte[] salt = decoder.decode(saltB64);
            byte[] iv = decoder.decode(ivB64);
            byte[] ct = decoder.decode(ctB64);

            SecretKeySpec key = deriveKey(passphrase, salt, iter);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, key, new GCMParameterSpec(GCM_TAG_BITS, iv));
            byte[] plainBytes = cipher.doFinal(ct);
            return new String(plainBytes, StandardCharsets.UTF_8);
        } catch (Exception e) {
            throw new IllegalArgumentException("解密失败：加密口令错误或备份文件已损坏", e);
        }
    }

    private static SecretKeySpec deriveKey(String passphrase, byte[] salt, int iterations) throws Exception {
        PBEKeySpec spec = new PBEKeySpec(passphrase.toCharArray(), salt, iterations, KEY_BITS);
        try {
            SecretKeyFactory skf = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256");
            byte[] raw = skf.generateSecret(spec).getEncoded();
            return new SecretKeySpec(raw, "AES");
        } finally {
            spec.clearPassword();
        }
    }

    private static String extractJsonString(String json, String key) {
        Pattern p = Pattern.compile("\"" + Pattern.quote(key) + "\"\\s*:\\s*\"([^\"]*)\"");
        Matcher m = p.matcher(json);
        return m.find() ? m.group(1) : "";
    }

    private static int extractJsonInt(String json, String key, int fallback) {
        Pattern p = Pattern.compile("\"" + Pattern.quote(key) + "\"\\s*:\\s*(\\d+)");
        Matcher m = p.matcher(json);
        if (!m.find()) {
            return fallback;
        }
        try {
            return Integer.parseInt(m.group(1));
        } catch (Exception e) {
            return fallback;
        }
    }

    private static String safeMsg(Exception e) {
        String msg = e.getMessage();
        return (msg == null || msg.trim().isEmpty()) ? e.getClass().getSimpleName() : msg.trim();
    }
}
