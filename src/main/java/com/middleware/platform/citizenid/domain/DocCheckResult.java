package com.middleware.platform.citizenid.domain;

/** Outcome of a document or enrollment check; {@code REVIEW} goes to the admin queue. */
public enum DocCheckResult {
    PASS, FAIL, REVIEW
}
