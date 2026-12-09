package com.middleware.platform.citizenid.repo;

import java.util.Collection;
import org.springframework.data.repository.query.Param;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Page;
import com.middleware.platform.citizenid.domain.CidConsent;
import com.middleware.platform.citizenid.domain.ConsentStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface CidConsentRepository extends JpaRepository<CidConsent, UUID> {

    Optional<CidConsent> findByIdAndTenantId(UUID id, UUID tenantId);

    Optional<CidConsent> findByIdAndCitizenId(UUID id, UUID citizenId);

    boolean existsByTenantIdAndCitizenIdAndStatusAndExpiresAtAfter(UUID tenantId, UUID citizenId,
                                                                    ConsentStatus status, Instant now);

    List<CidConsent> findByCitizenIdAndStatusAndExpiresAtAfterOrderByCreatedAtDesc(UUID citizenId,
                                                                                   ConsentStatus status, Instant now);

    List<CidConsent> findByStatusAndExpiresAtBefore(ConsentStatus status, Instant now);

    List<CidConsent> findByCitizenIdAndStatus(UUID citizenId, ConsentStatus status);

    boolean existsByTenantIdAndCitizenIdAndStatusAndDecidedAtGreaterThanEqual(UUID tenantId, UUID citizenId,
                                                                              ConsentStatus status, Instant since);

    List<CidConsent> findByIdentityEncIsNotNullAndDecidedAtBefore(Instant cutoff);

    /** All filters optional; newest first. */
    @Query(value = "select c from CidConsent c where (:tenantId is null or c.tenantId = :tenantId) "
            + "and (:citizenId is null or c.citizenId = :citizenId) and (:status is null or c.status = :status) "
            + "order by c.createdAt desc",
            countQuery = "select count(c) from CidConsent c where (:tenantId is null or c.tenantId = :tenantId) "
            + "and (:citizenId is null or c.citizenId = :citizenId) and (:status is null or c.status = :status)")
    Page<CidConsent> search(@Param("tenantId") UUID tenantId, @Param("citizenId") UUID citizenId,
                            @Param("status") ConsentStatus status, Pageable page);

    long countByTenantIdAndStatusIn(UUID tenantId, Collection<ConsentStatus> statuses);
}
