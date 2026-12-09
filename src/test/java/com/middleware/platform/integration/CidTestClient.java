package com.middleware.platform.integration;

import com.nimbusds.jose.*;
import com.nimbusds.jose.crypto.RSAEncrypter;
import com.nimbusds.jose.jwk.Curve;
import com.nimbusds.jose.jwk.ECKey;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.gen.ECKeyGenerator;
import com.nimbusds.jose.util.JSONObjectUtils;
import io.restassured.http.ContentType;
import io.restassured.response.Response;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.Signature;
import java.time.Instant;
import java.util.*;

import static io.restassured.RestAssured.given;

/** Plays the Yemen ID app in integration tests: encrypts to the app key, enrolls, signs requests. */
final class CidTestClient {

    /** base64 of "GOOD": the MOI stubs answer MATCH for it, NO_MATCH for anything else. */
    static final String MATCHING_PRINT = "R09PRA==";
    static final String OTHER_PRINT = "QkFE";

    record Enrolled(String deviceId, ECKey key) {}

    private final RSAKey appKey;

    @SuppressWarnings("unchecked")
    CidTestClient() throws Exception {
        Map<String, Object> key = given().get("/app/v1/crypto/key").then().statusCode(200)
                .extract().jsonPath().getMap("$");
        appKey = RSAKey.parse(JSONObjectUtils.toJSONString((Map<String, Object>) key.get("jwk")));
    }

    Map<String, Object> forApp(Map<String, Object> plaintext) throws JOSEException {
        JWEObject jwe = new JWEObject(
                new JWEHeader.Builder(JWEAlgorithm.RSA_OAEP_256, EncryptionMethod.A256GCM).keyID(appKey.getKeyID()).build(),
                new Payload(JSONObjectUtils.toJSONString(plaintext)));
        jwe.encrypt(new RSAEncrypter(appKey));
        return Map.of("encryptedPayload", jwe.serialize());
    }

    /** Runs the whole enrollment for a 12-digit national number and returns the bound device. */
    Enrolled enroll(String number) throws Exception {
        Map<String, Object> started = given().contentType(ContentType.JSON)
                .body(forApp(Map.of("nationalNumber", number)))
                .post("/app/v1/enroll/start").then().statusCode(201).extract().jsonPath().getMap("$");
        String id = (String) started.get("enrollmentId");
        String token = (String) started.get("enrollmentToken");
        step(id, token, "document", forApp(Map.of("ocrNationalNumber", number, "sdkVerdict", "PASS")));
        step(id, token, "biometrics", forApp(Map.of("fingerPosition", 2, "image", MATCHING_PRINT)));
        ECKey key = new ECKeyGenerator(Curve.P_256).generate();
        String deviceId = given().contentType(ContentType.JSON).header("X-Enrollment-Token", token)
                .body(Map.of("publicKeyJwk", key.toPublicJWK().toJSONObject(), "platform", "ANDROID",
                        "pushProvider", "FCM", "pushToken", "fcm-token"))
                .post("/app/v1/enroll/" + id + "/device").then().statusCode(200).extract().path("deviceId");
        return new Enrolled(deviceId, key);
    }

    /** A device-signed request (CID-Sig) with the exact body bytes that were signed. */
    static Response signed(Enrolled device, String method, String path, String body) throws Exception {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        long ts = Instant.now().getEpochSecond();
        String nonce = UUID.randomUUID().toString();
        String bodyHash = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
        Signature signer = Signature.getInstance("SHA256withECDSA");
        signer.initSign(device.key().toECPrivateKey());
        signer.update((method + "\n" + path + "\n" + ts + "\n" + nonce + "\n" + bodyHash).getBytes(StandardCharsets.UTF_8));
        String auth = "CID-Sig keyId=" + device.deviceId() + ", ts=" + ts + ", nonce=" + nonce
                + ", sig=" + Base64.getUrlEncoder().withoutPadding().encodeToString(signer.sign());
        var spec = given().header("Authorization", auth);
        if (!body.isEmpty()) spec = spec.contentType(ContentType.JSON).body(bytes);
        return spec.request(method, path);
    }

    private static void step(String id, String token, String step, Map<String, Object> body) {
        given().contentType(ContentType.JSON).header("X-Enrollment-Token", token).body(body)
                .post("/app/v1/enroll/" + id + "/" + step).then().statusCode(200);
    }
}
