package ai.truthlens;

import ai.truthlens.ai.AiReasoningProvider;
import ai.truthlens.evidence.EvidenceSearchProvider;
import ai.truthlens.evidence.FactCheckProvider;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.time.Instant;
import java.util.List;

import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.times;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = "truthlens.recovery.quota-resume-poll-ms=200")
@AutoConfigureMockMvc
@ActiveProfiles("test")
class VerificationWorkflowIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired private org.springframework.jdbc.core.JdbcTemplate jdbc;

    @MockitoBean
    private AiReasoningProvider aiReasoningProvider;

    @MockitoBean
    private FactCheckProvider factCheckProvider;

    @MockitoBean
    private EvidenceSearchProvider evidenceSearchProvider;

    private String registerAndGetToken(String username, String email) throws Exception {
        String body = String.format("""
                {
                  "username": "%s",
                  "email": "%s",
                  "password": "Password123!",
                  "fullName": "Test User"
                }
                """, username, email);
        MvcResult res = mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andReturn();
        return objectMapper.readTree(res.getResponse().getContentAsString())
                .path("data").path("accessToken").asText();
    }

    private String waitForCompletion(String token, long analysisId) throws Exception {
        for (int i = 0; i < 40; i++) {
            MvcResult statusRes = mockMvc.perform(get("/api/v1/analyses/" + analysisId + "/status")
                            .header("Authorization", "Bearer " + token))
                    .andExpect(status().isOk())
                    .andReturn();
            String status = objectMapper.readTree(statusRes.getResponse().getContentAsString())
                    .path("data").path("status").asText();
            if ("COMPLETED".equals(status) || "FAILED".equals(status)) {
                return status;
            }
            Thread.sleep(100);
        }
        return "TIMEOUT";
    }

    @Test
    void quotaWaitResumesFromPersistedAssessmentWithoutRepeatingProviders() throws Exception {
        String suffix = java.util.UUID.randomUUID().toString().substring(0, 8);
        String sourceUrl = "https://example.org/recovery-" + suffix;
        // A historical report already used this URL with a different, expired snippet.
        jdbc.update("INSERT INTO evidence_sources (canonical_url, domain, title, snippet, provider, source_type, retrieved_at) VALUES (?, 'example.org', 'Old report', 'Outdated snippet.', 'tavily', 'UNKNOWN', ?)",
                sourceUrl, java.sql.Timestamp.from(Instant.now().minusSeconds(172800)));
        when(factCheckProvider.searchClaims(anyString(), anyString())).thenReturn(List.of());
        when(evidenceSearchProvider.providerId()).thenReturn("tavily");
        when(evidenceSearchProvider.search(anyString(), anyInt(), any(), any())).thenReturn(List.of(
                new EvidenceSearchProvider.RetrievedEvidenceItem(sourceUrl, "Official test report",
                        "example.org", "Test", Instant.now(), "The example event happened.", "tavily")));
        when(aiReasoningProvider.generateStructuredJson(eq("claim_extraction"), anyString(), anyString(), anyString(), any(), any()))
                .thenReturn(new AiReasoningProvider.AiCompletion("""
                    {"detectedLanguage":"en","claims":[{"originalClaim":"The example event happened.","normalizedClaim":"The example event happened","claimType":"FACTUAL","entities":{"people":[],"organizations":[],"locations":[],"dates":[],"quantities":[]},"searchQueries":["example event"]}]}
                    """, "mock", 1, 1));
        when(aiReasoningProvider.generateStructuredJson(eq("evidence_assessment"), anyString(), anyString(), anyString(), any(), any()))
                .thenReturn(new AiReasoningProvider.AiCompletion("""
                    {"assessments":[{"id":"EV-1","relationship":"SUPPORTS","passage":"The example event happened.","reason":"direct","temporalNote":"known"}]}
                    """, "mock", 1, 1));
        Instant deadline = Instant.now().plusSeconds(3600);
        when(aiReasoningProvider.generateStructuredJson(eq("claim_verification"), anyString(), anyString(), anyString(), any(), any()))
                .thenThrow(new ai.truthlens.exception.QuotaDeferredException(deadline, false))
                .thenReturn(new AiReasoningProvider.AiCompletion("""
                    {"verdict":"SUPPORTED","explanation":"Supported","supportingEvidenceIds":["EV-1"],"contradictingEvidenceIds":[],"evidenceLimitations":"Test snippet"}
                    """, "mock", 1, 1));
        String owner = registerAndGetToken("owner" + suffix, "owner" + suffix + "@truthlens.test");
        String other = registerAndGetToken("other" + suffix, "other" + suffix + "@truthlens.test");
        var submit = mockMvc.perform(post("/api/v1/analyses").header("Authorization", "Bearer " + owner)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"text\":\"The example event happened according to the public report.\"}"))
                .andExpect(status().isAccepted()).andReturn();
        long id = objectMapper.readTree(submit.getResponse().getContentAsString()).path("data").path("analysisId").asLong();
        String state = "";
        for (int i = 0; i < 100; i++) {
            state = jdbc.queryForObject("SELECT status FROM analyses WHERE id = ?", String.class, id);
            if ("WAITING_FOR_QUOTA".equals(state) || "FAILED".equals(state)) break;
            Thread.sleep(50);
        }
        assertEquals("WAITING_FOR_QUOTA", state);
        assertEquals(deadline.getEpochSecond(), jdbc.queryForObject("SELECT quota_resume_at FROM analyses WHERE id = ?", java.sql.Timestamp.class, id).toInstant().getEpochSecond());
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM assessment_batch_checkpoints b JOIN claims c ON c.id=b.claim_id WHERE c.analysis_id=?", Integer.class, id));
        mockMvc.perform(delete("/api/v1/analyses/" + id).header("Authorization", "Bearer " + owner)).andExpect(status().isConflict());
        mockMvc.perform(get("/api/v1/analyses/" + id).header("Authorization", "Bearer " + other)).andExpect(status().isForbidden());
        // Move the deadline into the past, then allow the real periodic scheduler to find it.
        jdbc.update("UPDATE analyses SET quota_resume_at = ? WHERE id = ?", java.sql.Timestamp.from(Instant.now().minusSeconds(1)), id);
        assertEquals("COMPLETED", waitForCompletion(owner, id));
        mockMvc.perform(get("/api/v1/analyses/" + id).header("Authorization", "Bearer " + owner))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.overallVerdict").value("SUPPORTED"))
                .andExpect(jsonPath("$.data.claims[0].evidence[0].snippet").value("The example event happened."));
        verify(aiReasoningProvider, times(1)).generateStructuredJson(eq("claim_extraction"), anyString(), anyString(), anyString(), any(), any());
        verify(aiReasoningProvider, times(1)).generateStructuredJson(eq("evidence_assessment"), anyString(), anyString(), anyString(), any(), any());
        verify(aiReasoningProvider, times(2)).generateStructuredJson(eq("claim_verification"), anyString(), anyString(), anyString(), any(), any());
        verify(evidenceSearchProvider, times(1)).search(anyString(), anyInt(), any(), any());
    }

    @Test
    void fullAsyncVerificationPersistsReportAndEnforcesOwnership() throws Exception {
        when(factCheckProvider.providerId()).thenReturn("google_fact_check");
        when(factCheckProvider.searchClaims(anyString(), anyString())).thenReturn(List.of());
        when(evidenceSearchProvider.providerId()).thenReturn("tavily");
        when(evidenceSearchProvider.search(anyString(), anyInt())).thenReturn(List.of(
                new EvidenceSearchProvider.RetrievedEvidenceItem(
                        "https://www.nasa.gov/mission/artemis-2",
                        "NASA Artemis II Mission Update",
                        "nasa.gov",
                        "NASA Communications",
                        Instant.now().minusSeconds(86400),
                        "NASA confirmed Artemis II crewed lunar flyby preparations.",
                        "tavily"
                )
        ));
        when(evidenceSearchProvider.search(anyString(), anyInt(), any(), any())).thenAnswer(inv ->
                evidenceSearchProvider.search(inv.getArgument(0), inv.getArgument(1)));
        when(aiReasoningProvider.generateStructuredJson(eq("evidence_assessment"), anyString(), anyString(), anyString(), any(), any()))
                .thenReturn(new AiReasoningProvider.AiCompletion("{\"assessments\":[{\"id\":\"EV-1\",\"relationship\":\"SUPPORTS\",\"passage\":\"NASA confirmed Artemis II crewed lunar flyby preparations.\",\"reason\":\"confirms preparations\",\"temporalNote\":\"unknown\"}]}", "test", 10, 10));

        when(aiReasoningProvider.generateStructuredJson(eq("claim_extraction"), anyString(), anyString(), anyString(), any(), any()))
                .thenReturn(new AiReasoningProvider.AiCompletion("""
                        {
                          "detectedLanguage": "en",
                          "claims": [{
                            "originalClaim": "NASA confirmed Artemis II lunar flyby preparations.",
                            "normalizedClaim": "NASA confirmed Artemis II lunar flyby preparations",
                            "claimType": "FACTUAL",
                            "claimDate": "2026-01-15",
                            "entities": {"people":[],"organizations":["NASA"],"locations":["Moon"],"dates":["2026"],"quantities":[]},
                            "searchQueries": ["NASA Artemis II lunar flyby"]
                          }]
                        }
                        """, "gemini-2.0-flash", 80, 40));

        when(aiReasoningProvider.generateStructuredJson(eq("claim_verification"), anyString(), anyString(), anyString(), any(), any()))
                .thenReturn(new AiReasoningProvider.AiCompletion("""
                        {
                          "verdict": "SUPPORTED",
                          "explanation": "Official NASA mission update corroborates Artemis II preparations.",
                          "supportingEvidenceIds": ["EV-1"],
                          "contradictingEvidenceIds": [],
                          "evidenceLimitations": "Corroborated by primary agency source."
                        }
                        """, "gemini-2.0-flash", 110, 45));

        String ownerToken = registerAndGetToken("owner_user", "owner@truthlens.test");
        String otherToken = registerAndGetToken("other_user", "other@truthlens.test");

        MvcResult submitRes = mockMvc.perform(post("/api/v1/analyses")
                        .header("Authorization", "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"text\":\"NASA confirmed Artemis II lunar flyby preparations in a recent mission bulletin.\"}"))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.data.currentStage").value("QUEUED"))
                .andReturn();

        long analysisId = objectMapper.readTree(submitRes.getResponse().getContentAsString())
                .path("data").path("analysisId").asLong();

        // Repeated submission of the same active text must reuse the existing job, not spend API quota twice.
        MvcResult duplicateSubmit = mockMvc.perform(post("/api/v1/analyses")
                        .header("Authorization", "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"text\":\"NASA confirmed Artemis II lunar flyby preparations in a recent mission bulletin.\"}"))
                .andExpect(status().isAccepted())
                .andReturn();
        assertEquals(analysisId, objectMapper.readTree(duplicateSubmit.getResponse().getContentAsString())
                .path("data").path("analysisId").asLong());

        assertEquals("COMPLETED", waitForCompletion(ownerToken, analysisId));

        // Complete report endpoint
        mockMvc.perform(get("/api/v1/analyses/" + analysisId)
                        .header("Authorization", "Bearer " + ownerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.overallVerdict").value("SUPPORTED"))
                .andExpect(jsonPath("$.data.totalClaims").value(1))
                .andExpect(jsonPath("$.data.claims[0].verdict").value("SUPPORTED"))
                .andExpect(jsonPath("$.data.claims[0].supportingEvidenceIds", hasSize(1)))
                .andExpect(jsonPath("$.data.claims[0].evidence[0].url").value("https://www.nasa.gov/mission/artemis-2"))
                .andExpect(jsonPath("$.data.events[*].stage", hasItems("QUEUED", "EXTRACTING_CLAIMS", "RETRIEVING_EVIDENCE", "RANKING_EVIDENCE", "VERIFYING_CLAIMS", "GENERATING_REPORT", "COMPLETED")));

        // Claims & evidence endpoints
        mockMvc.perform(get("/api/v1/analyses/" + analysisId + "/claims")
                        .header("Authorization", "Bearer " + ownerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data", hasSize(1)));

        mockMvc.perform(get("/api/v1/analyses/" + analysisId + "/evidence")
                        .header("Authorization", "Bearer " + ownerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data", hasSize(1)));

        // Another user is forbidden from accessing owner's report/status/claims/evidence
        mockMvc.perform(get("/api/v1/analyses/" + analysisId)
                        .header("Authorization", "Bearer " + otherToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/analyses/" + analysisId + "/status")
                        .header("Authorization", "Bearer " + otherToken))
                .andExpect(status().isForbidden());
    }

    @Test
    void failedAnalysisCanBeRetriedSuccessfully() throws Exception {
        when(factCheckProvider.providerId()).thenReturn("google_fact_check");
        when(factCheckProvider.searchClaims(anyString(), anyString())).thenReturn(List.of());
        when(evidenceSearchProvider.providerId()).thenReturn("tavily");
        when(evidenceSearchProvider.search(anyString(), anyInt())).thenReturn(List.of());

        when(aiReasoningProvider.generateStructuredJson(eq("claim_extraction"), anyString(), anyString(), anyString(), any(), any()))
                .thenThrow(new RuntimeException("Simulated Gemini outage"))
                .thenReturn(new AiReasoningProvider.AiCompletion("""
                        {
                          "detectedLanguage": "en",
                          "claims": [{
                            "originalClaim": "Local bridge opened after inspection.",
                            "normalizedClaim": "Local bridge opened after inspection",
                            "claimType": "FACTUAL",
                            "entities": {"people":[],"organizations":[],"locations":[],"dates":[],"quantities":[]},
                            "searchQueries": ["Local bridge opened inspection"]
                          }]
                        }
                        """, "gemini-2.0-flash", 50, 30));

        String token = registerAndGetToken("retry_user", "retry@truthlens.test");

        MvcResult submitRes = mockMvc.perform(post("/api/v1/analyses")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"text\":\"Local bridge opened after inspection earlier this morning.\"}"))
                .andExpect(status().isAccepted())
                .andReturn();

        long analysisId = objectMapper.readTree(submitRes.getResponse().getContentAsString())
                .path("data").path("analysisId").asLong();

        assertEquals("FAILED", waitForCompletion(token, analysisId));

        mockMvc.perform(post("/api/v1/analyses/" + analysisId + "/retry")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.data.currentStage").value("QUEUED"));

        assertEquals("COMPLETED", waitForCompletion(token, analysisId));

        // With no evidence retrieved, verdict must be INSUFFICIENT_EVIDENCE (never CONTRADICTED)
        MvcResult reportRes = mockMvc.perform(get("/api/v1/analyses/" + analysisId)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode report = objectMapper.readTree(reportRes.getResponse().getContentAsString()).path("data");
        assertEquals("INSUFFICIENT_EVIDENCE", report.path("overallVerdict").asText());
        assertEquals("INSUFFICIENT_EVIDENCE", report.path("claims").get(0).path("verdict").asText());
    }
}

