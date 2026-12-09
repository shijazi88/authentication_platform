package com.middleware.platform.unit;

import com.middleware.platform.citizenid.domain.ActionType;
import com.middleware.platform.citizenid.service.RiskPolicy;
import org.junit.jupiter.api.Test;

import java.util.List;

import static com.middleware.platform.citizenid.domain.VerificationMethod.*;
import static org.assertj.core.api.Assertions.assertThat;

class RiskPolicyTest {

    @Test
    void defaultsAreThePlatformFloor() {
        assertThat(RiskPolicy.plan(ActionType.LOGIN, null).steps()).containsExactly(OTP);
        assertThat(RiskPolicy.plan(ActionType.PAYMENT, null).steps()).containsExactly(PUSH);
        assertThat(RiskPolicy.plan(ActionType.PAYMENT_NEW_RECIPIENT, null).steps()).containsExactly(PUSH, BIOMETRIC);
        assertThat(RiskPolicy.plan(ActionType.CREDENTIAL_CHANGE, null).steps()).containsExactly(BIOMETRIC);
        assertThat(RiskPolicy.plan(ActionType.PAYMENT, null).raised()).isFalse();
    }

    @Test
    void aProviderCanAskForMoreButNeverLess() {
        // Stronger request: added; a code is dropped once the device signs.
        assertThat(RiskPolicy.plan(ActionType.LOGIN, PUSH).steps()).containsExactly(PUSH);
        assertThat(RiskPolicy.plan(ActionType.PAYMENT, BIOMETRIC).steps()).containsExactly(PUSH, BIOMETRIC);
        // Weaker request: the floor stands, and the response says the policy raised it.
        RiskPolicy.Plan raised = RiskPolicy.plan(ActionType.CREDENTIAL_CHANGE, OTP);
        assertThat(raised.steps()).isEqualTo(List.of(BIOMETRIC));
        assertThat(raised.raised()).isTrue();
        assertThat(RiskPolicy.plan(ActionType.PAYMENT_NEW_RECIPIENT, PUSH).raised()).isTrue();
        assertThat(RiskPolicy.plan(ActionType.PAYMENT, PUSH).raised()).isFalse();
    }
}
