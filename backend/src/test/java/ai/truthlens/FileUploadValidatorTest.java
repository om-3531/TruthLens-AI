package ai.truthlens;

import ai.truthlens.exception.TruthLensException;
import ai.truthlens.validation.FileUploadValidator;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;

import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

class FileUploadValidatorTest {

    private final FileUploadValidator validator = new FileUploadValidator();

    @Test
    void acceptsValidSignaturesAndRejectsSpoofedPayloads() {
        byte[] pngBytes = new byte[]{(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A, 0x00};
        MockMultipartFile validPng = new MockMultipartFile("file", "shot.png", "image/png", pngBytes);
        assertDoesNotThrow(() -> validator.validateImage(validPng));

        MockMultipartFile spoofedPng = new MockMultipartFile(
                "file", "evil.png", "image/png", "<script>alert(1)</script>".getBytes(StandardCharsets.UTF_8)
        );
        assertThrows(TruthLensException.class, () -> validator.validateImage(spoofedPng));

        MockMultipartFile validPdf = new MockMultipartFile(
                "file", "report.pdf", "application/pdf", "%PDF-1.7\n...".getBytes(StandardCharsets.UTF_8)
        );
        assertDoesNotThrow(() -> validator.validatePdf(validPdf));

        MockMultipartFile spoofedPdf = new MockMultipartFile(
                "file", "fake.pdf", "application/pdf", "not a pdf".getBytes(StandardCharsets.UTF_8)
        );
        assertThrows(TruthLensException.class, () -> validator.validatePdf(spoofedPdf));
    }
}

