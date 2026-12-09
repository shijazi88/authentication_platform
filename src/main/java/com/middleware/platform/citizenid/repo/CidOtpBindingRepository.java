package com.middleware.platform.citizenid.repo;

import org.springframework.data.repository.query.Param;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Page;
import com.middleware.platform.citizenid.domain.BindingStatus;
import com.middleware.platform.citizenid.domain.CidOtpBinding;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface CidOtpBindingRepository extends JpaRepository<CidOtpBinding, UUID> {

    Optional<CidOtpBinding> findByBindingTokenHash(String bindingTokenHash);

    Optional<CidOtpBinding> findByConsentId(UUID consentId);

    Optional<CidOtpBinding> findByIdAndTenantId(UUID id, UUID tenantId);

    Optional<CidOtpBinding> findFirstByTenantIdAndCitizenIdAndStatusInOrderByCreatedAtDesc(
            UUID tenantId, UUID citizenId, Collection<BindingStatus> statuses);

    List<CidOtpBinding> findByTenantIdAndCitizenIdAndStatusIn(UUID tenantId, UUID citizenId,
                                                              Collection<BindingStatus> statuses);

    List<CidOtpBinding> findByCitizenIdAndStatusIn(UUID citizenId, Collection<BindingStatus> statuses);

    /** All filters optional; newest first. */
    @Query(value = "select b from CidOtpBinding b where (:tenantId is null or b.tenantId = :tenantId) "
            + "and (:citizenId is null or b.citizenId = :citizenId) and (:status is null or b.status = :status) "
            + "order by b.createdAt desc",
            countQuery = "select count(b) from CidOtpBinding b where (:tenantId is null or b.tenantId = :tenantId) "
            + "and (:citizenId is null or b.citizenId = :citizenId) and (:status is null or b.status = :status)")
    Page<CidOtpBinding> search(@Param("tenantId") UUID tenantId, @Param("citizenId") UUID citizenId,
                               @Param("status") BindingStatus status, Pageable page);

    long countByTenantIdAndStatusIn(UUID tenantId, Collection<BindingStatus> statuses);
}
