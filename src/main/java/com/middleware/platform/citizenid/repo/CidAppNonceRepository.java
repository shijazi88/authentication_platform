package com.middleware.platform.citizenid.repo;

import com.middleware.platform.citizenid.domain.CidAppNonce;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;

public interface CidAppNonceRepository extends JpaRepository<CidAppNonce, String> {

    /** Records the nonce if it is new. Returns 1 when recorded, 0 when it was already used. */
    @Modifying
    @Query(value = "insert ignore into cid_app_nonces (nonce, device_id, expires_at) "
            + "values (:nonce, :deviceId, :expiresAt)", nativeQuery = true)
    int insertIfAbsent(@Param("nonce") String nonce,
                       @Param("deviceId") String deviceId,
                       @Param("expiresAt") Instant expiresAt);

    @Modifying
    @Query("delete from CidAppNonce n where n.expiresAt < :now")
    int deleteExpired(@Param("now") Instant now);
}
