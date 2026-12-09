package com.middleware.platform.citizenid.notify;

import com.middleware.platform.citizenid.config.CidPushProperties;
import com.middleware.platform.citizenid.crypto.EnvelopeEncryptor;
import com.middleware.platform.citizenid.domain.CidDevice;
import com.middleware.platform.citizenid.domain.CidPushMessage;
import com.middleware.platform.citizenid.domain.PushProvider;
import com.middleware.platform.citizenid.domain.PushStatus;
import com.middleware.platform.citizenid.repo.CidDeviceRepository;
import com.middleware.platform.citizenid.repo.CidPushMessageRepository;
import jakarta.annotation.PreDestroy;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Sends push rows (spec §6.3) on a small thread pool, never inside a database
 * transaction: right after the request's transaction commits, and again from a
 * sweeper for retries and for sends a restart interrupted. A row is claimed
 * (PENDING → SENDING) before sending, so two senders never send it twice.
 */
@Slf4j
@Component
public class PushDispatcher {

    /** Same context as {@code EnrollmentService.PUSH_TOKEN_CONTEXT}. */
    static final String PUSH_TOKEN_CONTEXT = "cid_devices.push_token";
    private static final Duration STUCK_AFTER = Duration.ofMinutes(1);
    private static final int BATCH = 50;

    private final CidPushMessageRepository messages;
    private final CidDeviceRepository devices;
    private final EnvelopeEncryptor encryptor;
    private final CidPushProperties props;
    private final Map<PushProvider, PushGateway> gateways = new EnumMap<>(PushProvider.class);
    private final ExecutorService pool;

    public PushDispatcher(CidPushMessageRepository messages, CidDeviceRepository devices, EnvelopeEncryptor encryptor,
                          CidPushProperties props, List<PushGateway> gateways) {
        this.messages = messages;
        this.devices = devices;
        this.encryptor = encryptor;
        this.props = props;
        gateways.forEach(g -> this.gateways.put(g.provider(), g));
        AtomicInteger n = new AtomicInteger();
        // A full queue drops the task, not the push: the row stays PENDING for the sweeper.
        this.pool = new ThreadPoolExecutor(2, 8, 60, TimeUnit.SECONDS, new ArrayBlockingQueue<>(1_000), r -> {
            Thread t = new Thread(r, "cid-push-" + n.incrementAndGet());
            t.setDaemon(true);
            return t;
        }, new ThreadPoolExecutor.DiscardPolicy());
    }

    /** Queues a send; safe to call from any thread. */
    public void submit(UUID messageId) {
        pool.execute(() -> {
            try {
                dispatch(messageId);
            } catch (RuntimeException ex) {
                log.error("Push {} could not be processed; the sweeper will retry", messageId, ex);
            }
        });
    }

    @Scheduled(fixedDelayString = "${platform.cid.push.sweep-interval:PT10S}",
            initialDelayString = "${platform.cid.push.sweep-initial-delay:PT20S}")
    public int sweep() {
        Instant now = Instant.now();
        messages.releaseStuck(now.minus(STUCK_AFTER), now);
        List<CidPushMessage> due = messages.findByStatusAndNextAttemptAtLessThanEqualOrderByNextAttemptAt(
                PushStatus.PENDING, now, PageRequest.of(0, BATCH));
        due.forEach(m -> submit(m.getId()));
        return due.size();
    }

    /** Push records are support data: kept for {@code retention-days}, then deleted. */
    @Scheduled(cron = "${platform.cid.push.purge-cron:0 40 3 * * *}")
    public int purge() {
        return messages.deleteCreatedBefore(Instant.now().minus(Duration.ofDays(props.retentionDaysOrDefault())));
    }

    /** Sends one row if it is still PENDING. Not transactional on purpose: the push call is network I/O. */
    void dispatch(UUID messageId) {
        Instant now = Instant.now();
        if (messages.claim(messageId, now) == 0) return;
        CidPushMessage m = messages.findById(messageId).orElseThrow();

        if (m.getExpiresAt().isBefore(now)) {
            finish(m, PushStatus.EXPIRED, "Not sent before it expired");
            return;
        }
        CidDevice device = devices.findById(m.getDeviceId()).orElse(null);
        String token = device == null ? null : encryptor.decrypt(device.getPushTokenEnc(), PUSH_TOKEN_CONTEXT);
        if (device == null || token == null || device.getPushProvider() == null) {
            finish(m, PushStatus.SKIPPED, "The device has no push token");
            return;
        }
        m.setProvider(device.getPushProvider());
        PushGateway gateway = gateways.get(device.getPushProvider());
        if (gateway == null || !gateway.configured()) {
            log.info("Push not configured — {} {} to device {} via {} recorded as skipped",
                    m.getType(), m.getRefId(), m.getDeviceId(), device.getPushProvider());
            finish(m, PushStatus.SKIPPED, device.getPushProvider() + " push is not configured");
            return;
        }

        m.setAttempts(m.getAttempts() + 1);
        PushResult result;
        try {
            result = gateway.send(new PushRequest(m.getId(), m.getType(), m.getRefId(), token, m.getExpiresAt()));
        } catch (RuntimeException ex) {
            result = PushResult.retry(ex.getClass().getSimpleName());
        }
        switch (result.outcome()) {
            case SENT -> {
                m.setProviderMessageId(trim(result.providerMessageId(), 200));
                m.setSentAt(Instant.now());
                finish(m, PushStatus.SENT, null);
            }
            case INVALID_TOKEN -> {
                clearToken(device.getId(), token);
                finish(m, PushStatus.FAILED, result.error());
            }
            case FAILED -> finish(m, PushStatus.FAILED, result.error());
            case RETRY -> {
                List<Duration> delays = props.retryDelaysOrDefault();
                if (m.getAttempts() > delays.size()) {
                    log.warn("Push {} to device {} failed after {} attempts: {}",
                            m.getType(), m.getDeviceId(), m.getAttempts(), result.error());
                    finish(m, PushStatus.FAILED, result.error());
                } else {
                    m.setNextAttemptAt(Instant.now().plus(delays.get(m.getAttempts() - 1)));
                    finish(m, PushStatus.PENDING, result.error());
                }
            }
        }
    }

    /** The push service says the token is dead: forget it, unless the app has sent a new one meanwhile. */
    private void clearToken(UUID deviceId, String deadToken) {
        devices.findById(deviceId).ifPresent(d -> {
            if (deadToken.equals(encryptor.decrypt(d.getPushTokenEnc(), PUSH_TOKEN_CONTEXT))) {
                d.setPushTokenEnc(null);
                devices.save(d);
                log.info("Push token of device {} is no longer valid; cleared until the app sends a new one", deviceId);
            }
        });
    }

    private void finish(CidPushMessage m, PushStatus status, String error) {
        m.setStatus(status);
        m.setLastError(trim(error, 500));
        if (status != PushStatus.PENDING) m.setNextAttemptAt(null);
        m.setUpdatedAt(Instant.now());
        messages.save(m);
    }

    private static String trim(String s, int max) {
        return s == null || s.length() <= max ? s : s.substring(0, max);
    }

    @PreDestroy
    void shutdown() {
        pool.shutdown();
    }
}
