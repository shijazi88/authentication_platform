package com.middleware.platform.citizenid.api;

import com.middleware.platform.citizenid.dto.*;
import com.middleware.platform.citizenid.service.ConsentService;
import com.middleware.platform.citizenid.service.OtpBindingService;
import com.middleware.platform.common.error.ApplicationException;
import com.middleware.platform.common.error.ErrorCode;
import com.middleware.platform.common.tenant.TenantContext;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

/**
 * Yemen ID for service providers — banks, telecom operators, insurers,
 * government services (spec §5). HTTP Basic like the verify API; bodies that
 * carry a national number must be a JWE to the provider's certificate.
 */
@RestController
@RequestMapping("/api/v1/cid")
@RequiredArgsConstructor
public class CidProviderController {

    private final ConsentService consents;
    private final OtpBindingService bindings;

    /** JWE of {@code {nationalNumber, purpose, reference?, requestedFields?}}. */
    @PostMapping("/consents")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public ConsentCreatedResponse createConsent(@RequestBody EncryptedBody body) {
        return consents.create(tenant(), body);
    }

    @GetMapping("/consents/{id}")
    public ConsentResponse getConsent(@PathVariable UUID id) {
        return consents.get(tenant().tenantId(), id);
    }

    @PostMapping("/consents/{id}/cancel")
    public ConsentResponse cancelConsent(@PathVariable UUID id) {
        return consents.cancel(tenant().tenantId(), id);
    }

    /** JWE of {@code {nationalNumber, code}}. */
    @PostMapping("/otp/verify")
    public OtpVerifyResponse verifyOtp(@RequestBody EncryptedBody body) {
        return bindings.verify(tenant(), body);
    }

    @PostMapping("/otp-bindings/{id}/revoke")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void revokeBinding(@PathVariable UUID id) {
        bindings.revoke(tenant().tenantId(), id);
    }

    private static TenantContext.TenantInfo tenant() {
        TenantContext.TenantInfo t = TenantContext.get();
        if (t == null) throw new ApplicationException(ErrorCode.UNAUTHENTICATED, "No tenant in context");
        return t;
    }
}
