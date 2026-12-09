package com.middleware.platform.citizenid.service;

import com.middleware.platform.citizenid.crypto.EnvelopeEncryptor;
import com.middleware.platform.citizenid.domain.CidDevice;
import com.middleware.platform.citizenid.dto.PushTokenRequest;
import com.middleware.platform.citizenid.repo.CidDeviceRepository;
import com.middleware.platform.citizenid.security.CidPrincipal;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Device-level actions an enrolled, signed-in app can take. */
@Service
@RequiredArgsConstructor
public class CidDeviceService {

    private final CidDeviceRepository devices;
    private final EnvelopeEncryptor encryptor;

    /** The push service hands the app a new token from time to time (spec §6, {@code PUT /app/v1/device/push-token}). */
    @Transactional
    public void updatePushToken(CidPrincipal principal, PushTokenRequest req) {
        CidDevice device = devices.findById(principal.deviceId()).orElseThrow();
        device.setPushProvider(req.pushProvider());
        device.setPushTokenEnc(encryptor.encrypt(req.pushToken(), EnrollmentService.PUSH_TOKEN_CONTEXT));
    }
}
