package ai.truthlens.repository;

import ai.truthlens.entity.UserFeedback;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface UserFeedbackRepository extends JpaRepository<UserFeedback, Long> {
    List<UserFeedback> findByAnalysisIdOrderByCreatedAtDesc(Long analysisId);
    Page<UserFeedback> findAllByOrderByCreatedAtDesc(Pageable pageable);
}

