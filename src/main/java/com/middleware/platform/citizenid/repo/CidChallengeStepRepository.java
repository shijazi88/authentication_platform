package com.middleware.platform.citizenid.repo;

import com.middleware.platform.citizenid.domain.CidChallengeStep;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface CidChallengeStepRepository extends JpaRepository<CidChallengeStep, UUID> {

    List<CidChallengeStep> findByChallengeIdOrderByStepOrder(UUID challengeId);
}
