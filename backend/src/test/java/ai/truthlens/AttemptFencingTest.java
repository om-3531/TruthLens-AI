package ai.truthlens;

import ai.truthlens.entity.Analysis;
import ai.truthlens.entity.DomainEnums.AnalysisStatus;
import ai.truthlens.entity.DomainEnums.PipelineStage;
import ai.truthlens.repository.*;
import ai.truthlens.service.PipelinePersistenceService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import java.util.Optional;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class AttemptFencingTest {
    @Test
    void staleWorkerCannotUpdateProgressOrFailNewAttempt() {
        var analyses = mock(AnalysisRepository.class);
        var events = mock(AnalysisEventRepository.class);
        var analysis = new Analysis();
        analysis.setStatus(AnalysisStatus.PROCESSING);
        analysis.setActiveAttemptId("new-attempt");
        when(analyses.lockById(1L)).thenReturn(Optional.of(analysis));
        var service = new PipelinePersistenceService(analyses, mock(ClaimRepository.class), events,
                mock(EvidenceSourceRepository.class), new ObjectMapper(),
                mock(ai.truthlens.config.TruthLensProperties.class), mock(org.springframework.jdbc.core.JdbcTemplate.class));
        assertThrows(PipelinePersistenceService.StaleAttemptException.class,
                () -> service.updateStage(1L, "old-attempt", PipelineStage.EXTRACTING_CLAIMS, AnalysisStatus.PROCESSING, "old"));
        assertThrows(PipelinePersistenceService.StaleAttemptException.class,
                () -> service.markFailed(1L, "old-attempt", "old", 1));
        verifyNoInteractions(events);
        assertEquals(AnalysisStatus.PROCESSING, analysis.getStatus());
    }
}
