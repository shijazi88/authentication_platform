package com.middleware.platform.citizenid.repo;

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
}
