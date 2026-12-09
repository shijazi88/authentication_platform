package com.middleware.platform.citizenid.repo;

import com.middleware.platform.citizenid.domain.CidDocument;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface CidDocumentRepository extends JpaRepository<CidDocument, UUID> {

    List<CidDocument> findByCitizenIdOrderByCreatedAtDesc(UUID citizenId);
}
