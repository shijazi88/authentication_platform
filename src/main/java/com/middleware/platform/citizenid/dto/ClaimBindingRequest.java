package com.middleware.platform.citizenid.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** {@code token} is the {@code t} parameter of the scanned {@code yemenid://bind} QR. */
public record ClaimBindingRequest(@NotBlank @Size(max = 128) String token) {}
