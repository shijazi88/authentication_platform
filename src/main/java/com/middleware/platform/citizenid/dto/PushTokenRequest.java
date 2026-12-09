package com.middleware.platform.citizenid.dto;

import com.middleware.platform.citizenid.domain.PushProvider;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record PushTokenRequest(@NotNull PushProvider pushProvider, @NotBlank @Size(max = 1024) String pushToken) {}
