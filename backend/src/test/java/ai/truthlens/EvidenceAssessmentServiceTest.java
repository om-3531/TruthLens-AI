package ai.truthlens;

import ai.truthlens.ai.*;
import ai.truthlens.entity.EvidenceSource;
import ai.truthlens.exception.TruthLensException;
import ai.truthlens.exception.StructuredGenerationException;
import ai.truthlens.exception.DomainExceptions;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import java.util.List;
import java.util.stream.IntStream;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;

class EvidenceAssessmentServiceTest {
    private static List<ClaimVerificationService.EvidenceBinding> sources(int count) {
        return IntStream.rangeClosed(1, count).mapToObj(i -> {
            var source = new EvidenceSource(); source.setId((long)i); source.setSnippet("Exact evidence " + i);
            return new ClaimVerificationService.EvidenceBinding(source, null);
        }).toList();
    }
    private static AiReasoningProvider.AiCompletion completion(String json) {
        return new AiReasoningProvider.AiCompletion(json, "mock", 1, 1);
    }
    @Test void resumesAfterValidatedFirstBatchWithoutRepeatingIt() {
        var ai = mock(AiReasoningProvider.class);
        var saved = new java.util.HashMap<Long, java.util.Map<Long, EvidenceAssessmentService.Assessment>>();
        var checkpoint = new EvidenceAssessmentService.BatchCheckpoint() {
            public java.util.Map<Long, EvidenceAssessmentService.Assessment> load(List<ClaimVerificationService.EvidenceBinding> batch) { return saved.get(batch.getFirst().source().getId()); }
            public void save(List<ClaimVerificationService.EvidenceBinding> batch, java.util.Map<Long, EvidenceAssessmentService.Assessment> values) { saved.put(batch.getFirst().source().getId(), values); }
        };
        when(ai.generateStructuredJson(anyString(), anyString(), anyString(), anyString(), any(), any()))
                .thenReturn(completion("{\"assessments\":[]}"))
                .thenThrow(new ai.truthlens.exception.QuotaDeferredException(java.time.Instant.now().plusSeconds(60), false))
                .thenReturn(completion("{\"assessments\":[]}"));
        var service = new EvidenceAssessmentService(ai, new ObjectMapper());
        assertThrows(ai.truthlens.exception.QuotaDeferredException.class, () -> service.assess("claim", sources(5), 1L, 2L, "en", checkpoint));
        assertEquals(5, service.assess("claim", sources(5), 1L, 2L, "en", checkpoint).size());
        verify(ai, times(3)).generateStructuredJson(anyString(), anyString(), anyString(), anyString(), any(), any());
    }
    @Test void rejectsPlannedAndFabricatedPassagesAndMalformedIds() {
        var service = new EvidenceAssessmentService(mock(AiReasoningProvider.class), new ObjectMapper());
        var source = new EvidenceSource(); source.setId(1L); source.setSnippet("The landing is scheduled to happen tomorrow.");
        var bindings = List.of(new ClaimVerificationService.EvidenceBinding(source, null));
        var planned = "{\"assessments\":[{\"id\":\"EV-1\",\"relationship\":\"SUPPORTS\",\"passage\":\"scheduled to happen tomorrow\",\"reason\":\"yes\",\"temporalNote\":\"unknown\"}]}";
        assertEquals(EvidenceAssessmentService.Relation.CONTEXT_ONLY, service.parse(planned, bindings).get(1L).relation());
        assertEquals(EvidenceAssessmentService.Relation.INSUFFICIENT_INFORMATION,
                service.parse(planned.replace("scheduled to happen tomorrow", "invented text"), bindings).get(1L).relation());
        assertThrows(TruthLensException.class, () -> service.parse(planned.replace("EV-1", "EV-9"), bindings));
        assertThrows(TruthLensException.class, () -> service.parse("{}", bindings));
        var missing = service.parse("{\"assessments\":[]}", bindings).get(1L);
        assertEquals(EvidenceAssessmentService.Relation.INSUFFICIENT_INFORMATION, missing.relation());
        assertTrue(missing.reason().contains("did not assess"));
    }

