package com.middleware.platform.citizenid.notify;

import com.middleware.platform.citizenid.config.CidPushProperties;
import com.middleware.platform.citizenid.domain.CidDevice;
import com.middleware.platform.citizenid.domain.CidPushMessage;
import com.middleware.platform.citizenid.domain.PushStatus;
import com.middleware.platform.citizenid.repo.CidPushMessageRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.Instant;
import java.util.UUID;

/**
 * The {@link PushSender} the services call. Records the push in the caller's
 * transaction and sends it only after that transaction commits, so the app
 * never fetches a request that is not saved yet, and a rolled-back request
 * sends nothing. A push never fails the caller: the app also sees every
 * request in {@code GET /app/v1/inbox}.
 */
@Component
@RequiredArgsConstructor
public class PushOutbox implements PushSender {

    private final CidPushMessageRepository messages;
    private final PushDispatcher dispatcher;
    private final CidPushProperties props;

    @Override
    public void send(CidDevice device, String type, UUID id) {
        Instant now = Instant.now();
        int ttl = PushContent.NOTICES.contains(type) ? props.noticeTtlSecondsOrDefault() : props.requestTtlSecondsOrDefault();
        CidPushMessage message = messages.save(CidPushMessage.builder()
                .citizenId(device.getCitizenId())
                .deviceId(device.getId())
                .type(type)
                .refId(id)
                .status(PushStatus.PENDING)
                .nextAttemptAt(now)
                .expiresAt(now.plusSeconds(ttl))
                .createdAt(now)
                .updatedAt(now)
                .build());
        UUID messageId = message.getId();
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    dispatcher.submit(messageId);
                }
            });
        } else {
            dispatcher.submit(messageId);
        }
    }
}
