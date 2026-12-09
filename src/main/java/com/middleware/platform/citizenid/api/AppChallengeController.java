package com.middleware.platform.citizenid.api;

import com.middleware.platform.citizenid.dto.AppChallengeView;
import com.middleware.platform.citizenid.dto.AppDecisionRequest;
import com.middleware.platform.citizenid.dto.ChallengeDecisionResponse;
import com.middleware.platform.citizenid.security.CidPrincipal;
import com.middleware.platform.citizenid.service.ChallengeService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

/** The citizen's side of transaction confirmation (spec §4.4, §6). Every request is device-signed. */
@RestController
@RequestMapping("/app/v1/challenges")
@RequiredArgsConstructor
public class AppChallengeController {

    private final ChallengeService challenges;

    @GetMapping("/{id}")
    public AppChallengeView challenge(@AuthenticationPrincipal CidPrincipal principal, @PathVariable UUID id) {
        return challenges.view(principal, id);
    }

    /** Answers the current PUSH or BIOMETRIC step; a BIOMETRIC approval carries the fingerprint JWE. */
    @PostMapping("/{id}/decision")
    public ChallengeDecisionResponse decide(@AuthenticationPrincipal CidPrincipal principal, @PathVariable UUID id,
                                            @Valid @RequestBody AppDecisionRequest body) {
        return challenges.decide(principal, id, body);
    }
}
