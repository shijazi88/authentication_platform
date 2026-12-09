package com.middleware.platform.citizenid.crypto;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Key settings for the Yemen ID citizen app (docs/YEMEN_ID_DEVELOPER_SPEC.md §2.3).
 *
 * @param keyProvider         where the master key lives: {@code env} (dev/test only); KMS / Vault providers come later
 * @param masterKeyId         id stored with every encrypted value, so a rotated key can still be found
 * @param masterKey           base64 of a 32-byte AES key (env provider only)
 * @param hashPepper          base64 of at least 32 random bytes; HMAC key for searchable hashes
 * @param dataKeyCacheMinutes how long unwrapped data keys stay in memory
 */
@ConfigurationProperties(prefix = "platform.cid")
public record CidProperties(
        String keyProvider,
        String masterKeyId,
        String masterKey,
        String hashPepper,
        Integer dataKeyCacheMinutes
) {
    public int dataKeyCacheMinutesOrDefault() {
        return dataKeyCacheMinutes == null ? 5 : dataKeyCacheMinutes;
    }
}
