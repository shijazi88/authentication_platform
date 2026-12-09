package com.middleware.platform.citizenid.repo;

import com.middleware.platform.citizenid.domain.AppKeyStatus;
import com.middleware.platform.citizenid.domain.CidAppKey;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface CidAppKeyRepository extends JpaRepository<CidAppKey, String> {

    Optional<CidAppKey> findFirstByStatusOrderByCreatedAtDesc(AppKeyStatus status);
}
