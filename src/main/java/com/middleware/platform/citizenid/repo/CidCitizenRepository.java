package com.middleware.platform.citizenid.repo;

import com.middleware.platform.citizenid.domain.CidCitizen;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface CidCitizenRepository extends JpaRepository<CidCitizen, UUID> {

    Optional<CidCitizen> findByNationalNumberHash(String nationalNumberHash);
}
