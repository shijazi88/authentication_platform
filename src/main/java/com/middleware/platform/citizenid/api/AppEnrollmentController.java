package com.middleware.platform.citizenid.api;

import com.middleware.platform.citizenid.dto.*;
import com.middleware.platform.citizenid.service.EnrollmentService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

/**
 * Yemen ID app enrollment (spec §4.1, §6). Anonymous: protected by app
 * attestation at start and by the enrollment token on every later step.
 */
@RestController
@RequestMapping("/app/v1/enroll")
@RequiredArgsConstructor
public class AppEnrollmentController {

    static final String TOKEN_HEADER = "X-Enrollment-Token";

    private final EnrollmentService enrollment;

    /** Body: JWE of {@code {"nationalNumber": "…"}}. */
    @PostMapping("/start")
    @ResponseStatus(HttpStatus.CREATED)
    public EnrollmentStartResponse start(@RequestBody EncryptedBody body,
                                         @RequestHeader(value = "X-App-Attestation", required = false) String attestation,
                                         HttpServletRequest request) {
        return enrollment.start(body, attestation, request.getRemoteAddr());
    }

    /** Body: JWE of the SDK's document result (ocrNationalNumber, ocrName, ocrDob, expiryDate, mrzValid, tamperScore, sdkVerdict). */
    @PostMapping("/{id}/document")
    public DocumentCheckResponse document(@PathVariable UUID id,
                                          @RequestHeader(value = TOKEN_HEADER, required = false) String token,
                                          @RequestBody EncryptedBody body) {
        return enrollment.submitDocument(id, token, body);
    }

    /** Body: JWE of {@code {"fingerPosition": 2, "image": "<base64 WSQ or greyscale PNG>"}}. */
    @PostMapping("/{id}/biometrics")
    public FingerprintCheckResponse biometrics(@PathVariable UUID id,
                                               @RequestHeader(value = TOKEN_HEADER, required = false) String token,
                                               @RequestBody EncryptedBody body) {
        return enrollment.submitFingerprint(id, token, body);
    }

    @PostMapping("/{id}/device")
    public DeviceBoundResponse device(@PathVariable UUID id,
                                      @RequestHeader(value = TOKEN_HEADER, required = false) String token,
                                      @Valid @RequestBody BindDeviceRequest body) {
        return enrollment.bindDevice(id, token, body);
    }
}
