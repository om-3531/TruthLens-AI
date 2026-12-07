package ai.truthlens.ingestion;

import java.time.Instant;
import java.util.List;

/** Previewed text is untrusted and is never sent to an AI provider by extraction. */
public record IngestionPreview(String inputType, String text, String sourceUrl, String filename,
        String title, String author, String publishedAt, String detectedLanguage,
        Instant extractedAt, List<String> warnings, List<String> pageReferences) {}
