package ai.truthlens;

import ai.truthlens.ai.*;
import ai.truthlens.config.TruthLensProperties;
import ai.truthlens.exception.DomainExceptions;
import ai.truthlens.exception.TruthLensException;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class SelectedAiReasoningProviderTest {
    private TruthLensProperties config(boolean enabled, String provider, String fallback) {
        return new TruthLensProperties(null, null, new TruthLensProperties.Ai(
                new TruthLensProperties.Ai.Gemini("", "", "", 30), null, provider, enabled, fallback), null, null);
    }
    @Test
    void fallbackRequiresExplicitEnablement() {
        var gemini = mock(GeminiAiReasoningProvider.class);
        var groq = mock(GroqAiReasoningProvider.class);
        when(gemini.generateStructuredJson(any(), any(), any(), any(), any(), any()))
                .thenThrow(DomainExceptions.externalFailure("unavailable"));
        when(groq.isConfigured()).thenReturn(true);
        when(groq.generateStructuredJson(any(), any(), any(), any(), any(), any()))
                .thenReturn(new AiReasoningProvider.AiCompletion("{}", "model", 1, 1));
        var disabled = new SelectedAiReasoningProvider(config(false, "gemini", "groq"), gemini, groq);
        assertThrows(TruthLensException.class, () -> disabled.generateStructuredJson("x", "i", "p", "{}", 1L, 1L));
        verifyNoInteractions(groq);
        var enabled = new SelectedAiReasoningProvider(config(true, "gemini", "groq"), gemini, groq);
        assertEquals("model", enabled.generateStructuredJson("x", "i", "p", "{}", 1L, 1L).modelName());
    }
}
