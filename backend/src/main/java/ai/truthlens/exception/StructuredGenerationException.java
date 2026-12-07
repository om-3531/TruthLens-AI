package ai.truthlens.exception;

import org.springframework.http.HttpStatus;

/** A sanitized provider-reported output validation failure; never contains provider content. */
public class StructuredGenerationException extends TruthLensException {
    public StructuredGenerationException() {
        super(HttpStatus.BAD_GATEWAY, "EXTERNAL_SERVICE_ERROR", "Groq returned HTTP 400 (code json_validate_failed)");
    }
}
