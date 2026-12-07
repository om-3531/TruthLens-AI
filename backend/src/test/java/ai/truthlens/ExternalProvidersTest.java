package ai.truthlens;

import ai.truthlens.ai.GeminiAiReasoningProvider;
import ai.truthlens.config.TruthLensProperties;
import ai.truthlens.evidence.GoogleFactCheckProvider;
import ai.truthlens.evidence.TavilySearchProvider;
import ai.truthlens.exception.TruthLensException;
import ai.truthlens.integration.ResilientHttpExecutor;
import ai.truthlens.service.ApiUsageService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.net.http.HttpClient;
import java.net.http.HttpHeaders;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class ExternalProvidersTest {

    private TruthLensProperties configuredProps() {
        return new TruthLensProperties(
                new TruthLensProperties.Security(
                        new TruthLensProperties.Security.Jwt("x".repeat(32), 900000, 604800000),
                        new TruthLensProperties.Security.Cors(List.of("*"))
                ),
                new TruthLensProperties.RateLimit(false, false, 20, 15, 120),
                new TruthLensProperties.Ai(new TruthLensProperties.Ai.Gemini("test-gemini-key", "gemini-2.0-flash", "https://gemini.test/v1beta", 10)),
                new TruthLensProperties.Evidence(
                        new TruthLensProperties.Evidence.FactCheck("test-fc-key", "https://fc.test/v1alpha1", 10, 5),
                        new TruthLensProperties.Evidence.Search("tavily", "test-tavily-key", "https://tavily.test", "basic", 10),
                        24
                ),
                new TruthLensProperties.Pipeline(20, 15000, 6, 2, 8, 2, 1)
        );
    }

    @SuppressWarnings("unchecked")
    private HttpResponse<String> mockResponse(int status, String body) {
        HttpResponse<String> resp = mock(HttpResponse.class);
        when(resp.statusCode()).thenReturn(status);
        when(resp.body()).thenReturn(body);
        when(resp.headers()).thenReturn(HttpHeaders.of(Map.of(), (a, b) -> true));
        return resp;
    }

    @Test
    @SuppressWarnings("unchecked")
    void geminiRetriesOn429AndUsesHeaderWithoutKeyInUrl() throws Exception {
        HttpClient mockHttp = mock(HttpClient.class);
        HttpResponse<String> rateLimited = mockResponse(429, "{}");
        HttpResponse<String> success = mockResponse(200, """
                {
                  "candidates": [{"content": {"parts": [{"text": "{\\"ok\\":true}"}]}}],
                  "usageMetadata": {"promptTokenCount": 40, "candidatesTokenCount": 12}
                }
                """);

        when(mockHttp.send(any(HttpRequest.class), any(HttpResponse.BodyHandler.class)))
                .thenReturn(rateLimited)
                .thenReturn(success);

        ResilientHttpExecutor executor = new ResilientHttpExecutor(mockHttp, 2, 1);
        ApiUsageService usageService = mock(ApiUsageService.class);
        GeminiAiReasoningProvider provider = new GeminiAiReasoningProvider(
                configuredProps(), executor, new ObjectMapper(), usageService);

        var completion = provider.generateStructuredJson("test_op", "sys", "user", null, 1L, 2L);

        assertEquals("{\"ok\":true}", completion.jsonText());
        assertEquals(40, completion.promptTokens());
        assertEquals(12, completion.completionTokens());
        verify(mockHttp, times(2)).send(argThat(req ->
                req.headers().firstValue("x-goog-api-key").orElse("").equals("test-gemini-key")
                        && !req.uri().toString().contains("test-gemini-key")
        ), any());
        verify(usageService).record(eq(1L), eq(2L), eq("gemini"), eq("test_op"),
                eq("gemini-2.0-flash"), eq(40), eq(12), anyLong(), eq(true), isNull());
    }

    @Test
    @SuppressWarnings("unchecked")
    void geminiThrowsRateLimitedAfterExhaustingRetries() throws Exception {
        HttpClient mockHttp = mock(HttpClient.class);
        HttpResponse<String> rateLimited = mockResponse(429, "{}");
        when(mockHttp.send(any(HttpRequest.class), any(HttpResponse.BodyHandler.class)))
                .thenReturn(rateLimited);

        ResilientHttpExecutor executor = new ResilientHttpExecutor(mockHttp, 1, 1);
        ApiUsageService usageService = mock(ApiUsageService.class);
        GeminiAiReasoningProvider provider = new GeminiAiReasoningProvider(
                configuredProps(), executor, new ObjectMapper(), usageService);

        TruthLensException ex = assertThrows(TruthLensException.class,
                () -> provider.generateStructuredJson("test_op", "sys", "user", null, 1L, 2L));
        assertEquals("RATE_LIMIT_EXCEEDED", ex.getErrorCode());
    }

    @Test
    @SuppressWarnings("unchecked")
    void googleFactCheckAndTavilyParseResponsesAndDegradeGracefully() throws Exception {
        HttpClient mockHttp = mock(HttpClient.class);
        HttpResponse<String> fcResponse = mockResponse(200, """
                {
                  "claims": [{
                    "text": "Claim A",
                    "claimant": "Social Post",
                    "claimReview": [{
                      "publisher": {"name": "FactCheckOrg", "site": "factcheck.org"},
                      "url": "https://factcheck.org/check-a",
                      "title": "Checking Claim A",
                      "reviewDate": "2026-01-10T00:00:00Z",
                      "textualRating": "False"
                    }]
                  }]
                }
                """);
        when(mockHttp.send(argThat(r -> r != null && r.uri().toString().contains("claims:search")), any(HttpResponse.BodyHandler.class)))
                .thenReturn(fcResponse);
        when(mockHttp.send(argThat(r -> r != null && r.uri().toString().contains("/search")), any(HttpResponse.BodyHandler.class)))
                .thenThrow(new IOException("Simulated network timeout"));

        ResilientHttpExecutor executor = new ResilientHttpExecutor(mockHttp, 0, 1);
        ApiUsageService usageService = mock(ApiUsageService.class);

        GoogleFactCheckProvider fcProvider = new GoogleFactCheckProvider(
                configuredProps(), executor, new ObjectMapper(), usageService);
        var matches = fcProvider.searchClaims("Claim A", "en");
        assertEquals(1, matches.size());
        assertEquals("False", matches.get(0).textualRating());

        TavilySearchProvider tavilyProvider = new TavilySearchProvider(
                configuredProps(), executor, new ObjectMapper(), usageService);
        var searchResults = tavilyProvider.search("Claim A", 5);
        assertTrue(searchResults.isEmpty()); // Degrades gracefully on timeout
        tavilyProvider.search("Claim A", 5, 42L, 43L);
        verify(usageService).record(eq(42L), eq(43L), eq("tavily"), eq("search"), isNull(),
                isNull(), isNull(), anyLong(), eq(false), eq("TAVILY_SEARCH_ERROR"));
    }

    @Test
    @SuppressWarnings("unchecked")
    void groqBadRequestExposesOnlyAllowlistedErrorCode() throws Exception {
        HttpClient http = mock(HttpClient.class);
        var badResponse = mockResponse(400, "{\"error\":{\"code\":\"json_validate_failed\",\"message\":\"sensitive provider content\"}}");
        when(http.send(any(HttpRequest.class), any(HttpResponse.BodyHandler.class)))
                .thenReturn(badResponse);
        var executor = new ResilientHttpExecutor(http, 0, 0);
        var request = HttpRequest.newBuilder(java.net.URI.create("https://example.test")).build();
        var error = assertThrows(TruthLensException.class, () -> executor.execute("Groq", request));
        assertTrue(error.getMessage().contains("json_validate_failed"));
        assertInstanceOf(ai.truthlens.exception.StructuredGenerationException.class, error);
        assertFalse(error.getMessage().contains("sensitive provider content"));
    }

    @Test
    @SuppressWarnings("unchecked")
    void longRetryAfterDoesNotCauseEarlyRetry() throws Exception {
        HttpClient http = mock(HttpClient.class);
        var response = mockResponse(429, "{}");
        when(response.headers()).thenReturn(HttpHeaders.of(Map.of("Retry-After", List.of("60")), (a, b) -> true));
        when(http.send(any(HttpRequest.class), any(HttpResponse.BodyHandler.class))).thenReturn(response);
        var executor = new ResilientHttpExecutor(http, 2, 1);
        var request = HttpRequest.newBuilder(java.net.URI.create("https://example.test")).build();
        var error = assertThrows(TruthLensException.class, () -> executor.execute("Groq", request));
        assertEquals("RATE_LIMIT_EXCEEDED", error.getErrorCode());
        verify(http, times(1)).send(any(HttpRequest.class), any(HttpResponse.BodyHandler.class));
    }

    @Test
    @SuppressWarnings("unchecked")
    void exhaustedGroqDailyRequestsAreNotRetried() throws Exception {
        HttpClient http = mock(HttpClient.class);
        var response = mockResponse(429, "{}");
        when(response.headers()).thenReturn(HttpHeaders.of(Map.of("x-ratelimit-remaining-requests", List.of("0")), (a, b) -> true));
        when(http.send(any(HttpRequest.class), any(HttpResponse.BodyHandler.class))).thenReturn(response);
        var error = assertThrows(TruthLensException.class, () -> new ResilientHttpExecutor(http, 2, 1)
                .execute("Groq", HttpRequest.newBuilder(java.net.URI.create("https://example.test")).build()));
        assertTrue(error.getMessage().contains("daily request allowance"));
        verify(http, times(1)).send(any(HttpRequest.class), any(HttpResponse.BodyHandler.class));
    }

    @Test
    @SuppressWarnings("unchecked")
    void groqTelemetryAllowsOnlySafeQuotaHeaderValues() throws Exception {
        HttpClient http = mock(HttpClient.class);
        var response = mockResponse(429, "sensitive-response-body");
        when(response.headers()).thenReturn(HttpHeaders.of(Map.of(
                "x-ratelimit-remaining-tokens", List.of("846"),
                "x-ratelimit-reset-tokens", List.of("7.66s"),
                "x-ratelimit-remaining-requests", List.of("sensitive-header"),
                "Retry-After", List.of("60")), (a, b) -> true));
        when(http.send(any(HttpRequest.class), any(HttpResponse.BodyHandler.class))).thenReturn(response);
        Logger logger = (Logger) LoggerFactory.getLogger(ResilientHttpExecutor.class);
        ListAppender<ILoggingEvent> appender = new ListAppender<>();
        appender.start();
        logger.addAppender(appender);
        try {
            var request = HttpRequest.newBuilder(java.net.URI.create("https://example.test"))
                    .header("Authorization", "Bearer sensitive-key").build();
            assertThrows(TruthLensException.class, () -> new ResilientHttpExecutor(http, 0, 0)
                    .execute("Groq", request, "claim_verification", 7L));
            String output = appender.list.stream().map(ILoggingEvent::getFormattedMessage)
                    .collect(java.util.stream.Collectors.joining("\n"));
            assertTrue(output.contains("remainingTokens=846"));
            assertTrue(output.contains("resetTokens=7.66s"));
            assertTrue(output.contains("remainingRequests=unavailable"));
            assertFalse(output.contains("sensitive-header"));
            assertFalse(output.contains("sensitive-key"));
            assertFalse(output.contains("sensitive-response-body"));
        } finally {
            logger.detachAppender(appender);
            appender.stop();
        }
    }
}
