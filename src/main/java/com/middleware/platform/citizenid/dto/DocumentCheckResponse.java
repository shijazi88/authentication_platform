package com.middleware.platform.citizenid.dto;

import java.util.List;

/**
 * @param result       PASS, FAIL or REVIEW
 * @param reasons      why it did not pass, e.g. NUMBER_MISMATCH, DOCUMENT_EXPIRED
 * @param status       the enrollment's status after this step
 * @param attemptsLeft document scans left in this enrollment
 */
public record DocumentCheckResponse(String result, List<String> reasons, String status, int attemptsLeft) {}
