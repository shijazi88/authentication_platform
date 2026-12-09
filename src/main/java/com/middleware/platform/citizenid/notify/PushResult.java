package com.middleware.platform.citizenid.notify;

/** A gateway's answer. {@code INVALID_TOKEN} clears the device's token; {@code RETRY} is tried again later. */
public record PushResult(Outcome outcome, String providerMessageId, String error) {

    public enum Outcome { SENT, RETRY, INVALID_TOKEN, FAILED }

    static PushResult sent(String providerMessageId) {
        return new PushResult(Outcome.SENT, providerMessageId, null);
    }

    static PushResult retry(String error) {
        return new PushResult(Outcome.RETRY, null, error);
    }

    static PushResult invalidToken(String error) {
        return new PushResult(Outcome.INVALID_TOKEN, null, error);
    }

    static PushResult failed(String error) {
        return new PushResult(Outcome.FAILED, null, error);
    }
}
