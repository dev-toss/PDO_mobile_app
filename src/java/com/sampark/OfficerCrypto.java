package com.sampark;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.ResourceBundle;
import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

final class OfficerCrypto {
    private static final int IV_BYTES = 12;
    private static final int TAG_BITS = 128;
    private static final SecureRandom RANDOM = new SecureRandom();

    private OfficerCrypto() {}

    static String encrypt(String value) throws Exception {
        byte[] iv = new byte[IV_BYTES];
        RANDOM.nextBytes(iv);
        Cipher cipher = cipher(Cipher.ENCRYPT_MODE, iv);
        byte[] encrypted = cipher.doFinal(value.getBytes(StandardCharsets.UTF_8));
        return Base64.getEncoder().encodeToString(ByteBuffer.allocate(iv.length + encrypted.length)
                .put(iv).put(encrypted).array());
    }

    static String decrypt(String value) throws Exception {
        byte[] packed = Base64.getDecoder().decode(value);
        if (packed.length <= IV_BYTES) throw new IllegalArgumentException("Invalid encrypted password");
        byte[] iv = new byte[IV_BYTES];
        byte[] encrypted = new byte[packed.length - IV_BYTES];
        System.arraycopy(packed, 0, iv, 0, IV_BYTES);
        System.arraycopy(packed, IV_BYTES, encrypted, 0, encrypted.length);
        return new String(cipher(Cipher.DECRYPT_MODE, iv).doFinal(encrypted), StandardCharsets.UTF_8);
    }

    private static Cipher cipher(int mode, byte[] iv) throws Exception {
        String configured = ResourceBundle.getBundle("db").getString("officer.auth.encryption.key").trim();
        byte[] key = Base64.getDecoder().decode(configured);
        if (key.length != 32) throw new IllegalStateException("Officer encryption key must be 32 bytes");
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(mode, new SecretKeySpec(key, "AES"), new GCMParameterSpec(TAG_BITS, iv));
        return cipher;
    }
}
