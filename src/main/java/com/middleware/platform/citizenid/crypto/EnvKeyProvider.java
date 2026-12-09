package com.middleware.platform.citizenid.crypto;

import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.util.Base64;

/**
 * Option A of spec §2.3: the master key comes from the environment
 * ({@code PLATFORM_CID_MASTER_KEY}). For development and test only — on a
 * droplet the key sits on the same disk (and in the same backups) as the app.
 *
 * <p>The app still starts without a key; the first wrap or unwrap then fails
 * with a clear message, so environments that do not use CID are unaffected.
 */
@Slf4j
@Component
@ConditionalOnProperty(name = "platform.cid.key-provider", havingValue = "env", matchIfMissing = true)
public class EnvKeyProvider implements KeyProvider {

    private final String keyId;
    private final byte[] masterKey;

    public EnvKeyProvider(CidProperties props, Environment env) {
        this.keyId = props.masterKeyId() == null || props.masterKeyId().isBlank() ? "env-1" : props.masterKeyId();
        this.masterKey = parseKey(props.masterKey());
        if (masterKey != null && env.matchesProfiles("prod")) {
            log.warn("CID master key is held in the environment (key-provider=env). This is meant for "
                    + "development and test only; production CID data needs a KMS or Vault provider.");
        }
    }

    @Override
    public String currentKeyId() {
        return keyId;
    }

    @Override
    public byte[] wrap(byte[] dataKey) {
        return AesGcm.encrypt(requireKey(), dataKey, aad(keyId));
    }

    @Override
    public byte[] unwrap(String wrappedWithKeyId, byte[] wrappedKey) {
        if (!keyId.equals(wrappedWithKeyId)) {
            throw new IllegalStateException("Unknown CID master key id: " + wrappedWithKeyId);
        }
        return AesGcm.decrypt(requireKey(), wrappedKey, aad(wrappedWithKeyId));
    }

    private byte[] requireKey() {
        if (masterKey == null) {
            throw new IllegalStateException(
                    "CID master key is not configured (set PLATFORM_CID_MASTER_KEY to base64 of 32 random bytes)");
        }
        return masterKey;
    }

    private static byte[] aad(String keyId) {
        return ("cid-dek:" + keyId).getBytes(StandardCharsets.UTF_8);
    }

    private static byte[] parseKey(String material) {
        if (material == null || material.isBlank()) return null;
        byte[] key;
        try {
            key = Base64.getDecoder().decode(material.trim());
        } catch (IllegalArgumentException ex) {
            throw new IllegalStateException("PLATFORM_CID_MASTER_KEY must be base64", ex);
        }
        if (key.length != AesGcm.KEY_LEN) {
            throw new IllegalStateException("PLATFORM_CID_MASTER_KEY must decode to 32 bytes, got " + key.length);
        }
        return key;
    }
}
