package com.middleware.platform.citizenid.service;

import com.middleware.platform.citizenid.repo.CidAppNonceRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

/**
 * Replay protection for device-signed app requests (spec §6): each nonce is
 * accepted once while it is remembered. The window is longer than the ±60 s
 * timestamp tolerance, so a replayed request is caught either way.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AppNonceService {

    static final Duration TTL = Duration.ofMinutes(5);
    private static final int MAX_NONCE_LENGTH = 64;

    private final CidAppNonceRepository nonces;

    /** True the first time a nonce is seen, false on a replay or a malformed nonce. */
    @Transactional
    public boolean consume(String nonce, UUID deviceId) {
        if (nonce == null || nonce.isBlank() || nonce.length() > MAX_NONCE_LENGTH) {
            return false;
        }
        return nonces.insertIfAbsent(nonce, deviceId.toString(), Instant.now().plus(TTL)) == 1;
    }

    @Scheduled(fixedDelayString = "PT5M", initialDelayString = "PT1M")
    @Transactional
    public int purgeExpired() {
        int removed = nonces.deleteExpired(Instant.now());
        if (removed > 0) log.debug("Purged {} expired CID app nonces", removed);
        return removed;
    }
}
