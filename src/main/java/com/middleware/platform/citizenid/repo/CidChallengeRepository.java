package com.middleware.platform.citizenid.repo;

import com.middleware.platform.citizenid.domain.ChallengeStatus;
import com.middleware.platform.citizenid.domain.CidChallenge;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface CidChallengeRepository extends JpaRepository<CidChallenge, UUID> {

    Optional<CidChallenge> findByIdAndTenantId(UUID id, UUID tenantId);

    Optional<CidChallenge> findByIdAndCitizenId(UUID id, UUID citizenId);

    List<CidChallenge> findByCitizenIdAndStatusAndExpiresAtAfterOrderByCreatedAtDesc(UUID citizenId,
                                                                                     ChallengeStatus status, Instant now);

    List<CidChallenge> findByStatusAndExpiresAtBefore(ChallengeStatus status, Instant now);

    List<CidChallenge> findByCitizenIdAndStatus(UUID citizenId, ChallengeStatus status);
}
