package com.middleware.platform.citizenid.repo;

import com.middleware.platform.citizenid.domain.CidEnrollment;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.UUID;

public interface CidEnrollmentRepository extends JpaRepository<CidEnrollment, UUID> {

    /** MOI fingerprint calls made for this citizen by enrollments started since {@code since}. */
    @Query("select coalesce(sum(e.fingerprintAttempts), 0) from CidEnrollment e "
            + "where e.citizenId = :citizenId and e.createdAt >= :since")
    long sumFingerprintAttemptsSince(@Param("citizenId") UUID citizenId, @Param("since") Instant since);
}
