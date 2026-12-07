package ai.truthlens.util;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Locale;

public final class TextNormalizer {

    private TextNormalizer() {}

    public static String normalizeForHash(String text) {
        if (text == null) {
            return "";
        }
        return text.trim()
                .replaceAll("\\s+", " ")
                .toLowerCase(Locale.ROOT);
    }

    public static String sha256Hex(String input) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(input.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 unavailable", ex);
        }
    }

    /**
     * Wraps untrusted user or retrieved web content inside explicit delimiters and neutralizes
     * closing delimiter tags to reduce prompt-injection risk.
     */
    public static String isolateUntrustedContent(String tag, String untrustedText) {
        String safeTag = tag.replaceAll("[^a-zA-Z0-9_-]", "");
        String sanitized = untrustedText == null ? "" : untrustedText
                .replace("</" + safeTag + ">", "[/" + safeTag + "]")
                .replace("<" + safeTag + ">", "[" + safeTag + "]");
        return "<" + safeTag + ">\n" + sanitized + "\n</" + safeTag + ">";
    }
}

