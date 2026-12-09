package com.middleware.platform.citizenid.repo;

import java.util.Collection;
import org.springframework.data.repository.query.Param;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Page;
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

    /** All filters optional; newest first. */
    @Query(value = "select c from CidChallenge c where (:tenantId is null or c.tenantId = :tenantId) "
            + "and (:citizenId is null or c.citizenId = :citizenId) and (:status is null or c.status = :status) "
            + "order by c.createdAt desc",
            countQuery = "select count(c) from CidChallenge c where (:tenantId is null or c.tenantId = :tenantId) "
            + "and (:citizenId is null or c.citizenId = :citizenId) and (:status is null or c.status = :status)")
    Page<CidChallenge> search(@Param("tenantId") UUID tenantId, @Param("citizenId") UUID citizenId,
                              @Param("status") ChallengeStatus status, Pageable page);

    long countByTenantIdAndStatusIn(UUID tenantId, Collection<ChallengeStatus> statuses);
}
