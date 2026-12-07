package ai.truthlens.validation;

import ai.truthlens.exception.DomainExceptions;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.util.Set;

/**
 * Validates uploaded image and PDF files using size caps, content types, and magic bytes.
 */
@Component
public class FileUploadValidator {

    public static final long MAX_FILE_BYTES = 10L * 1024 * 1024; // 10 MB

    private static final Set<String> IMAGE_TYPES = Set.of("image/png", "image/jpeg", "image/webp");
    private static final String PDF_TYPE = "application/pdf";

    public void validateImage(MultipartFile file) {
        validateBasic(file, IMAGE_TYPES, "Only PNG, JPEG, and WebP images are supported");
        byte[] header = readHeader(file, 12);
        if (!isPng(header) && !isJpeg(header) && !isWebp(header)) {
            throw DomainExceptions.badRequest("File signature does not match a valid PNG, JPEG, or WebP image");
        }
    }

    public void validatePdf(MultipartFile file) {
        validateBasic(file, Set.of(PDF_TYPE), "Only PDF documents are supported");
        byte[] header = readHeader(file, 5);
        if (!isPdf(header)) {
            throw DomainExceptions.badRequest("File signature does not match a valid PDF document");
        }
    }

    private void validateBasic(MultipartFile file, Set<String> allowedTypes, String typeMessage) {
        if (file == null || file.isEmpty()) {
            throw DomainExceptions.badRequest("Uploaded file is empty");
        }
        if (file.getSize() > MAX_FILE_BYTES) {
            throw DomainExceptions.badRequest("Uploaded file exceeds 10 MB limit");
        }
        String contentType = file.getContentType();
        if (contentType == null || !allowedTypes.contains(contentType.toLowerCase())) {
            throw DomainExceptions.badRequest(typeMessage);
        }
    }

    private byte[] readHeader(MultipartFile file, int length) {
        try (InputStream is = file.getInputStream()) {
            return is.readNBytes(length);
        } catch (IOException ex) {
            throw DomainExceptions.badRequest("Unable to read uploaded file bytes");
        }
    }

    private boolean isPng(byte[] b) {
        return b.length >= 8 && (b[0] & 0xFF) == 0x89 && b[1] == 'P' && b[2] == 'N' && b[3] == 'G';
    }

    private boolean isJpeg(byte[] b) {
        return b.length >= 3 && (b[0] & 0xFF) == 0xFF && (b[1] & 0xFF) == 0xD8 && (b[2] & 0xFF) == 0xFF;
    }

    private boolean isWebp(byte[] b) {
        return b.length >= 12 && b[0] == 'R' && b[1] == 'I' && b[2] == 'F' && b[3] == 'F'
                && b[8] == 'W' && b[9] == 'E' && b[10] == 'B' && b[11] == 'P';
    }

    private boolean isPdf(byte[] b) {
        return b.length >= 4 && b[0] == '%' && b[1] == 'P' && b[2] == 'D' && b[3] == 'F';
    }
}

