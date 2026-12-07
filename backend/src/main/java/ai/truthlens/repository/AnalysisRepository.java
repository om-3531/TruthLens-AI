package ai.truthlens.repository;

import ai.truthlens.entity.Analysis;
import ai.truthlens.entity.DomainEnums.Verdict;
import ai.truthlens.entity.DomainEnums.AnalysisStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.repository.query.Param;
import org.springframework.data.jpa.repository.Lock;
import jakarta.persistence.LockModeType;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface AnalysisRepository extends JpaRepository<Analysis, Long> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT a FROM Analysis a WHERE a.id = :id")
    Optional<Analysis> lockById(@Param("id") Long id);
    Optional<Analysis> findByIdAndUserId(Long id, Long userId);

    Optional<Analysis> findFirstByContentHashAndStatusAndCreatedAtAfterOrderByCreatedAtDesc(
            String contentHash,
            ai.truthlens.entity.DomainEnums.AnalysisStatus status,
            Instant createdAfter
    );

    Optional<Analysis> findFirstByUserIdAndContentHashAndReportLanguageAndStatusInOrderByCreatedAtDesc(
            Long userId,
            String contentHash,
            String reportLanguage,
            Collection<ai.truthlens.entity.DomainEnums.AnalysisStatus> statuses
    );

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    List<Analysis> findByStatusInAndUpdatedAtBefore(
            Collection<ai.truthlens.entity.DomainEnums.AnalysisStatus> statuses,
            Instant updatedBefore
    );

    /** Atomically lets exactly one worker transition a queued analysis into processing. */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            UPDATE Analysis a
            SET a.status = ai.truthlens.entity.DomainEnums.AnalysisStatus.PROCESSING,
                a.currentStage = ai.truthlens.entity.DomainEnums.PipelineStage.VALIDATING_INPUT,
                a.errorMessage = NULL,
                a.updatedAt = :now
            WHERE a.id = :analysisId
              AND a.status = ai.truthlens.entity.DomainEnums.AnalysisStatus.PENDING
            """)
    int claimPendingForProcessing(@Param("analysisId") Long analysisId, @Param("now") Instant now);

    /** The same conditional gate is used by scheduled quota resumption. */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            UPDATE Analysis a SET a.status = ai.truthlens.entity.DomainEnums.AnalysisStatus.PROCESSING,
                a.currentStage = ai.truthlens.entity.DomainEnums.PipelineStage.VALIDATING_INPUT,
                a.errorMessage = NULL, a.updatedAt = :now
            WHERE a.id = :analysisId
              AND a.status = ai.truthlens.entity.DomainEnums.AnalysisStatus.WAITING_FOR_QUOTA
              AND (a.quotaResumeAt IS NULL OR a.quotaResumeAt <= :now)
            """)
    int claimQuotaWaitingForProcessing(@Param("analysisId") Long analysisId, @Param("now") Instant now);

    List<Analysis> findByStatusAndQuotaResumeAtLessThanEqual(AnalysisStatus status, Instant due);

    @Query("""
            SELECT a FROM Analysis a
            WHERE a.user.id = :userId
              AND (:verdict IS NULL OR a.overallVerdict = :verdict)
              AND (:language IS NULL OR a.detectedLanguage = :language)
              AND (:search IS NULL OR LOWER(a.originalText) LIKE LOWER(CONCAT('%', :search, '%'))
                   OR LOWER(COALESCE(a.articleTitle, '')) LIKE LOWER(CONCAT('%', :search, '%')))
            """)
    Page<Analysis> searchUserAnalyses(
            @Param("userId") Long userId,
            @Param("verdict") Verdict verdict,
            @Param("language") String language,
            @Param("search") String search,
            Pageable pageable
    );

    long countByUserId(Long userId);
    long countByUserIdAndOverallVerdict(Long userId, Verdict verdict);
}

