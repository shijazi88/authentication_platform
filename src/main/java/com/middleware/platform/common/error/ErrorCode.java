package com.middleware.platform.common.error;

import org.springframework.http.HttpStatus;

public enum ErrorCode {
    // 4xx
    BAD_REQUEST(1001, HttpStatus.BAD_REQUEST, "Bad request"),
    VALIDATION_FAILED(1002, HttpStatus.BAD_REQUEST, "Validation failed"),
    // Fingerprint image refused by the platform before any charge or provider call (ICD §4.2.3).
    // 1003: poor capture → the operator re-captures. 1004: wrong container/encoding → the bank's integration must change.
    IMAGE_QUALITY_REJECTED(1003, HttpStatus.BAD_REQUEST, "Fingerprint image quality is not good. Please re-capture the fingerprint."),
    IMAGE_FORMAT_REJECTED(1004, HttpStatus.BAD_REQUEST, "Fingerprint image format is not accepted. Please check the image requirements in the integration guide."),
    UNAUTHENTICATED(1101, HttpStatus.UNAUTHORIZED, "Authentication required"),
    INVALID_CREDENTIALS(1102, HttpStatus.UNAUTHORIZED, "Invalid credentials"),
    FORBIDDEN(1201, HttpStatus.FORBIDDEN, "Access denied"),
    ENTITLEMENT_DENIED(1202, HttpStatus.FORBIDDEN, "Subscription does not entitle this operation"),
    PIN_UNLOCK_REQUIRED(1203, HttpStatus.LOCKED, "PIN unlock required"),
    INVALID_PIN(1204, HttpStatus.UNAUTHORIZED, "Invalid PIN"),
    /** The capture device (deviceId) is not registered for this client and the device policy is REGISTERED_ONLY. */
    DEVICE_NOT_ALLOWED(1205, HttpStatus.FORBIDDEN, "The fingerprint capture device is not registered for this client"),
    NOT_FOUND(1301, HttpStatus.NOT_FOUND, "Resource not found"),
    /** Legacy (2026-07-29 … 2026-09-27). No longer raised: per ICD §5 a non-match is a 200 with verdict NO_MATCH. Kept for stored transactions. */
    BIOMETRIC_NO_MATCH(1302, HttpStatus.UNPROCESSABLE_ENTITY, "Fingerprint did not match the national ID"),
    CONFLICT(1401, HttpStatus.CONFLICT, "Resource conflict"),
    QUOTA_EXCEEDED(1402, HttpStatus.TOO_MANY_REQUESTS, "Quota exceeded"),
    INSUFFICIENT_FUNDS(1403, HttpStatus.PAYMENT_REQUIRED, "Insufficient wallet balance"),
    // Yemen ID citizen app (docs/YEMEN_ID_DEVELOPER_SPEC.md §11).
    CITIZEN_NOT_ENROLLED(1501, HttpStatus.NOT_FOUND, "No active Yemen ID for this national number"),
    CITIZEN_SUSPENDED(1502, HttpStatus.LOCKED, "This Yemen ID is suspended"),
    CONSENT_ALREADY_PENDING(1503, HttpStatus.CONFLICT, "A consent request for this customer is already pending"),
    NO_ACTIVE_BINDING(1504, HttpStatus.CONFLICT, "The customer has no active Yemen ID authenticator for this service provider"),
    OTP_INVALID(1505, HttpStatus.UNPROCESSABLE_ENTITY, "The code is not valid"),
    OTP_LOCKED(1506, HttpStatus.LOCKED, "Too many wrong codes. Please try again later."),
    CHALLENGE_EXPIRED(1507, HttpStatus.GONE, "The confirmation request has expired"),
    BINDING_TOKEN_EXPIRED(1508, HttpStatus.GONE, "The QR code has expired or was already used"),
    ENROLLMENT_ATTEMPTS_EXCEEDED(1509, HttpStatus.TOO_MANY_REQUESTS, "Too many fingerprint attempts. Please try again tomorrow or contact support."),
    ENROLLMENT_EXPIRED(1510, HttpStatus.GONE, "The enrollment has expired. Please start again."),
    /** Recorded on the consent's transaction when the citizen declines; the provider is not charged. */
    CONSENT_DECLINED(1511, HttpStatus.CONFLICT, "The customer declined the request"),
    /** Recorded on the refunded steps of a confirmation request ended by the platform. */
    CHALLENGE_CANCELLED(1512, HttpStatus.CONFLICT, "The confirmation request was cancelled"),
    /** A confirmation request needs the customer's approved consent for this provider first. */
    CONSENT_REQUIRED(1513, HttpStatus.CONFLICT, "The customer has not approved this service provider yet. Ask for their consent first."),
    /** The server only takes demo fingerprints for now ({@code platform.cid.real-fingerprints=false}). */
    REAL_FINGERPRINTS_OFF(1514, HttpStatus.UNPROCESSABLE_ENTITY, "Fingerprint scanning is not available yet. Please use the demo options."),

    // 5xx
    INTERNAL_ERROR(2001, HttpStatus.INTERNAL_SERVER_ERROR, "Internal server error"),
    // Connector failures (2101–2103) all answer 503, never 502/504: Cloudflare
    // replaces an origin 502/504 with its own "error code: 502" page, so the
    // bank would never see errorCode/message. 503 is passed through untouched.
    CONNECTOR_ERROR(2101, HttpStatus.SERVICE_UNAVAILABLE, "Backend connector error"),
    CONNECTOR_TIMEOUT(2102, HttpStatus.SERVICE_UNAVAILABLE, "Backend connector timed out"),
    CONNECTOR_UNAVAILABLE(2103, HttpStatus.SERVICE_UNAVAILABLE, "Backend connector unavailable"),
    /** Yemen ID app: the push provider could not deliver a consent or challenge. Never billed. */
    PUSH_UNAVAILABLE(2104, HttpStatus.SERVICE_UNAVAILABLE, "The request could not be sent to the customer's phone. Please try again.");

    private final int code;
    private final HttpStatus status;
    private final String defaultMessage;

    ErrorCode(int code, HttpStatus status, String defaultMessage) {
        this.code = code;
        this.status = status;
        this.defaultMessage = defaultMessage;
    }

    public int code() { return code; }
    public HttpStatus status() { return status; }
    public String defaultMessage() { return defaultMessage; }

    /** The enum for a numeric code (as stored on transactions), or null if unknown. */
    public static ErrorCode fromCode(Integer code) {
        if (code == null) return null;
        for (ErrorCode ec : values()) {
            if (ec.code == code) return ec;
        }
        return null;
    }
}
