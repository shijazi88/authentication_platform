package com.middleware.platform.citizenid.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.middleware.platform.citizenid.crypto.EnvelopeEncryptor;
import com.middleware.platform.citizenid.domain.AppKeyStatus;
import com.middleware.platform.citizenid.domain.CidAppKey;
import com.middleware.platform.citizenid.repo.CidAppKeyRepository;
import com.middleware.platform.common.error.ApplicationException;
import com.middleware.platform.common.error.ErrorCode;
import com.nimbusds.jose.EncryptionMethod;
import com.nimbusds.jose.JWEAlgorithm;
import com.nimbusds.jose.JWEObject;
import com.nimbusds.jose.crypto.RSADecrypter;
import com.nimbusds.jose.jwk.KeyUse;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.KeyFactory;
import java.security.SecureRandom;
import java.security.interfaces.RSAPrivateKey;
import java.security.spec.PKCS8EncodedKeySpec;
import java.time.Instant;
import java.util.Base64;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The platform key the Yemen ID app encrypts PII to (spec §6). Created on
 * first use; the private key is stored envelope-encrypted and kept in memory
 * once unwrapped.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class CidAppKeyService {

    static final String PRIVATE_KEY_CONTEXT = "cid_app_keys.private_key";
    private static final int RSA_BITS = 3072;

    private final CidAppKeyRepository keys;
    private final EnvelopeEncryptor encryptor;
    private final ObjectMapper objectMapper;
    private final Map<String, RSAPrivateKey> privateKeys = new ConcurrentHashMap<>();

    @Transactional
    public synchronized CidAppKey activeKey() {
        return keys.findFirstByStatusOrderByCreatedAtDesc(AppKeyStatus.ACTIVE).orElseGet(this::generate);
    }

    /** Decrypts a JWE the app made with an app key (active or retired). Never logs the content. */
    public Map<String, Object> decrypt(String jweCompact) {
        if (jweCompact == null || jweCompact.isBlank()) {
            throw new ApplicationException(ErrorCode.BAD_REQUEST, "encryptedPayload is required");
        }
        try {
            JWEObject jwe = JWEObject.parse(jweCompact);
            if (!JWEAlgorithm.RSA_OAEP_256.equals(jwe.getHeader().getAlgorithm())
                    || !EncryptionMethod.A256GCM.equals(jwe.getHeader().getEncryptionMethod())) {
                throw new ApplicationException(ErrorCode.BAD_REQUEST, "Use RSA-OAEP-256 with A256GCM");
            }
            String kid = jwe.getHeader().getKeyID();
            CidAppKey key = kid == null ? null : keys.findById(kid).orElse(null);
            if (key == null) {
                throw new ApplicationException(ErrorCode.BAD_REQUEST,
                        "Unknown encryption key; fetch /app/v1/crypto/key again");
            }
            jwe.decrypt(new RSADecrypter(privateKey(key)));
            return objectMapper.readValue(jwe.getPayload().toString(), new TypeReference<Map<String, Object>>() {});
        } catch (ApplicationException e) {
            throw e;
        } catch (Exception e) {
            log.warn("CID payload decryption failed: {}", e.getMessage());
            throw new ApplicationException(ErrorCode.BAD_REQUEST, "Could not decrypt the payload");
        }
    }

    private CidAppKey generate() {
        try {
            byte[] id = new byte[12];
            new SecureRandom().nextBytes(id);
            RSAKey rsa = new RSAKeyGenerator(RSA_BITS)
                    .keyID("cid_" + Base64.getUrlEncoder().withoutPadding().encodeToString(id))
                    .keyUse(KeyUse.ENCRYPTION)
                    .algorithm(JWEAlgorithm.RSA_OAEP_256)
                    .generate();
            String pkcs8 = Base64.getEncoder().encodeToString(rsa.toRSAPrivateKey().getEncoded());
            CidAppKey key = keys.save(CidAppKey.builder()
                    .kid(rsa.getKeyID())
                    .publicJwk(rsa.toPublicJWK().toJSONString())
                    .privateKeyEnc(encryptor.encrypt(pkcs8, PRIVATE_KEY_CONTEXT))
                    .status(AppKeyStatus.ACTIVE)
                    .createdAt(Instant.now())
                    .build());
            log.info("Created CID app encryption key {}", key.getKid());
            return key;
        } catch (ApplicationException | IllegalStateException e) {
            throw e;
        } catch (Exception e) {
            throw new ApplicationException(ErrorCode.INTERNAL_ERROR, "Failed to create the app encryption key", e);
        }
    }

    private RSAPrivateKey privateKey(CidAppKey key) {
        return privateKeys.computeIfAbsent(key.getKid(), kid -> {
            try {
                byte[] pkcs8 = Base64.getDecoder().decode(encryptor.decrypt(key.getPrivateKeyEnc(), PRIVATE_KEY_CONTEXT));
                return (RSAPrivateKey) KeyFactory.getInstance("RSA").generatePrivate(new PKCS8EncodedKeySpec(pkcs8));
            } catch (Exception e) {
                throw new IllegalStateException("Cannot load CID app key " + kid, e);
            }
        });
    }
}
