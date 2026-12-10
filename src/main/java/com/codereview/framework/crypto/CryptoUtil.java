package com.codereview.framework.crypto;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;

/**
 * Git 凭证加解密工具。用 AES-GCM 加密，密钥由配置的 secret 经过 SHA-256 派生。
 * 密文格式为 Base64(IV(12 字节) + 密文)，每次加密使用随机 IV。
 */
public final class CryptoUtil {

    /** GCM IV 长度（字节） */
    private static final int IV_LENGTH = 12;

    /** GCM 认证标签长度（比特） */
    private static final int TAG_LENGTH_BITS = 128;

    /**
     * 私有构造，禁止实例化。
     */
    private CryptoUtil() {
    }

    /**
     * 加密明文。
     *
     * @param plain  明文
     * @param secret 加密密钥原文
     * @return Base64 编码的密文
     */
    public static String encrypt(String plain, String secret) {
        if (plain == null || plain.isEmpty()) {
            return plain;
        }
        try {
            byte[] iv = new byte[IV_LENGTH];
            new SecureRandom().nextBytes(iv);

            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(deriveKey(secret), "AES"),
                    new GCMParameterSpec(TAG_LENGTH_BITS, iv));

            byte[] cipherText = cipher.doFinal(plain.getBytes(StandardCharsets.UTF_8));
            byte[] result = new byte[IV_LENGTH + cipherText.length];
            System.arraycopy(iv, 0, result, 0, IV_LENGTH);
            System.arraycopy(cipherText, 0, result, IV_LENGTH, cipherText.length);
            return Base64.getEncoder().encodeToString(result);
        } catch (Exception e) {
            throw new IllegalStateException("加密凭证失败", e);
        }
    }

    /**
     * 解密密文。
     *
     * @param cipherText Base64 编码的密文
     * @param secret     加密密钥原文
     * @return 明文
     */
    public static String decrypt(String cipherText, String secret) {
        if (cipherText == null || cipherText.isEmpty()) {
            return cipherText;
        }
        try {
            byte[] data = Base64.getDecoder().decode(cipherText);
            byte[] iv = new byte[IV_LENGTH];
            byte[] encrypted = new byte[data.length - IV_LENGTH];
            System.arraycopy(data, 0, iv, 0, IV_LENGTH);
            System.arraycopy(data, IV_LENGTH, encrypted, 0, encrypted.length);

            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, new SecretKeySpec(deriveKey(secret), "AES"),
                    new GCMParameterSpec(TAG_LENGTH_BITS, iv));
            return new String(cipher.doFinal(encrypted), StandardCharsets.UTF_8);
        } catch (Exception e) {
            throw new IllegalStateException("解密凭证失败", e);
        }
    }

    /**
     * 把配置的 secret 通过 SHA-256 派生成 32 字节 AES 密钥。
     *
     * @param secret 密钥原文
     * @return 32 字节密钥
     */
    private static byte[] deriveKey(String secret) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return digest.digest(secret.getBytes(StandardCharsets.UTF_8));
        } catch (Exception e) {
            throw new IllegalStateException("派生密钥失败", e);
        }
    }
}