    @Test void mythDescriptionAndHistoricalQuotationAreNotTreatedAsSupport() {
        var service = new EvidenceAssessmentService(mock(AiReasoningProvider.class), new ObjectMapper());
        var source = new EvidenceSource(); source.setId(1L); source.setTitle("A persistent myth");
        source.setSnippet("A historical book claimed the event happened; the claim is a myth.");
        var binding = List.of(new ClaimVerificationService.EvidenceBinding(source, null));
        var response = "{\"assessments\":[{\"id\":\"EV-1\",\"relationship\":\"SUPPORTS\",\"passage\":\"the event happened\",\"reason\":\"direct\",\"temporalNote\":\"\"}]}";
        assertEquals(EvidenceAssessmentService.Relation.INSUFFICIENT_INFORMATION, service.parse(response, binding).get(1L).relation());
        source.setTitle("Historical report");
        source.setSnippet("The myth states that the event happened.");
        response = response.replace("the event happened", "The myth states that the event happened");
        assertEquals(EvidenceAssessmentService.Relation.INSUFFICIENT_INFORMATION, service.parse(response, binding).get(1L).relation());
    }

    @Test void usesBoundedBatchesAndPreservesSourceIdsForMissingAssessments() {
        var ai = mock(AiReasoningProvider.class);
        when(ai.generateStructuredJson(anyString(), anyString(), anyString(), anyString(), any(), any()))
                .thenReturn(completion("{\"assessments\":[]}"));
        var result = new EvidenceAssessmentService(ai, new ObjectMapper()).assess("claim", sources(5), 1L, 2L);
        assertEquals(5, result.size());
        assertEquals(EvidenceAssessmentService.Relation.INSUFFICIENT_INFORMATION, result.get(5L).relation());
        verify(ai, times(2)).generateStructuredJson(anyString(), anyString(), anyString(), anyString(), any(), any());
    }

    @Test void oneCorrectiveAttemptSucceedsButOnlyForGenerationValidationFailure() {
        var ai = mock(AiReasoningProvider.class);
        when(ai.generateStructuredJson(anyString(), anyString(), anyString(), anyString(), any(), any()))
                .thenThrow(new StructuredGenerationException())
                .thenReturn(completion("{\"assessments\":[{\"id\":\"EV-1\",\"relationship\":\"CONTRADICTS\",\"passage\":\"Exact evidence 1\",\"reason\":\"direct\",\"temporalNote\":\"unknown\"}]}"));
        var result = new EvidenceAssessmentService(ai, new ObjectMapper()).assess("claim", sources(1), 1L, 2L);
        assertEquals(EvidenceAssessmentService.Relation.CONTRADICTS, result.get(1L).relation());
        verify(ai, times(2)).generateStructuredJson(anyString(), anyString(), anyString(), anyString(), any(), any());
    }

    @Test void batchLocalReferencesResolveToTheirOwnSources() {
        var ai = mock(AiReasoningProvider.class);
        when(ai.generateStructuredJson(anyString(), anyString(), anyString(), anyString(), any(), any()))
                .thenReturn(completion("{\"assessments\":[{\"id\":\"EV-1\",\"relationship\":\"SUPPORTS\",\"passage\":\"Exact evidence 1\",\"reason\":\"direct\",\"temporalNote\":\"unknown\"}]}"))
                .thenReturn(completion("{\"assessments\":[{\"id\":\"EV-1\",\"relationship\":\"CONTRADICTS\",\"passage\":\"Exact evidence 5\",\"reason\":\"direct\",\"temporalNote\":\"unknown\"}]}"));
        var result = new EvidenceAssessmentService(ai, new ObjectMapper()).assess("claim", sources(5), 1L, 2L);
        assertEquals(EvidenceAssessmentService.Relation.SUPPORTS, result.get(1L).relation());
        assertEquals(EvidenceAssessmentService.Relation.CONTRADICTS, result.get(5L).relation());
        assertEquals(EvidenceAssessmentService.Relation.INSUFFICIENT_INFORMATION, result.get(2L).relation());
    }

    @Test void exhaustedCorrectionAndPermanentSchemaRejectionFailClosed() {
        var ai = mock(AiReasoningProvider.class);
        when(ai.generateStructuredJson(anyString(), anyString(), anyString(), anyString(), any(), any()))
                .thenThrow(new StructuredGenerationException());
        var service = new EvidenceAssessmentService(ai, new ObjectMapper());
        assertThrows(StructuredGenerationException.class, () -> service.assess("claim", sources(1), 1L, 2L));
        verify(ai, times(2)).generateStructuredJson(anyString(), anyString(), anyString(), anyString(), any(), any());
        reset(ai);
        when(ai.generateStructuredJson(anyString(), anyString(), anyString(), anyString(), any(), any()))
                .thenThrow(DomainExceptions.externalFailure("invalid_json_schema"));
        assertThrows(TruthLensException.class, () -> service.assess("claim", sources(1), 1L, 2L));
        verify(ai, times(1)).generateStructuredJson(anyString(), anyString(), anyString(), anyString(), any(), any());
    }
}
