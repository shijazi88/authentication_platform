package com.middleware.platform.citizenid.notify;

import com.middleware.platform.citizenid.domain.CidDevice;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.UUID;

/**
 * Stand-in until the FCM and APNs accounts exist (Phase 0): records what
 * would be sent. The app still sees every request through {@code GET /app/v1/inbox}.
 */
@Slf4j
@Component
public class LoggingPushSender implements PushSender {

    @Override
    public void send(CidDevice device, String type, UUID id) {
        log.info("Push not configured — would send {} {} to device {} via {}",
                type, id, device.getId(), device.getPushProvider());
    }
}
