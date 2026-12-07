package ai.truthlens.repository;

import ai.truthlens.entity.*;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface EvidenceSourceRepository extends JpaRepository<EvidenceSource, Long> {
    Optional<EvidenceSource> findByCanonicalUrl(String canonicalUrl);
}

