package ai.truthlens.ingestion;

/** Script-based hint only; Hindi and Marathi share Devanagari and cannot be safely distinguished here. */
public final class LanguageHint {
    private LanguageHint() {}
    public static String detect(String text) {
        long devanagari = text.codePoints().filter(c -> c >= 0x0900 && c <= 0x097f).count();
        long latin = text.codePoints().filter(c -> (c >= 'A' && c <= 'Z') || (c >= 'a' && c <= 'z')).count();
        if (devanagari > 0) return "unknown";
        return latin >= 10 ? "en" : "unknown";
    }
}
