package com.middleware.platform.citizenid.repo;

import com.middleware.platform.citizenid.domain.CidDevice;
import com.middleware.platform.citizenid.domain.DeviceStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface CidDeviceRepository extends JpaRepository<CidDevice, UUID> {

    Optional<CidDevice> findByCitizenIdAndStatus(UUID citizenId, DeviceStatus status);

    List<CidDevice> findByCitizenIdOrderByBoundAtDesc(UUID citizenId);
}
