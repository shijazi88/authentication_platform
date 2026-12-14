package com.middleware.platform.citizenid.repo;

import com.middleware.platform.citizenid.domain.CidCitizen;
import com.middleware.platform.citizenid.domain.CitizenStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface CidCitizenRepository extends JpaRepository<CidCitizen, UUID> {

    Optional<CidCitizen> findByNationalNumberHash(String nationalNumberHash);

    Page<CidCitizen> findByStatus(CitizenStatus status, Pageable pageable);

    long countByStatus(CitizenStatus status);

    /**
     * PENDING citizens that never enrolled and whose enrollments have been idle since {@code before}:
     * nothing under review and nothing that only an enrolled citizen can have (device, consent,
     * authenticator, confirmation). Oldest first.
     */
    @Query(value = """
            select c.id from cid_citizens c
            where c.status = 'PENDING' and c.enrolled_at is null and c.created_at < :before
              and not exists (select 1 from cid_enrollments e where e.citizen_id = c.id
                              and (e.updated_at >= :before or e.status = 'REVIEW'))
              and not exists (select 1 from cid_devices d where d.citizen_id = c.id)
              and not exists (select 1 from cid_consents k where k.citizen_id = c.id)
              and not exists (select 1 from cid_otp_bindings b where b.citizen_id = c.id)
              and not exists (select 1 from cid_challenges h where h.citizen_id = c.id)
            order by c.created_at
            limit :max""", nativeQuery = true)
    List<String> findAbandonedPendingIds(@Param("before") Instant before, @Param("max") int max);
}
