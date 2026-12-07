package ai.truthlens;

import ai.truthlens.exception.TruthLensException;
import ai.truthlens.validation.UrlSecurityValidator;
import org.junit.jupiter.api.Test;

import java.net.InetAddress;
import java.net.URI;

import static org.junit.jupiter.api.Assertions.*;

class UrlSecurityValidatorTest {

    @Test
    void blocksPrivateLoopbackMetadataAndUnsafeSchemes() {
        UrlSecurityValidator validator = new UrlSecurityValidator(host -> switch (host) {
            case "public.example.org" -> new InetAddress[]{InetAddress.getByAddress(new byte[]{(byte) 93, (byte) 184, (byte) 216, 34})};
            case "internal-rebind.example" -> new InetAddress[]{InetAddress.getByAddress(new byte[]{10, 0, 0, 5})};
            default -> new InetAddress[]{InetAddress.getByName("127.0.0.1")};
        });

        assertThrows(TruthLensException.class, () -> validator.validateExternalUrl("file:///etc/passwd"));
        assertThrows(TruthLensException.class, () -> validator.validateExternalUrl("http://localhost:8080/admin"));
        assertThrows(TruthLensException.class, () -> validator.validateExternalUrl("http://127.0.0.1/secret"));
        assertThrows(TruthLensException.class, () -> validator.validateExternalUrl("http://169.254.169.254/latest/meta-data"));
        assertThrows(TruthLensException.class, () -> validator.validateExternalUrl("http://metadata.google.internal/"));
        assertThrows(TruthLensException.class, () -> validator.validateExternalUrl("https://user:pass@public.example.org/news"));
        assertThrows(TruthLensException.class, () -> validator.validateExternalUrl("https://internal-rebind.example/article"));

        URI valid = validator.validateExternalUrl("https://public.example.org/world/article-1");
        assertEquals("https", valid.getScheme());
        assertEquals("public.example.org", valid.getHost());
    }
}

