package com.middleware.platform.citizenid.security;

import java.util.UUID;

/** The citizen and device behind a verified, device-signed app request. */
public record CidPrincipal(UUID citizenId, UUID deviceId) {}
