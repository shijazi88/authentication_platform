package com.middleware.platform.webhook.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.util.List;

/** {@code events}: types to receive; empty or missing = all. */
public record CreateWebhookRequest(@NotBlank @Size(max = 512) String url, List<String> events) {}
