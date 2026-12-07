package ai.truthlens.service;

import ai.truthlens.config.TruthLensProperties;
import ai.truthlens.entity.Analysis;
import ai.truthlens.entity.DomainEnums.AnalysisStatus;
import ai.truthlens.entity.DomainEnums.PipelineStage;
import ai.truthlens.entity.AnalysisEvent;
import ai.truthlens.repository.AnalysisEventRepository;
import ai.truthlens.repository.AnalysisRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;

/**
 * Handles work that was interrupted by a process crash or forced shutdown.
 * Stale active work is fenced and failed; deliberately deferred quota work is retained and resumed by its durable deadline.
 */
@Service
public class PipelineRecoveryService {

    private static final Logger log = LoggerFactory.getLogger(PipelineRecoveryService.class);
    private static final String RECOVERY_MESSAGE = "Verification was interrupted before completion. Please retry this analysis.";

    private final AnalysisRepository analysisRepository;
    private final AnalysisEventRepository eventRepository;
    private final TruthLensProperties properties;
    private final VerificationAsyncWorker worker;

    public PipelineRecoveryService(
            AnalysisRepository analysisRepository,
            AnalysisEventRepository eventRepository,
            TruthLensProperties properties,
            VerificationAsyncWorker worker
    ) {
        this.analysisRepository = analysisRepository;
        this.eventRepository = eventRepository;
        this.properties = properties;
        this.worker = worker;
    }

    @EventListener(ApplicationReadyEvent.class)
    @Transactional
    public void recoverInterruptedJobsOnStartup() {
        int recovered = recoverInterruptedJobs();
        if (recovered > 0) {
            log.warn("Marked {} stale verification job(s) as failed after startup recovery", recovered);
        }
        resumeDueQuotaJobs();
    }

    @Transactional
    public int recoverInterruptedJobs() {
        int thresholdMinutes = Math.max(1, properties.recovery().staleAfterMinutes());
        Instant cutoff = Instant.now().minusSeconds(thresholdMinutes * 60L);
        List<Analysis> stale = analysisRepository.findByStatusInAndUpdatedAtBefore(
                List.of(AnalysisStatus.PENDING, AnalysisStatus.PROCESSING), cutoff);

        for (Analysis analysis : stale) {
            analysis.setActiveAttemptId(null);
            analysis.setStatus(AnalysisStatus.FAILED);
            analysis.setCurrentStage(PipelineStage.FAILED);
            analysis.setErrorMessage(RECOVERY_MESSAGE);

            AnalysisEvent event = new AnalysisEvent();
            event.setAnalysis(analysis);
            event.setStage(PipelineStage.FAILED);
            event.setStatus(AnalysisStatus.FAILED);
            event.setMessage(RECOVERY_MESSAGE);
            eventRepository.save(event);
        }
        return stale.size();
    }

    /** No threads sleep while waiting: every node may offer due work, while the database gate elects one worker. */
    @Scheduled(fixedDelayString = "${truthlens.recovery.quota-resume-poll-ms:5000}")
    public void resumeDueQuotaJobs() {
        List<Analysis> due = analysisRepository.findByStatusAndQuotaResumeAtLessThanEqual(
                AnalysisStatus.WAITING_FOR_QUOTA, Instant.now());
        for (Analysis analysis : due) worker.runVerificationAsync(analysis.getId());
    }
}
