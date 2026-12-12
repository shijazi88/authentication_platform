package com.middleware.platform.integration;

import com.middleware.platform.citizenid.crypto.EnvelopeEncryptor;
import com.middleware.platform.citizenid.crypto.PepperedHasher;
import com.middleware.platform.citizenid.domain.*;
import com.middleware.platform.citizenid.dto.AdminCitizenDetail;
import com.middleware.platform.citizenid.repo.CidCitizenRepository;
import com.middleware.platform.citizenid.repo.CidDeviceRepository;
import com.middleware.platform.citizenid.repo.CidEnrollmentRepository;
import com.middleware.platform.citizenid.service.CidAdminService;
import com.middleware.platform.common.error.ApplicationException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.PageRequest;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.time.Instant;
import java.util.concurrent.ThreadLocalRandom;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** The support team's Yemen ID view: masking, search, the status rules and the review queue. */
@SpringBootTest
@Import(TestContainersConfig.class)
@Testcontainers
class CidAdminIntegrationTest {

    @Autowired CidAdminService admin;
    @Autowired CidCitizenRepository citizens;
    @Autowired CidDeviceRepository devices;
    @Autowired CidEnrollmentRepository enrollments;
    @Autowired EnvelopeEncryptor encryptor;
    @Autowired PepperedHasher hasher;

    @Test
    @DisplayName("citizens are masked, found by full number, suspended, reactivated and revoked with their device")
    void citizenLifecycle() {
        String number = randomNumber();
        CidCitizen citizen = activeCitizen(number);
        CidDevice device = devices.saveAndFlush(CidDevice.builder().citizenId(citizen.getId())
                .publicKeyJwk("{}").platform(DevicePlatform.IOS).status(DeviceStatus.ACTIVE)
                .boundAt(Instant.now()).lastSeenAt(Instant.now()).build());

        var found = admin.citizens(null, number.substring(0, 4) + "-" + number.substring(4, 8) + "-" + number.substring(8),
                PageRequest.of(0, 10)).getContent();
        assertThat(found).hasSize(1);
        assertThat(found.get(0).maskedNationalNumber()).isEqualTo("XXXX-XXXX-" + number.substring(8))
                .doesNotContain(number.substring(0, 8));
        assertThat(found.get(0).devicePlatform()).isEqualTo("IOS");

        assertThat(admin.setStatus(citizen.getId(), CitizenStatus.SUSPENDED).citizen().status()).isEqualTo("SUSPENDED");
        assertThat(admin.setStatus(citizen.getId(), CitizenStatus.ACTIVE).citizen().status()).isEqualTo("ACTIVE");
        AdminCitizenDetail revoked = admin.setStatus(citizen.getId(), CitizenStatus.REVOKED);
        assertThat(revoked.citizen().status()).isEqualTo("REVOKED");
        assertThat(revoked.devices()).extracting(AdminCitizenDetail.Device::status).containsExactly("REVOKED");
        assertThat(devices.findById(device.getId()).orElseThrow().getStatus()).isEqualTo(DeviceStatus.REVOKED);

        assertThatThrownBy(() -> admin.setStatus(citizen.getId(), CitizenStatus.ACTIVE))
                .isInstanceOf(ApplicationException.class);   // revoking is final
    }

    @Test
    @DisplayName("an enrollment under review shows in the queue and can be closed")
    void reviewQueue() {
        CidCitizen citizen = activeCitizen(randomNumber());
        CidEnrollment review = enrollments.saveAndFlush(CidEnrollment.builder().citizenId(citizen.getId())
                .tokenHash("0".repeat(64)).status(EnrollmentStatus.REVIEW).failureReason("FINGERPRINT_ATTEMPTS")
                .fingerprintAttempts(3).expiresAt(Instant.now()).createdAt(Instant.now()).updatedAt(Instant.now())
                .build());

        assertThat(admin.counts().reviewQueue()).isGreaterThanOrEqualTo(1);
        assertThat(admin.enrollments(EnrollmentStatus.REVIEW, PageRequest.of(0, 100)).getContent())
                .anySatisfy(e -> {
                    assertThat(e.id()).isEqualTo(review.getId());
                    assertThat(e.failureReason()).isEqualTo("FINGERPRINT_ATTEMPTS");
                });

        assertThat(admin.closeReview(review.getId()).status()).isEqualTo("FAILED");
        assertThatThrownBy(() -> admin.closeReview(review.getId())).isInstanceOf(ApplicationException.class);
        assertThat(admin.citizen(citizen.getId()).enrollments())
                .extracting(e -> e.failureReason()).containsExactly("CLOSED_BY_SUPPORT");
    }

    private CidCitizen activeCitizen(String number) {
        Instant now = Instant.now();
        return citizens.saveAndFlush(CidCitizen.builder()
                .nationalNumberHash(hasher.hash(number))
                .nationalNumberEnc(encryptor.encrypt(number, "cid_citizens.national_number"))
                .status(CitizenStatus.ACTIVE).enrollmentLevel(EnrollmentLevel.DOC_FINGER)
                .enrolledAt(now).createdAt(now).updatedAt(now).build());
    }

    private static String randomNumber() {
        return String.format("%012d", ThreadLocalRandom.current().nextLong(1_000_000_000_000L));
    }
}
