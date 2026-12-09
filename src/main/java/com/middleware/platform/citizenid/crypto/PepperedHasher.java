package com.middleware.platform.citizenid.crypto;

import org.springframework.stereotype.Component;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.util.Base64;
import java.util.HexFormat;

/**
 * HMAC-SHA256 with a server pepper ({@code PLATFORM_CID_HASH_PEPPER}) for
 * searchable columns such as {@code cid_citizens.national_number_hash}. A plain
 * SHA-256 of a 12-digit national number could be reversed by trying every
 * number; the pepper makes that impossible without the key.
 */
@Component
public class PepperedHasher {

    private static final int MIN_PEPPER_BYTES = 32;

    private final byte[] pepper;

    public PepperedHasher(CidProperties props) {
        this.pepper = parsePepper(props.hashPepper());
    }

    /** Lower-case hex HMAC-SHA256 (64 characters). */
    public String hash(String value) {
        if (pepper == null) {
            throw new IllegalStateException(
                    "CID hash pepper is not configured (set PLATFORM_CID_HASH_PEPPER to base64 of 32+ random bytes)");
        }
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(pepper, "HmacSHA256"));
            return HexFormat.of().formatHex(mac.doFinal(value.getBytes(StandardCharsets.UTF_8)));
        } catch (GeneralSecurityException ex) {
            throw new IllegalStateException("HMAC-SHA256 failed", ex);
        }
    }

    private static byte[] parsePepper(String material) {
        if (material == null || material.isBlank()) return null;
        byte[] bytes;
        try {
            bytes = Base64.getDecoder().decode(material.trim());
        } catch (IllegalArgumentException ex) {
            throw new IllegalStateException("PLATFORM_CID_HASH_PEPPER must be base64", ex);
        }
        if (bytes.length < MIN_PEPPER_BYTES) {
            throw new IllegalStateException("PLATFORM_CID_HASH_PEPPER must decode to at least 32 bytes");
        }
        return bytes;
    }
}
