package com.middleware.platform.citizenid.notify;

import com.middleware.platform.citizenid.domain.CidDevice;

import java.util.UUID;

/**
 * Sends a push to a citizen's phone (FCM, APNs, HMS). The payload carries no
 * PII — only a type and an id; the app fetches the details over the signed
 * API (spec §6).
 */
public interface PushSender {

    void send(CidDevice device, String type, UUID id);
}
