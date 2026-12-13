package com.middleware.platform.citizenid.api;

import com.middleware.platform.citizenid.dto.*;
import com.middleware.platform.citizenid.security.CidPrincipal;
import com.middleware.platform.citizenid.service.ChallengeService;
import com.middleware.platform.citizenid.service.ConsentService;
import com.middleware.platform.citizenid.service.OtpBindingService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

/** The citizen's side of consent and the authenticator (spec §6). Every request is device-signed. */
@RestController
@RequestMapping("/app/v1")
@RequiredArgsConstructor
public class AppConsentController {

    private final ConsentService consents;
    private final ChallengeService challenges;
    private final OtpBindingService bindings;

    /** Pending consents and challenges, newest first. */
    @GetMapping("/inbox")
    public InboxResponse inbox(@AuthenticationPrincipal CidPrincipal principal) {
        return new InboxResponse(consents.inboxItems(principal), challenges.inboxItems(principal));
    }

    @GetMapping("/consents/{id}")
    public AppConsentView consent(@AuthenticationPrincipal CidPrincipal principal, @PathVariable UUID id) {
        return consents.view(principal, id);
    }

    @PostMapping("/consents/{id}/decision")
    public ConsentDecisionResponse decide(@AuthenticationPrincipal CidPrincipal principal, @PathVariable UUID id,
                                          @Valid @RequestBody AppDecisionRequest body) {
        return consents.decide(principal, id, body);
    }

    @PostMapping("/otp-bindings/claim")
    public ClaimBindingResponse claim(@AuthenticationPrincipal CidPrincipal principal,
                                      @Valid @RequestBody ClaimBindingRequest body) {
        return bindings.claim(principal, body.token());
    }

    /** The customer removes a provider's codes from the app. */
    @PostMapping("/otp-bindings/{id}/revoke")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void revoke(@AuthenticationPrincipal CidPrincipal principal, @PathVariable UUID id) {
        bindings.revokeByCitizen(principal, id);
    }
}
