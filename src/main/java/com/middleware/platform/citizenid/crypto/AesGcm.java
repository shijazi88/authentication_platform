package com.middleware.platform.citizenid.crypto;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Arrays;

/** AES-256-GCM with a fresh 12-byte IV per call. Output layout: {@code iv || ciphertext || tag}. */
final class AesGcm {

    static final int KEY_LEN = 32;
    private static final int IV_LEN = 12;
    private static final int TAG_BITS = 128;
    private static final SecureRandom RANDOM = new SecureRandom();

    private AesGcm() {}

    static byte[] newKey() {
        byte[] key = new byte[KEY_LEN];
        RANDOM.nextBytes(key);
        return key;
    }

    static byte[] encrypt(byte[] key, byte[] plaintext, byte[] aad) {
        try {
            byte[] iv = new byte[IV_LEN];
            RANDOM.nextBytes(iv);
            Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
            c.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(key, "AES"), new GCMParameterSpec(TAG_BITS, iv));
            c.updateAAD(aad);
            byte[] ct = c.doFinal(plaintext);
            byte[] out = Arrays.copyOf(iv, IV_LEN + ct.length);
            System.arraycopy(ct, 0, out, IV_LEN, ct.length);
            return out;
        } catch (GeneralSecurityException ex) {
            throw new IllegalStateException("AES-GCM encryption failed", ex);
        }
    }

    /** Throws {@link IllegalStateException} when the key, the AAD or the bytes do not match. */
    static byte[] decrypt(byte[] key, byte[] ivAndCiphertext, byte[] aad) {
        if (ivAndCiphertext.length < IV_LEN + TAG_BITS / 8) {
            throw new IllegalStateException("AES-GCM input is too short");
        }
        try {
            Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
            c.init(Cipher.DECRYPT_MODE, new SecretKeySpec(key, "AES"),
                    new GCMParameterSpec(TAG_BITS, ivAndCiphertext, 0, IV_LEN));
            c.updateAAD(aad);
            return c.doFinal(ivAndCiphertext, IV_LEN, ivAndCiphertext.length - IV_LEN);
        } catch (GeneralSecurityException ex) {
            throw new IllegalStateException("AES-GCM decryption failed (wrong key, context or tampered data)", ex);
        }
    }
}
