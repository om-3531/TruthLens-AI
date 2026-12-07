package ai.truthlens;

import ai.truthlens.ai.GroqAiReasoningProvider;
import ai.truthlens.config.TruthLensProperties;
import ai.truthlens.exception.TruthLensException;
import ai.truthlens.exception.DomainExceptions;
import ai.truthlens.integration.ResilientHttpExecutor;
import ai.truthlens.integration.GroqQuotaManager;
import ai.truthlens.service.ApiUsageService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class GroqProviderTest {
    private TruthLensProperties config(String key, String model) {
        return new TruthLensProperties(null, null,
                new TruthLensProperties.Ai(new TruthLensProperties.Ai.Gemini("", "", "", 30),
                        new TruthLensProperties.Ai.Groq(key, model, "https://example.test/openai/v1", 10),
                        "groq", false, ""), null, null);
    }
    @Test
    void sendsJsonModeAndParsesUsage() throws Exception {
        var executor = mock(ResilientHttpExecutor.class);
        @SuppressWarnings("unchecked") HttpResponse<String> response = mock(HttpResponse.class);
        when(response.body()).thenReturn("{\"model\":\"actual-model\",\"choices\":[{\"message\":{\"content\":\"{\\\"ok\\\":true}\"}}],\"usage\":{\"prompt_tokens\":3,\"completion_tokens\":4}}");
        when(executor.execute(eq("Groq"), any(HttpRequest.class), anyString(), anyLong())).thenReturn(response);
        var provider = new GroqAiReasoningProvider(config("test-key", "test-model"), executor, new ObjectMapper(), mock(ApiUsageService.class), mock(GroqQuotaManager.class));
        var result = provider.generateStructuredJson("test", "instruction", "payload", "{}", 1L, 2L);
        assertEquals("actual-model", result.modelName());
        assertEquals(3, result.promptTokens());
        var request = org.mockito.ArgumentCaptor.forClass(HttpRequest.class);
        verify(executor).execute(eq("Groq"), request.capture(), eq("test"), eq(2L));
        assertEquals("https://example.test/openai/v1/chat/completions", request.getValue().uri().toString());
    }
    @Test
    void rejectsMissingConfigAndInvalidJson() {
        var executor = mock(ResilientHttpExecutor.class);
        var provider = new GroqAiReasoningProvider(config("", ""), executor, new ObjectMapper(), mock(ApiUsageService.class), mock(GroqQuotaManager.class));
        assertThrows(TruthLensException.class, () -> provider.generateStructuredJson("x", "", "", "{}", null, null));
        @SuppressWarnings("unchecked") HttpResponse<String> response = mock(HttpResponse.class);
        when(response.body()).thenReturn("{\"choices\":[{\"message\":{\"content\":\"not json\"}}]}");
        when(executor.execute(anyString(), any(), anyString(), isNull())).thenReturn(response);
        var configured = new GroqAiReasoningProvider(config("key", "model"), executor, new ObjectMapper(), mock(ApiUsageService.class), mock(GroqQuotaManager.class));
        assertThrows(TruthLensException.class, () -> configured.generateStructuredJson("x", "", "", "{}", null, null));
    }
    @Test
    void propagatesUnsupportedModelAndRateLimitWithoutFabricatingOutput() {
        var executor = mock(ResilientHttpExecutor.class);
        var provider = new GroqAiReasoningProvider(config("key", "unsupported"), executor, new ObjectMapper(), mock(ApiUsageService.class), mock(GroqQuotaManager.class));
        when(executor.execute(anyString(), any(), anyString(), isNull()))
                .thenThrow(DomainExceptions.externalFailure("Groq returned HTTP 404"))
                .thenThrow(DomainExceptions.rateLimited("Groq rate limit exceeded"));
        assertEquals("EXTERNAL_SERVICE_ERROR", assertThrows(TruthLensException.class,
                () -> provider.generateStructuredJson("x", "", "", "{}", null, null)).getErrorCode());
        assertEquals("RATE_LIMIT_EXCEEDED", assertThrows(TruthLensException.class,
                () -> provider.generateStructuredJson("x", "", "", "{}", null, null)).getErrorCode());
    }

    @Test
    void rejectsTruncatedCompletionAndRecordsReportedTokenUsage() {
        var executor = mock(ResilientHttpExecutor.class);
        var usage = mock(ApiUsageService.class);
        @SuppressWarnings("unchecked") HttpResponse<String> response = mock(HttpResponse.class);
        when(response.body()).thenReturn("{\"choices\":[{\"finish_reason\":\"length\",\"message\":{\"content\":\"{\\\"ok\\\":true}\"}}],\"usage\":{\"prompt_tokens\":1199,\"completion_tokens\":2048,\"completion_tokens_details\":{\"reasoning_tokens\":1800}}}");
        when(executor.execute(eq("Groq"), any(), eq("assessment"), eq(2L))).thenReturn(response);
        var provider = new GroqAiReasoningProvider(config("key", "model"), executor, new ObjectMapper(), usage, mock(GroqQuotaManager.class));
        var error = assertThrows(TruthLensException.class,
                () -> provider.generateStructuredJson("assessment", "", "", "{}", 1L, 2L));
        assertTrue(error.getMessage().contains("completion limit"));
        verify(usage).record(eq(1L), eq(2L), eq("groq"), eq("assessment"), eq("model"),
                eq(1199), eq(2048), anyLong(), eq(false), eq("EXTERNAL_SERVICE_ERROR"));
    }
}
