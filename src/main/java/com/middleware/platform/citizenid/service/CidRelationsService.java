package com.middleware.platform.citizenid.service;

import com.middleware.platform.citizenid.repo.CidFingerprintCheckRepository;

import com.middleware.platform.citizenid.domain.CidFingerprintCheck;

import com.middleware.platform.citizenid.crypto.EnvelopeEncryptor;
import com.middleware.platform.citizenid.domain.*;
import com.middleware.platform.citizenid.dto.CidRelations;
import com.middleware.platform.citizenid.repo.*;
import com.middleware.platform.iam.domain.Tenant;
import com.middleware.platform.iam.repo.TenantRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Consents, authenticators and confirmations between service providers and citizens — for
 * support (any provider, any citizen) and for each provider's own client-portal view.
 * Provider names and masked national numbers are resolved once per page.
 */
@Service
@RequiredArgsConstructor
public class CidRelationsService {

    private static final Set<ConsentStatus> CONSENT_DECLINED =
            EnumSet.of(ConsentStatus.REJECTED, ConsentStatus.EXPIRED, ConsentStatus.CANCELLED);
    private static final Set<BindingStatus> AUTHENTICATOR_USABLE =
            EnumSet.of(BindingStatus.CLAIMED, BindingStatus.ACTIVE, BindingStatus.LOCKED);
    private static final Set<ChallengeStatus> CHALLENGE_OTHER =
            EnumSet.of(ChallengeStatus.REJECTED, ChallengeStatus.FAILED, ChallengeStatus.EXPIRED, ChallengeStatus.CANCELLED);

    private final CidConsentRepository consents;
    private final CidOtpBindingRepository bindings;
    private final CidChallengeRepository challenges;
    private final CidChallengeStepRepository steps;
    private final CidCitizenRepository citizens;
    private final CidFingerprintCheckRepository fingerprintChecks;
    private final TenantRepository tenants;
    private final EnvelopeEncryptor encryptor;

    @Transactional(readOnly = true)
    public Page<CidRelations.ConsentRow> consents(UUID providerId, UUID citizenId, ConsentStatus status, Pageable page) {
        Page<CidConsent> rows = consents.search(providerId, citizenId, status, page);
        Lookup l = lookup(rows.getContent(), CidConsent::getTenantId, CidConsent::getCitizenId);
        return rows.map(c -> new CidRelations.ConsentRow(c.getId(), c.getTenantId(), l.code(c.getTenantId()),
                l.name(c.getTenantId()), c.getCitizenId(), l.masked(c.getCitizenId()), c.getPurpose().name(),
                c.getStatus().name(), c.getProviderReference(), c.getRejectReason(), c.getCreatedAt(), c.getDecidedAt()));
    }

    @Transactional(readOnly = true)
    public Page<CidRelations.AuthenticatorRow> authenticators(UUID providerId, UUID citizenId, BindingStatus status,
                                                              Pageable page) {
        Page<CidOtpBinding> rows = bindings.search(providerId, citizenId, status, page);
        Lookup l = lookup(rows.getContent(), CidOtpBinding::getTenantId, CidOtpBinding::getCitizenId);
        return rows.map(b -> new CidRelations.AuthenticatorRow(b.getId(), b.getTenantId(), l.code(b.getTenantId()),
                l.name(b.getTenantId()), b.getCitizenId(), l.masked(b.getCitizenId()), b.getConsentId(),
                b.getStatus().name(), b.getLastUsedStep() != null, b.getLockedUntil(), b.getCreatedAt(),
                b.getTokenClaimedAt()));
    }

    @Transactional(readOnly = true)
    public Page<CidRelations.ChallengeRow> challenges(UUID providerId, UUID citizenId, ChallengeStatus status,
                                                      Pageable page) {
        Page<CidChallenge> rows = challenges.search(providerId, citizenId, status, page);
        Lookup l = lookup(rows.getContent(), CidChallenge::getTenantId, CidChallenge::getCitizenId);
        return rows.map(c -> new CidRelations.ChallengeRow(c.getId(), c.getTenantId(), l.code(c.getTenantId()),
                l.name(c.getTenantId()), c.getCitizenId(), l.masked(c.getCitizenId()), c.getActionType().name(),
                c.getStatus().name(), c.getProviderReference(),
                steps.findByChallengeIdOrderByStepOrder(c.getId()).stream()
                        .map(s -> new CidRelations.Step(s.getMethod().name(), s.getStatus().name())).toList(),
                c.getCreatedAt(), c.getDecidedAt()));
    }

