package com.middleware.platform.citizenid.api;

import com.middleware.platform.citizenid.domain.BindingStatus;
import com.middleware.platform.citizenid.domain.ChallengeStatus;
import com.middleware.platform.citizenid.domain.ConsentStatus;
import com.middleware.platform.citizenid.dto.CidRelations;
import com.middleware.platform.citizenid.service.CidRelationsService;
import com.middleware.platform.iam.security.CurrentTenant;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.web.bind.annotation.*;

/**
 * A service provider's own Yemen ID records in the client portal: its consents, authenticators
 * and confirmations, never another provider's. Citizen ids are left out (see {@link CidRelations}).
 */
@RestController
@RequestMapping("/portal-api/cid")
@RequiredArgsConstructor
public class CidPortalController {

    private final CidRelationsService relations;

    @GetMapping("/counts")
    public CidRelations.ProviderCounts counts() {
        return relations.counts(CurrentTenant.id());
    }

    @GetMapping("/consents")
    public Page<CidRelations.ConsentRow> consents(@RequestParam(required = false) ConsentStatus status,
                                                  @RequestParam(defaultValue = "0") int page,
                                                  @RequestParam(defaultValue = "25") int size) {
        return relations.consents(CurrentTenant.id(), null, status, PageRequest.of(page, Math.min(size, 100)))
                .map(CidRelations.ConsentRow::forProvider);
    }

    @GetMapping("/authenticators")
    public Page<CidRelations.AuthenticatorRow> authenticators(@RequestParam(required = false) BindingStatus status,
                                                              @RequestParam(defaultValue = "0") int page,
                                                              @RequestParam(defaultValue = "25") int size) {
        return relations.authenticators(CurrentTenant.id(), null, status, PageRequest.of(page, Math.min(size, 100)))
                .map(CidRelations.AuthenticatorRow::forProvider);
    }

    @GetMapping("/challenges")
    public Page<CidRelations.ChallengeRow> challenges(@RequestParam(required = false) ChallengeStatus status,
                                                      @RequestParam(defaultValue = "0") int page,
                                                      @RequestParam(defaultValue = "25") int size) {
        return relations.challenges(CurrentTenant.id(), null, status, PageRequest.of(page, Math.min(size, 100)))
                .map(CidRelations.ChallengeRow::forProvider);
    }
}
