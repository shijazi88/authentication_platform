package com.middleware.platform.citizenid.repo;

import com.middleware.platform.citizenid.domain.CidEnrollment;
import com.middleware.platform.citizenid.domain.EnrollmentStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

public interface CidEnrollmentRepository extends JpaRepository<CidEnrollment, UUID> {

    /** MOI fingerprint calls made for this citizen by enrollments started since {@code since}. */
    @Query("select coalesce(sum(e.fingerprintAttempts), 0) from CidEnrollment e "
            + "where e.citizenId = :citizenId and e.createdAt >= :since")
    long sumFingerprintAttemptsSince(@Param("citizenId") UUID citizenId, @Param("since") Instant since);

    Page<CidEnrollment> findByStatus(EnrollmentStatus status, Pageable pageable);

    List<CidEnrollment> findTop20ByCitizenIdOrderByCreatedAtDesc(UUID citizenId);

    long countByStatus(EnrollmentStatus status);

    List<CidEnrollment> findByCitizenId(UUID citizenId);

    List<CidEnrollment> findByCitizenIdAndStatusIn(UUID citizenId, Collection<EnrollmentStatus> statuses);
}
