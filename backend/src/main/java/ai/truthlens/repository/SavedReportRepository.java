package ai.truthlens.repository;

import ai.truthlens.entity.SavedReport;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface SavedReportRepository extends JpaRepository<SavedReport, Long> {
    Page<SavedReport> findByUserIdOrderByCreatedAtDesc(Long userId, Pageable pageable);
    Optional<SavedReport> findByUserIdAndAnalysisId(Long userId, Long analysisId);
    long countByUserId(Long userId);
}

