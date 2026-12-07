package ai.truthlens;

import ai.truthlens.ai.AiReasoningProvider;
import ai.truthlens.ai.ClaimVerificationService;
import ai.truthlens.ai.EvidenceAssessmentService;
import ai.truthlens.exception.StructuredGenerationException;
import ai.truthlens.ai.ClaimVerificationService.EvidenceBinding;
import ai.truthlens.entity.Claim;
import ai.truthlens.entity.DomainEnums.*;
import ai.truthlens.entity.EvidenceSource;
import ai.truthlens.evidence.EvidenceRetrievalService.RankedEvidenceCandidate;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class ClaimVerificationServiceTest {

    @Test
    void finalReasoningUsesValidatedExactPassageWithoutRepeatingLongSnippet() {
        var ai = mock(AiReasoningProvider.class);
        when(ai.generateStructuredJson(eq("evidence_assessment"), anyString(), anyString(), anyString(), any(), any()))
                .thenReturn(new AiReasoningProvider.AiCompletion("{\"assessments\":[{\"id\":\"EV-1\",\"relationship\":\"SUPPORTS\",\"passage\":\"The event happened.\",\"reason\":\"direct\",\"temporalNote\":\"after event\"}]}", "test", 1, 1));
        when(ai.generateStructuredJson(eq("claim_verification"), anyString(), anyString(), anyString(), any(), any()))
                .thenReturn(new AiReasoningProvider.AiCompletion("{\"verdict\":\"SUPPORTED\",\"explanation\":\"yes\",\"supportingEvidenceIds\":[\"EV-1\"],\"contradictingEvidenceIds\":[],\"evidenceLimitations\":\"snippet\"}", "test", 1, 1));
        String longSnippet = "unrelated-context ".repeat(400) + "The event happened.";
        var result = new ClaimVerificationService(ai, new ObjectMapper()).verifyClaim(factualClaim("The event happened."),
                List.of(binding(1, "example.org", SourceType.UNKNOWN, longSnippet)), 1L, 2L);
        var payload = org.mockito.ArgumentCaptor.forClass(String.class);
        verify(ai).generateStructuredJson(eq("claim_verification"), anyString(), payload.capture(), anyString(), any(), any());
        assertTrue(payload.getValue().contains("The event happened."));
        assertFalse(payload.getValue().contains("unrelated-context"));
        assertEquals(Verdict.SUPPORTED, result.verdict());
        assertEquals(List.of(1L), result.supportingEvidenceIds());
    }

    private Claim factualClaim(String text) {
        Claim c = new Claim();
        c.setId(1L);
        c.setClaimIndex(1);
        c.setOriginalClaim(text);
        c.setClaimType(ClaimType.FACTUAL);
        return c;
    }

    private EvidenceBinding binding(long id, String domain, SourceType type, String snippet) {
        Instant now = Instant.now();
        EvidenceSource src = new EvidenceSource();
        src.setId(id);
        src.setCanonicalUrl("https://" + domain + "/article-" + id);
        src.setDomain(domain);
        src.setTitle("Evidence " + id);
        src.setPublisher(domain);
        src.setPublishedAt(now);
        src.setRetrievedAt(now);
        src.setSnippet(snippet);
        src.setProvider("tavily");
        src.setSourceType(type);

        RankedEvidenceCandidate cand = new RankedEvidenceCandidate(
                src.getCanonicalUrl(), domain, src.getTitle(), domain, null,
                now, now, snippet, "tavily", type, 0.85, Map.of("independentDomain", true)
        );
        return new EvidenceBinding(src, cand);
    }

    @Test
    void returnsInsufficientEvidenceWithoutCallingAiWhenEvidenceIsMissing() {
        AiReasoningProvider mockAi = mock(AiReasoningProvider.class);
        ClaimVerificationService service = new ClaimVerificationService(mockAi, new ObjectMapper());

        var outcome = service.verifyClaim(factualClaim("City X built 50 new bridges in 2025."), List.of(), 1L, 1L);

        assertEquals(Verdict.INSUFFICIENT_EVIDENCE, outcome.verdict());
        assertEquals(CoverageLevel.NONE, outcome.coverageLevel());
        verifyNoInteractions(mockAi);
    }

    @Test
    void rejectsFabricatedEvidenceReferencesAndDowngradesUngroundedVerdict() {
        AiReasoningProvider mockAi = mock(AiReasoningProvider.class);
        when(mockAi.generateStructuredJson(eq("evidence_assessment"), anyString(), anyString(), anyString(), any(), any()))
                .thenReturn(new AiReasoningProvider.AiCompletion("{\"assessments\":[{\"id\":\"EV-1\",\"relationship\":\"CONTEXT_ONLY\",\"passage\":\"Neutral report.\",\"reason\":\"background\",\"temporalNote\":\"unknown\"}]}", "test", 1, 1));
        when(mockAi.generateStructuredJson(eq("claim_verification"), anyString(), anyString(), anyString(), any(), any()))
                .thenReturn(new AiReasoningProvider.AiCompletion(
                        """
                        {
                          "verdict": "SUPPORTED",
                          "explanation": "Fabricated reference check.",
                          "supportingEvidenceIds": ["EV-999"],
                          "contradictingEvidenceIds": [],
                          "evidenceLimitations": ""
                        }
                        """,
                        "gemini-2.0-flash", 100, 50
                ));

        ClaimVerificationService service = new ClaimVerificationService(mockAi, new ObjectMapper());
        var bindings = List.of(binding(42L, "reuters.com", SourceType.SECONDARY, "Neutral report."));

        var outcome = service.verifyClaim(factualClaim("Claim text"), bindings, 1L, 1L);

        assertEquals(Verdict.INSUFFICIENT_EVIDENCE, outcome.verdict());
        assertTrue(outcome.supportingEvidenceIds().isEmpty());
        assertTrue(outcome.evidenceLimitations().contains("EV-999"));
    }

    @Test
    void verifiesContradictedClaimWithTraceableIds() {
        AiReasoningProvider mockAi = mock(AiReasoningProvider.class);
        when(mockAi.generateStructuredJson(eq("evidence_assessment"), anyString(), anyString(), anyString(), any(), any()))
                .thenReturn(new AiReasoningProvider.AiCompletion("{\"assessments\":[{\"id\":\"EV-1\",\"relationship\":\"CONTRADICTS\",\"passage\":\"RBI clarifies no 5000 note exists.\",\"reason\":\"direct denial\",\"temporalNote\":\"unknown\"}]}", "test", 1, 1));
        when(mockAi.generateStructuredJson(eq("claim_verification"), anyString(), anyString(), anyString(), any(), any()))
                .thenReturn(new AiReasoningProvider.AiCompletion(
                        """
                        {
                          "verdict": "CONTRADICTED",
                          "explanation": "Official RBI press release states no such 5000 rupee note was issued.",
                          "supportingEvidenceIds": [],
                          "contradictingEvidenceIds": ["EV-1"],
                          "evidenceLimitations": "Based on official central bank release."
                        }
                        """,
                        "gemini-2.0-flash", 120, 60
                ));

        ClaimVerificationService service = new ClaimVerificationService(mockAi, new ObjectMapper());
        var bindings = List.of(binding(101L, "rbi.org.in", SourceType.PRIMARY, "RBI clarifies no 5000 note exists."));

        var outcome = service.verifyClaim(factualClaim("RBI launched a 5000 rupee note."), bindings, 1L, 1L);

        assertEquals(Verdict.CONTRADICTED, outcome.verdict());
        assertEquals(List.of(101L), outcome.contradictingEvidenceIds());
        assertTrue(outcome.supportingEvidenceIds().isEmpty());
        assertNotNull(outcome.verifiedAt());
    }

    @Test
    void excludesNonFactualOpinionFromTruthVerdicts() {
        AiReasoningProvider mockAi = mock(AiReasoningProvider.class);
        ClaimVerificationService service = new ClaimVerificationService(mockAi, new ObjectMapper());

        Claim opinion = new Claim();
        opinion.setId(2L);
        opinion.setOriginalClaim("This economic policy is the best decision ever.");
        opinion.setClaimType(ClaimType.OPINION);

        var outcome = service.verifyClaim(opinion, List.of(binding(10L, "example.org", SourceType.SECONDARY, "text")), 1L, 1L);
        assertEquals(Verdict.INSUFFICIENT_EVIDENCE, outcome.verdict());
        verifyNoInteractions(mockAi);
    }

    @Test
    void mixedAssessmentsConstrainVerdictAndReplaceInconsistentMetadata() {
        var service = new ClaimVerificationService(mock(AiReasoningProvider.class), new ObjectMapper());
        var first = binding(11L, "first.example", SourceType.UNKNOWN, "A supports.");
        var second = binding(12L, "second.example", SourceType.UNKNOWN, "B contradicts.");
        var assessed = Map.of(
                11L, new EvidenceAssessmentService.Assessment(EvidenceAssessmentService.Relation.SUPPORTS, "A supports.", "supports", ""),
                12L, new EvidenceAssessmentService.Assessment(EvidenceAssessmentService.Relation.CONTRADICTS, "B contradicts.", "contradicts", ""));
        var outcome = service.validateAndBuildOutcome(
                "{\"verdict\":\"SUPPORTED\",\"explanation\":\"All sources agree\",\"supportingEvidenceIds\":[\"EV-1\"],\"contradictingEvidenceIds\":[],\"evidenceLimitations\":\"No limitations\"}",
                Map.of("EV-1", first, "EV-2", second), List.of(first, second), Instant.now(), assessed);
        assertEquals(Verdict.PARTIALLY_SUPPORTED, outcome.verdict());
        assertEquals(List.of(11L), outcome.supportingEvidenceIds());
        assertEquals(List.of(12L), outcome.contradictingEvidenceIds());
        assertFalse(outcome.explanation().contains("All sources agree"));
        assertTrue(outcome.evidenceLimitations().contains("heuristic"));
        assertNotEquals(CoverageLevel.HIGH, outcome.coverageLevel());
    }

    @Test
    void validSupportCanBeCitedButAnUnsupportedVerdictIsNotAccepted() {
        var service = new ClaimVerificationService(mock(AiReasoningProvider.class), new ObjectMapper());
        var source = binding(11L, "first.example", SourceType.UNKNOWN, "The event happened.");
        var assessed = Map.of(11L, new EvidenceAssessmentService.Assessment(
                EvidenceAssessmentService.Relation.SUPPORTS, "The event happened.", "direct", ""));
        String json = "{\"verdict\":\"SUPPORTED\",\"explanation\":\"x\",\"supportingEvidenceIds\":[\"EV-1\"],\"contradictingEvidenceIds\":[],\"evidenceLimitations\":\"x\"}";
        var supported = service.validateAndBuildOutcome(json, Map.of("EV-1", source), List.of(source), Instant.now(), assessed);
        assertEquals(Verdict.SUPPORTED, supported.verdict());
        assertEquals(List.of(11L), supported.supportingEvidenceIds());
        var unsupported = service.validateAndBuildOutcome(json.replace("SUPPORTED", "CERTAIN"), Map.of("EV-1", source), List.of(source), Instant.now(), assessed);
        assertEquals(Verdict.INSUFFICIENT_EVIDENCE, unsupported.verdict());
    }

    @Test
    void failedAssessmentCannotProduceAReasonedVerdict() {
        var ai = mock(AiReasoningProvider.class);
        when(ai.generateStructuredJson(eq("evidence_assessment"), anyString(), anyString(), anyString(), any(), any()))
                .thenThrow(new StructuredGenerationException());
        var service = new ClaimVerificationService(ai, new ObjectMapper());
        assertThrows(StructuredGenerationException.class,
                () -> service.verifyClaim(factualClaim("Claim"), List.of(binding(1L, "example.org", SourceType.UNKNOWN, "Evidence")), 1L, 1L));
        verify(ai, never()).generateStructuredJson(eq("claim_verification"), anyString(), anyString(), anyString(), any(), any());
    }

    @Test void localizesInsufficientEvidenceWithoutInventingClaims() {
        var ai = mock(AiReasoningProvider.class);
        var service = new ClaimVerificationService(ai, new ObjectMapper());
        var hindi = service.verifyClaim(factualClaim("दावा"), List.of(), 1L, 1L, "hi");
        var marathi = service.verifyClaim(factualClaim("दावा"), List.of(), 1L, 1L, "mr");
        assertEquals(Verdict.INSUFFICIENT_EVIDENCE, hindi.verdict());
        assertTrue(hindi.explanation().contains("साक्ष्य"));
        assertEquals(Verdict.INSUFFICIENT_EVIDENCE, marathi.verdict());
        assertTrue(marathi.explanation().contains("पुरावा"));
        verifyNoInteractions(ai);
    }
}