    @Transactional(readOnly = true)
    public CidRelations.ProviderCounts counts(UUID providerId) {
        return new CidRelations.ProviderCounts(
                consents.countByTenantIdAndStatusIn(providerId, EnumSet.of(ConsentStatus.APPROVED)),
                consents.countByTenantIdAndStatusIn(providerId, EnumSet.of(ConsentStatus.PENDING)),
                consents.countByTenantIdAndStatusIn(providerId, CONSENT_DECLINED),
                bindings.countByTenantIdAndStatusIn(providerId, AUTHENTICATOR_USABLE),
                challenges.countByTenantIdAndStatusIn(providerId, EnumSet.of(ChallengeStatus.APPROVED)),
                challenges.countByTenantIdAndStatusIn(providerId, EnumSet.of(ChallengeStatus.PENDING)),
                challenges.countByTenantIdAndStatusIn(providerId, CHALLENGE_OTHER));
    }

    /** Fingerprint checks for support, newest first; every filter is optional. */
    @Transactional(readOnly = true)
    public Page<CidRelations.FingerprintCheckRow> fingerprintChecks(String flow, String outcome, UUID citizenId,
                                                                    UUID flowId, UUID providerId, Pageable page) {
        Page<CidFingerprintCheck> rows = fingerprintChecks.search(blankToNull(flow), blankToNull(outcome),
                citizenId, flowId, providerId, page);
        Lookup l = lookup(rows.getContent(), CidFingerprintCheck::getProviderId, CidFingerprintCheck::getCitizenId);
        return rows.map(c -> new CidRelations.FingerprintCheckRow(c.getId(), c.getCreatedAt(), c.getFlow(),
                c.getFlowId(), c.getCitizenId(), l.masked(c.getCitizenId()), c.getProviderId(),
                l.code(c.getProviderId()), l.name(c.getProviderId()), c.getFingerPosition(), c.isDemo(),
                c.getImageFormat(), c.getImageWidth(), c.getImageHeight(), c.getImageBytes(), c.getPpi(),
                c.getWsqRatio(), c.getNfiq2(), c.getQualityStatus(), c.getQualityMessage(), c.getOutcome(),
                c.getErrorCode(), c.getErrorMessage(), c.getMoiRequestId(), c.getMoiDurationMs()));
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.trim().toUpperCase(java.util.Locale.ROOT);
    }

    // -------------------------------------------------------------- helpers

    private record Lookup(Map<UUID, Tenant> providers, Map<UUID, String> masks) {
        String code(UUID id) {
            Tenant t = id == null ? null : providers.get(id);
            return t == null ? null : t.getCode();
        }

        String name(UUID id) {
            Tenant t = id == null ? null : providers.get(id);
            return t == null ? null : t.getLegalName();
        }

        String masked(UUID citizenId) {
            return citizenId == null ? "" : masks.getOrDefault(citizenId, "");
        }
    }

    private <T> Lookup lookup(List<T> rows, Function<T, UUID> provider, Function<T, UUID> citizen) {
        Set<UUID> providerIds = rows.stream().map(provider).filter(java.util.Objects::nonNull).collect(Collectors.toSet());
        Set<UUID> citizenIds = rows.stream().map(citizen).filter(java.util.Objects::nonNull).collect(Collectors.toSet());
        Map<UUID, Tenant> providers = tenants.findAllById(providerIds).stream()
                .collect(Collectors.toMap(Tenant::getId, t -> t));
        Map<UUID, String> masks = new HashMap<>();
        for (CidCitizen c : citizens.findAllById(citizenIds)) {
            String number = encryptor.decrypt(c.getNationalNumberEnc(), EnrollmentService.NUMBER_CONTEXT);
            masks.put(c.getId(), number == null || number.length() < 4 ? "" : "XXXX-XXXX-" + number.substring(number.length() - 4));
        }
        return new Lookup(providers, masks);
    }
}
