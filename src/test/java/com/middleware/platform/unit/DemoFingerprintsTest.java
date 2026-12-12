package com.middleware.platform.unit;

import com.middleware.platform.citizenid.service.CidFingerprintService;
import com.middleware.platform.citizenid.service.CidFingerprintService.Capture;
import com.middleware.platform.common.error.ApplicationException;
import com.middleware.platform.common.error.ErrorCode;
import com.middleware.platform.citizenid.service.DemoFingerprints;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** The test-only demo switch: two locks, and a MOI-shaped answer. */
class DemoFingerprintsTest {

    static final Capture GOOD = new Capture(2, "R09PRA==");
    static final Capture BAD = new Capture(2, "QkFE");
    static final Capture REAL = new Capture(2, "iVBORw0KGgoAAAANSUhEUgAA");

    @Test
    @DisplayName("off unless requested AND attestation is off (production runs with attestation required)")
    void locks() {
        assertThat(new DemoFingerprints(false, "off").applies(GOOD)).isFalse();
        assertThat(new DemoFingerprints(true, "required").applies(GOOD)).isFalse();
        DemoFingerprints on = new DemoFingerprints(true, "off");
        assertThat(on.applies(GOOD)).isTrue();
        assertThat(on.applies(BAD)).isTrue();
        assertThat(on.applies(REAL)).isFalse();   // a real capture always goes to MOI
    }

    @Test
    @DisplayName("a demo match carries a made-up identity; a demo no-match carries none")
    @SuppressWarnings("unchecked")
    void answers() {
        DemoFingerprints on = new DemoFingerprints(true, "off");
        var match = on.answer(UUID.randomUUID(), "123456789012", GOOD);
        assertThat(match.match()).isTrue();
        assertThat(((Map<String, Object>) match.response().payload().get("verification"))).containsEntry("verification", "MATCH");
        assertThat(((Map<String, Object>) match.response().payload().get("person"))).containsEntry("nationalNumber", "123456789012");
        var noMatch = on.answer(UUID.randomUUID(), "123456789012", BAD);
        assertThat(noMatch.match()).isFalse();
        assertThat(noMatch.response().payload()).doesNotContainKey("person");
    }
    @Test
    @DisplayName("real fingerprints off: demo captures pass, any other capture is refused with 1514")
    void realFingerprintsOff() {
        DemoFingerprints demoOnly = new DemoFingerprints(true, "off", false);
        assertThatCode(() -> demoOnly.refuseIfReal(GOOD)).doesNotThrowAnyException();
        assertThatCode(() -> demoOnly.refuseIfReal(BAD)).doesNotThrowAnyException();
        assertThatThrownBy(() -> demoOnly.refuseIfReal(REAL))
                .isInstanceOfSatisfying(ApplicationException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.REAL_FINGERPRINTS_OFF));
        // with the demo itself unavailable (attestation required) even "GOOD" is a real capture
        assertThatThrownBy(() -> new DemoFingerprints(true, "required", false).refuseIfReal(GOOD))
                .isInstanceOf(ApplicationException.class);
        // default: nothing refused here, real captures go on to image checks and MOI
        assertThatCode(() -> new DemoFingerprints(true, "off").refuseIfReal(REAL)).doesNotThrowAnyException();
    }

    @Test
    @DisplayName("the refusal comes before image checks and before MOI (nothing else is touched)")
    void refusedBeforeAnythingElse() {
        // No validator, catalog or connector behind it: reaching any of them would throw NPE instead.
        var service = new CidFingerprintService(null, null, null, null, new DemoFingerprints(true, "off", false), null);
        assertThatThrownBy(() -> service.validate(REAL, "test"))
                .isInstanceOfSatisfying(ApplicationException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.REAL_FINGERPRINTS_OFF));
        assertThatThrownBy(() -> service.match(UUID.randomUUID(), null, "123456789012", REAL, "CID_TEST"))
                .isInstanceOfSatisfying(ApplicationException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.REAL_FINGERPRINTS_OFF));
        assertThat(service.match(UUID.randomUUID(), null, "123456789012", GOOD, "CID_TEST").match()).isTrue();
    }
}
