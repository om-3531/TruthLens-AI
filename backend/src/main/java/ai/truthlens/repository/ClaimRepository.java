package ai.truthlens.repository;

import ai.truthlens.entity.Claim;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ClaimRepository extends JpaRepository<Claim, Long> {
    List<Claim> findByAnalysisIdOrderByClaimIndexAsc(Long analysisId);
}

