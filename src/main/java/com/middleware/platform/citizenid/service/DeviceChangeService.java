package com.middleware.platform.citizenid.service;

import com.middleware.platform.citizenid.domain.*;
import com.middleware.platform.citizenid.dto.ClaimBindingResponse;
import com.middleware.platform.citizenid.notify.PushSender;
import com.middleware.platform.citizenid.repo.CidConsentRepository;
import com.middleware.platform.citizenid.repo.CidOtpBindingRepository;
import com.middleware.platform.webhook.domain.WebhookEvents;
import com.middleware.platform.webhook.service.WebhookService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;

/**
 * Moving a Yemen ID to a new phone (spec §4.5). The citizen proves who they are
 * again through the enrollment steps (ID card + one fingerprint at MOI); this
 * service handles what changes around them:
 * <ul>
 *   <li>at start, the old phone is told a move has begun (it keeps working until the move completes);</li>
 *   <li>on completion, pending confirmation requests are cancelled and refunded, every
 *       authenticator gets a new secret on the new phone, each provider the citizen has a
 *       relationship with gets {@code citizen.device_changed}, and the old phone is told it
 *       was replaced.</li>
 * </ul>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class DeviceChangeService {

    /** Webhook and refund reason. */
    static final String REASON = "DEVICE_CHANGED";
    static final String PUSH_STARTED = "DEVICE_CHANGE_STARTED";
    static final String PUSH_REPLACED = "DEVICE_REPLACED";
    private static final Set<BindingStatus> USABLE =
            EnumSet.of(BindingStatus.CLAIMED, BindingStatus.ACTIVE, BindingStatus.LOCKED);

    private final CidConsentRepository consents;
    private final CidOtpBindingRepository bindings;
    private final ChallengeService challenges;
    private final OtpBindingService authenticators;
    private final WebhookService webhooks;
    private final PushSender push;

    /** A move to a new phone has started: warn the current phone, which carries no details. */
    public void started(CidDevice current, UUID enrollmentId) {
        push.send(current, PUSH_STARTED, enrollmentId);
    }

    /**
     * The new phone is bound and the old one is already {@code REPLACED}. Returns the
     * authenticators re-issued to the new phone (secrets encrypted to its key).
     */
    @Transactional
    public List<ClaimBindingResponse> completed(CidCitizen citizen, CidDevice newDevice, CidDevice oldDevice) {
        UUID citizenId = citizen.getId();
        int cancelled = challenges.cancelPending(citizenId, REASON);

        // Which provider holds which authenticator — read before the secrets change.
        Map<UUID, UUID> bindingByProvider = new HashMap<>();
        for (CidOtpBinding b : bindings.findByCitizenIdAndStatusIn(citizenId, USABLE)) {
            bindingByProvider.put(b.getTenantId(), b.getId());
        }
        List<ClaimBindingResponse> moved = authenticators.moveToDevice(citizenId, newDevice);

        Map<UUID, List<String>> consentsByProvider = new TreeMap<>();
        for (CidConsent c : consents.findByCitizenIdAndStatus(citizenId, ConsentStatus.APPROVED)) {
            consentsByProvider.computeIfAbsent(c.getTenantId(), k -> new ArrayList<>()).add(c.getId().toString());
        }
        bindingByProvider.keySet().forEach(p -> consentsByProvider.computeIfAbsent(p, k -> new ArrayList<>()));

        String changedAt = newDevice.getBoundAt().toString();
        consentsByProvider.forEach((provider, consentIds) -> {
            Map<String, Object> data = new LinkedHashMap<>();
            data.put("consentIds", consentIds);
            UUID bindingId = bindingByProvider.get(provider);
            data.put("bindingId", bindingId == null ? null : bindingId.toString());
            data.put("changedAt", changedAt);
            webhooks.publish(provider, WebhookEvents.CITIZEN_DEVICE_CHANGED, data);
        });

        if (oldDevice != null) {
            push.send(oldDevice, PUSH_REPLACED, oldDevice.getId());
        }
        log.info("Yemen ID moved to a new phone: citizen {} device {} → {}; {} requests cancelled, "
                        + "{} authenticators moved, {} providers notified", citizenId,
                oldDevice == null ? null : oldDevice.getId(), newDevice.getId(), cancelled, moved.size(),
                consentsByProvider.size());
        return moved;
    }
}
