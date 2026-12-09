package com.middleware.platform.citizenid.repo;

import com.middleware.platform.citizenid.domain.CidCitizen;
import com.middleware.platform.citizenid.domain.CitizenStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface CidCitizenRepository extends JpaRepository<CidCitizen, UUID> {

    Optional<CidCitizen> findByNationalNumberHash(String nationalNumberHash);

    Page<CidCitizen> findByStatus(CitizenStatus status, Pageable pageable);

    long countByStatus(CitizenStatus status);
}
