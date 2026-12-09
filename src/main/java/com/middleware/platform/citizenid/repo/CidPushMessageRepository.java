package com.middleware.platform.citizenid.repo;

import com.middleware.platform.citizenid.domain.CidPushMessage;
import com.middleware.platform.citizenid.domain.PushStatus;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public interface CidPushMessageRepository extends JpaRepository<CidPushMessage, UUID> {

    /** PENDING → SENDING for exactly one sender; 0 when someone else has it or it is done. */
    @Transactional
    @Modifying(clearAutomatically = true)
    @Query("update CidPushMessage m set m.status = com.middleware.platform.citizenid.domain.PushStatus.SENDING, "
            + "m.updatedAt = :now where m.id = :id "
            + "and m.status = com.middleware.platform.citizenid.domain.PushStatus.PENDING")
    int claim(@Param("id") UUID id, @Param("now") Instant now);

    /** Sends interrupted by a restart go back to PENDING. */
    @Transactional
    @Modifying
    @Query("update CidPushMessage m set m.status = com.middleware.platform.citizenid.domain.PushStatus.PENDING, "
            + "m.nextAttemptAt = :now, m.updatedAt = :now "
            + "where m.status = com.middleware.platform.citizenid.domain.PushStatus.SENDING and m.updatedAt < :before")
    int releaseStuck(@Param("before") Instant before, @Param("now") Instant now);

    List<CidPushMessage> findByStatusAndNextAttemptAtLessThanEqualOrderByNextAttemptAt(PushStatus status, Instant now,
                                                                                       Pageable page);

    List<CidPushMessage> findTop20ByCitizenIdOrderByCreatedAtDesc(UUID citizenId);

    List<CidPushMessage> findByDeviceIdOrderByCreatedAtDesc(UUID deviceId);

    @Transactional
    @Modifying
    @Query("delete from CidPushMessage m where m.createdAt < :before")
    int deleteCreatedBefore(@Param("before") Instant before);
}
