package ai.truthlens;

import ai.truthlens.config.TruthLensProperties;
import ai.truthlens.security.RateLimitingFilter;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class RateLimitingFilterTest {

    @Test
    @SuppressWarnings("unchecked")
    void enforcesPerBucketRateLimitAndReturns429() throws Exception {
        TruthLensProperties props = new TruthLensProperties(
                new TruthLensProperties.Security(
                        new TruthLensProperties.Security.Jwt("x".repeat(32), 900000, 604800000),
                        new TruthLensProperties.Security.Cors(List.of("*"))
                ),
                new TruthLensProperties.RateLimit(true, false, 20, 2, 10),
                new TruthLensProperties.Ai(new TruthLensProperties.Ai.Gemini("", "gemini-2.0-flash", "https://example.test", 30)),
                new TruthLensProperties.Evidence(
                        new TruthLensProperties.Evidence.FactCheck("", "https://example.test", 15, 5),
                        new TruthLensProperties.Evidence.Search("tavily", "", "https://example.test", "basic", 15),
                        24
                ),
                new TruthLensProperties.Pipeline(20, 15000, 6, 2, 8, 1, 10)
        );
        ObjectProvider<StringRedisTemplate> emptyProvider = mock(ObjectProvider.class);
        when(emptyProvider.getIfAvailable()).thenReturn(null);

        ObjectMapper mapper = new ObjectMapper().registerModule(new JavaTimeModule());
        RateLimitingFilter filter = new RateLimitingFilter(props, emptyProvider, mapper);

        // Two POST /api/v1/analyses succeed, 3rd gets 429
        for (int i = 0; i < 3; i++) {
            MockHttpServletRequest req = new MockHttpServletRequest("POST", "/api/v1/analyses");
            req.setRemoteAddr("10.1.2.3");
            MockHttpServletResponse res = new MockHttpServletResponse();
            filter.doFilter(req, res, new MockFilterChain());
            assertEquals(i < 2 ? 200 : 429, res.getStatus());
        }

        // GET /api/v1/analyses/1/status uses general bucket (limit 10), not analysis-submit (limit 2)
        MockHttpServletRequest statusReq = new MockHttpServletRequest("GET", "/api/v1/analyses/1/status");
        statusReq.setRemoteAddr("10.1.2.3");
        MockHttpServletResponse statusRes = new MockHttpServletResponse();
        filter.doFilter(statusReq, statusRes, new MockFilterChain());
        assertEquals(200, statusRes.getStatus());
    }
}

