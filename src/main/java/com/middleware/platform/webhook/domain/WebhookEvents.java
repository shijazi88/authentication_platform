package com.middleware.platform.webhook.domain;

import java.util.Set;

/** Event types sent to service providers (spec §5.4). */
public final class WebhookEvents {

    public static final String CONSENT_APPROVED = "consent.approved";
    public static final String CONSENT_REJECTED = "consent.rejected";
    public static final String CONSENT_EXPIRED = "consent.expired";
    public static final String CHALLENGE_APPROVED = "challenge.approved";
    public static final String CHALLENGE_REJECTED = "challenge.rejected";
    public static final String CHALLENGE_FAILED = "challenge.failed";
    public static final String CHALLENGE_EXPIRED = "challenge.expired";
    /** Ended by the platform — e.g. the citizen moved to a new phone while it was pending. */
    public static final String CHALLENGE_CANCELLED = "challenge.cancelled";
    public static final String OTP_BINDING_ACTIVATED = "otp_binding.activated";
    public static final String OTP_BINDING_LOCKED = "otp_binding.locked";
    public static final String OTP_BINDING_REVOKED = "otp_binding.revoked";
    /** The citizen moved Yemen ID to a new phone; sent to each provider they have a relationship with. */
    public static final String CITIZEN_DEVICE_CHANGED = "citizen.device_changed";
    /** Sent on request from the portal to check an endpoint. */
    public static final String TEST = "webhook.test";

    public static final Set<String> ALL = Set.of(CONSENT_APPROVED, CONSENT_REJECTED, CONSENT_EXPIRED,
            CHALLENGE_APPROVED, CHALLENGE_REJECTED, CHALLENGE_FAILED, CHALLENGE_EXPIRED, CHALLENGE_CANCELLED,
            OTP_BINDING_ACTIVATED, OTP_BINDING_LOCKED, OTP_BINDING_REVOKED, CITIZEN_DEVICE_CHANGED, TEST);

    private WebhookEvents() {}
}
