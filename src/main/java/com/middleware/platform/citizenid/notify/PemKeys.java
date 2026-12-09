package com.middleware.platform.citizenid.notify;

import com.middleware.platform.citizenid.config.CidPushProperties;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyFactory;
import java.security.PrivateKey;
import java.security.spec.PKCS8EncodedKeySpec;
import java.util.Base64;

/** Loads push credentials from a mounted secret file or a base64 environment value. */
final class PemKeys {

    /** File first, then base64; null when neither is set. */
    static String read(String file, String base64) {
        try {
            if (!CidPushProperties.blank(file)) return Files.readString(Path.of(file.trim()), StandardCharsets.UTF_8);
            if (!CidPushProperties.blank(base64)) {
                return new String(Base64.getMimeDecoder().decode(base64.trim()), StandardCharsets.UTF_8);
            }
            return null;
        } catch (Exception e) {
            throw new IllegalStateException("Could not read push credentials", e);
        }
    }

    /** A PKCS#8 PEM private key ({@code -----BEGIN PRIVATE KEY-----}), as in a service-account JSON or an APNs .p8. */
    static PrivateKey pkcs8(String pem, String algorithm) {
        try {
            String body = pem.replaceAll("-----(BEGIN|END) [A-Z ]+-----", "").replaceAll("\\s", "");
            return KeyFactory.getInstance(algorithm)
                    .generatePrivate(new PKCS8EncodedKeySpec(Base64.getDecoder().decode(body)));
        } catch (Exception e) {
            throw new IllegalStateException("Could not load the " + algorithm + " push key", e);
        }
    }

    private PemKeys() {}
}
