package com.middleware.platform.citizenid.dto;

import java.util.UUID;

/** {@code result} is always VALID; a wrong code is an error (1505). */
public record OtpVerifyResponse(String result, UUID bindingId, String bindingStatus, UUID transactionId) {}
