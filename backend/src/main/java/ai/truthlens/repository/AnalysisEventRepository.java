package ai.truthlens.repository;

import ai.truthlens.entity.AnalysisEvent;
import ai.truthlens.entity.ApiUsage;
import ai.truthlens.entity.UserFeedback;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface AnalysisEventRepository extends JpaRepository<AnalysisEvent, Long> {
    List<AnalysisEvent> findByAnalysisIdOrderByCreatedAtAsc(Long analysisId);
}

