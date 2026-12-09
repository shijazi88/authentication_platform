package com.middleware.platform.integration;

import com.middleware.platform.citizenid.crypto.EnvelopeEncryptor;
import com.middleware.platform.citizenid.crypto.PepperedHasher;
import com.middleware.platform.citizenid.domain.*;
import com.middleware.platform.citizenid.repo.CidAppNonceRepository;
import com.middleware.platform.citizenid.repo.CidCitizenRepository;
import com.middleware.platform.citizenid.repo.CidDeviceRepository;
import com.middleware.platform.citizenid.repo.CidDocumentRepository;
import com.middleware.platform.citizenid.service.AppNonceService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * The V28 CID tables against a real MySQL: encrypted national numbers found by
 * hash, the one-ACTIVE-device rule, documents, and nonce replay protection.
 */
@SpringBootTest
@Import(TestContainersConfig.class)
@Testcontainers
class CidFoundationIntegrationTest {

    private static final String NUMBER_CONTEXT = "cid_citizens.national_number";

    @Autowired EnvelopeEncryptor encryptor;
    @Autowired PepperedHasher hasher;
    @Autowired CidCitizenRepository citizens;
    @Autowired CidDeviceRepository devices;
    @Autowired CidDocumentRepository documents;
    @Autowired CidAppNonceRepository nonceRows;
    @Autowired AppNonceService nonces;
    @Autowired JdbcTemplate jdbc;

    @Test
    @DisplayName("a citizen is found by the hash of either number format, and the stored number decrypts")
    void citizenStoredEncryptedAndFoundByHash() {
        String number = randomNumber();
        CidCitizen saved = citizens.saveAndFlush(newCitizen(number));

        String dashed = number.substring(0, 4) + "-" + number.substring(4, 8) + "-" + number.substring(8);
        CidCitizen found = citizens.findByNationalNumberHash(hasher.hash(NationalNumbers.canonical(dashed))).orElseThrow();

        assertThat(found.getId()).isEqualTo(saved.getId());
        assertThat(encryptor.decrypt(found.getNationalNumberEnc(), NUMBER_CONTEXT)).isEqualTo(number);
        String raw = jdbc.queryForObject("select hex(national_number_enc) from cid_citizens where id = ?",
                String.class, saved.getId().toString());
        assertThat(raw).doesNotContain(hexOf(number));

        assertThatThrownBy(() -> citizens.saveAndFlush(newCitizen(number)))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    @DisplayName("a citizen can have only one ACTIVE device; replacing it frees the slot")
    void oneActiveDevicePerCitizen() {
        CidCitizen citizen = citizens.saveAndFlush(newCitizen(randomNumber()));
        CidDevice first = devices.saveAndFlush(newDevice(citizen.getId()));

        assertThatThrownBy(() -> devices.saveAndFlush(newDevice(citizen.getId())))
                .isInstanceOf(DataIntegrityViolationException.class);

        first.setStatus(DeviceStatus.REPLACED);
        devices.saveAndFlush(first);
        CidDevice second = devices.saveAndFlush(newDevice(citizen.getId()));

        assertThat(devices.findByCitizenIdAndStatus(citizen.getId(), DeviceStatus.ACTIVE))
                .get().extracting(CidDevice::getId).isEqualTo(second.getId());
    }

    @Test
    @DisplayName("a document keeps its OCR fields encrypted and its number as the same hash")
    void documentRoundTrip() {
        String number = randomNumber();
        CidCitizen citizen = citizens.saveAndFlush(newCitizen(number));
        documents.saveAndFlush(CidDocument.builder()
                .citizenId(citizen.getId())
                .docType(DocumentType.NATIONAL_ID)
                .ocrNationalNumberHash(hasher.hash(number))
                .ocrNameEnc(encryptor.encrypt("أحمد صالح", "cid_documents.ocr_name"))
                .expiryDate(LocalDate.of(2031, 5, 1))
                .mrzValid(true)
                .tamperScore(3)
                .result(DocCheckResult.PASS)
                .createdAt(Instant.now())
                .build());

        CidDocument doc = documents.findByCitizenIdOrderByCreatedAtDesc(citizen.getId()).get(0);

        assertThat(doc.getOcrNationalNumberHash()).isEqualTo(citizen.getNationalNumberHash());
        assertThat(encryptor.decrypt(doc.getOcrNameEnc(), "cid_documents.ocr_name")).isEqualTo("أحمد صالح");
    }

    @Test
    @DisplayName("a nonce is accepted once; expired nonces are purged")
    void nonceReplayProtection() {
        CidCitizen citizen = citizens.saveAndFlush(newCitizen(randomNumber()));
        CidDevice device = devices.saveAndFlush(newDevice(citizen.getId()));
        String nonce = UUID.randomUUID().toString();

        assertThat(nonces.consume(nonce, device.getId())).isTrue();
        assertThat(nonces.consume(nonce, device.getId())).isFalse();
        assertThat(nonces.consume("", device.getId())).isFalse();
        assertThat(nonces.consume("x".repeat(65), device.getId())).isFalse();

        String old = UUID.randomUUID().toString();
        nonceRows.saveAndFlush(new CidAppNonce(old, device.getId(), Instant.now().minus(1, ChronoUnit.MINUTES)));

        assertThat(nonces.purgeExpired()).isGreaterThanOrEqualTo(1);
        assertThat(nonceRows.existsById(old)).isFalse();
        assertThat(nonceRows.existsById(nonce)).isTrue();
    }

    private CidCitizen newCitizen(String number) {
        Instant now = Instant.now();
        return CidCitizen.builder()
                .nationalNumberHash(hasher.hash(number))
                .nationalNumberEnc(encryptor.encrypt(number, NUMBER_CONTEXT))
                .status(CitizenStatus.PENDING)
                .enrollmentLevel(EnrollmentLevel.DOC_FINGER)
                .createdAt(now)
                .updatedAt(now)
                .build();
    }

    private static CidDevice newDevice(UUID citizenId) {
        return CidDevice.builder()
                .citizenId(citizenId)
                .publicKeyJwk("{\"kty\":\"EC\",\"crv\":\"P-256\",\"x\":\"…\",\"y\":\"…\"}")
                .platform(DevicePlatform.ANDROID)
                .pushProvider(PushProvider.FCM)
                .status(DeviceStatus.ACTIVE)
                .boundAt(Instant.now())
                .build();
    }

    private static String randomNumber() {
        return String.format("%012d", ThreadLocalRandom.current().nextLong(1_000_000_000_000L));
    }

    private static String hexOf(String s) {
        return java.util.HexFormat.of().withUpperCase().formatHex(s.getBytes(java.nio.charset.StandardCharsets.UTF_8));
    }
}
