package com.middleware.platform.citizenid.repo;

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
}
