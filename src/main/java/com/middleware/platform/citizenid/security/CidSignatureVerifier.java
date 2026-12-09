package com.middleware.platform.citizenid.security;

import com.middleware.platform.citizenid.domain.CidCitizen;
import com.middleware.platform.citizenid.domain.CidDevice;
import com.middleware.platform.citizenid.domain.CitizenStatus;
import com.middleware.platform.citizenid.domain.DeviceStatus;
import com.middleware.platform.citizenid.repo.CidCitizenRepository;
import com.middleware.platform.citizenid.repo.CidDeviceRepository;
import com.middleware.platform.citizenid.service.AppNonceService;
import com.middleware.platform.common.error.ApplicationException;
import com.middleware.platform.common.error.ErrorCode;
import com.nimbusds.jose.jwk.ECKey;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.Signature;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.Map;
import java.util.UUID;

/**
 * Checks a device-signed app request (spec §6):
 * <pre>
 * Authorization: CID-Sig keyId={deviceId}, ts={unix seconds}, nonce={uuid}, sig={base64url}
 * signed text  = METHOD \n PATH[?QUERY] \n ts \n nonce \n hex(sha256(body))
 * sig          = ECDSA P-256 / SHA-256, DER-encoded (what Android Keystore and iOS SecKey produce)
 * </pre>
 * The device must be ACTIVE, its citizen ACTIVE, the timestamp within 60 s and
 * the nonce unused. The nonce is spent only after the signature checks out.
 */
@Component
@RequiredArgsConstructor
public class CidSignatureVerifier {

    static final String SCHEME = "CID-Sig ";
    private static final Duration CLOCK_SKEW = Duration.ofSeconds(60);
    private static final Duration LAST_SEEN_RESOLUTION = Duration.ofMinutes(1);

    private final CidDeviceRepository devices;
    private final CidCitizenRepository citizens;
    private final AppNonceService nonces;

    public CidPrincipal verify(String authorization, String method, String pathAndQuery, byte[] body) {
        Map<String, String> p = parse(authorization);
        UUID deviceId;
        long ts;
        byte[] sig;
        try {
            deviceId = UUID.fromString(p.get("keyId"));
            ts = Long.parseLong(p.get("ts"));
            sig = Base64.getUrlDecoder().decode(p.get("sig"));
        } catch (RuntimeException ex) {
            throw unauthenticated("Malformed CID-Sig header");
        }
        String nonce = p.get("nonce");
        if (nonce == null || nonce.isBlank()) throw unauthenticated("Malformed CID-Sig header");

        Instant now = Instant.now();
        if (Duration.between(Instant.ofEpochSecond(ts), now).abs().compareTo(CLOCK_SKEW) > 0) {
            throw unauthenticated("Request time is too far from server time");
        }
        CidDevice device = devices.findById(deviceId)
                .filter(d -> d.getStatus() == DeviceStatus.ACTIVE)
                .orElseThrow(() -> unauthenticated("Unknown or inactive device"));
        CidCitizen citizen = citizens.findById(device.getCitizenId()).orElseThrow();
        if (citizen.getStatus() != CitizenStatus.ACTIVE) {
            throw new ApplicationException(ErrorCode.CITIZEN_SUSPENDED, ErrorCode.CITIZEN_SUSPENDED.defaultMessage());
        }

        String signed = method + "\n" + pathAndQuery + "\n" + ts + "\n" + nonce + "\n" + sha256Hex(body);
        if (!validSignature(device.getPublicKeyJwk(), signed, sig)) {
            throw unauthenticated("Invalid request signature");
        }
        if (!nonces.consume(nonce, deviceId)) {
            throw unauthenticated("This request was already used");
        }
        if (device.getLastSeenAt() == null || device.getLastSeenAt().isBefore(now.minus(LAST_SEEN_RESOLUTION))) {
            device.setLastSeenAt(now);
            devices.save(device);
        }
        return new CidPrincipal(citizen.getId(), deviceId);
    }

    private static Map<String, String> parse(String authorization) {
        if (authorization == null || !authorization.startsWith(SCHEME)) {
            throw unauthenticated("Missing CID-Sig authorization");
        }
        Map<String, String> params = new HashMap<>();
        for (String part : authorization.substring(SCHEME.length()).split(",")) {
            int eq = part.indexOf('=');
            if (eq > 0) params.put(part.substring(0, eq).trim(), part.substring(eq + 1).trim());
        }
        return params;
    }

    private static boolean validSignature(String publicJwk, String signed, byte[] sig) {
        try {
            Signature verifier = Signature.getInstance("SHA256withECDSA");
            verifier.initVerify(ECKey.parse(publicJwk).toECPublicKey());
            verifier.update(signed.getBytes(StandardCharsets.UTF_8));
            return verifier.verify(sig);
        } catch (Exception ex) {
            return false;
        }
    }

    private static String sha256Hex(byte[] body) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(body));
        } catch (Exception ex) {
            throw new IllegalStateException(ex);
        }
    }

    private static ApplicationException unauthenticated(String message) {
        return new ApplicationException(ErrorCode.UNAUTHENTICATED, message);
    }
}
