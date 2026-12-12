package com.middleware.platform.citizenid.repo;

import com.middleware.platform.citizenid.domain.CidFingerprintCheck;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.UUID;

public interface CidFingerprintCheckRepository extends JpaRepository<CidFingerprintCheck, UUID> {

    @Query(value = "select c from CidFingerprintCheck c where (:flow is null or c.flow = :flow) "
            + "and (:outcome is null or c.outcome = :outcome) and (:citizenId is null or c.citizenId = :citizenId) "
            + "and (:flowId is null or c.flowId = :flowId) and (:providerId is null or c.providerId = :providerId) "
            + "order by c.createdAt desc",
            countQuery = "select count(c) from CidFingerprintCheck c where (:flow is null or c.flow = :flow) "
            + "and (:outcome is null or c.outcome = :outcome) and (:citizenId is null or c.citizenId = :citizenId) "
            + "and (:flowId is null or c.flowId = :flowId) and (:providerId is null or c.providerId = :providerId)")
    Page<CidFingerprintCheck> search(@Param("flow") String flow, @Param("outcome") String outcome,
                                     @Param("citizenId") UUID citizenId, @Param("flowId") UUID flowId,
                                     @Param("providerId") UUID providerId, Pageable page);
}
