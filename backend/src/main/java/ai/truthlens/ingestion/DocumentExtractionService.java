package ai.truthlens.ingestion;

import ai.truthlens.exception.DomainExceptions;
import ai.truthlens.exception.TruthLensException;
import ai.truthlens.validation.FileUploadValidator;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.encryption.InvalidPasswordException;
import org.apache.pdfbox.text.PDFTextStripper;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;
import java.awt.image.BufferedImage;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.*;

@Service
public class DocumentExtractionService {
    private static final int MAX_PAGES = 20, MAX_TEXT = 100_000, MAX_DIMENSION = 7000;
    private static final long MAX_PIXELS = 20_000_000L;
    private final Semaphore ocrSlots = new Semaphore(2);
    private final FileUploadValidator validator;
    public DocumentExtractionService(FileUploadValidator validator) { this.validator = validator; }

    private static String safeFilename(MultipartFile file) {
        String name = file.getOriginalFilename();
        if (name == null) return "upload";
        name = name.replace('\\', '/'); name = name.substring(name.lastIndexOf('/') + 1);
        name = name.replaceAll("[\\p{Cntrl}]", "");
        return name.isBlank() ? "upload" : name.substring(0, Math.min(name.length(), 180));
    }

    public IngestionPreview pdf(MultipartFile file) {
        validator.validatePdf(file);
        try (PDDocument doc = Loader.loadPDF(file.getBytes())) {
            if (doc.isEncrypted()) throw DomainExceptions.badRequest("Encrypted PDFs are not supported");
            if (doc.getNumberOfPages() > MAX_PAGES) throw DomainExceptions.badRequest("PDF exceeds the 20-page limit");
            StringBuilder text = new StringBuilder(); List<String> pages = new ArrayList<>();
            for (int i = 1; i <= doc.getNumberOfPages(); i++) {
                PDFTextStripper stripper = new PDFTextStripper(); stripper.setStartPage(i); stripper.setEndPage(i);
                StringWriter page = new StringWriter() {
                    private void check(int len) { if (getBuffer().length() + len > MAX_TEXT) throw DomainExceptions.badRequest("Extracted PDF text exceeds the preview limit"); }
                    @Override public void write(String s, int off, int len) { check(len); super.write(s, off, len); }
                    @Override public void write(char[] chars, int off, int len) { check(len); super.write(chars, off, len); }
                    @Override public void write(int character) { check(1); super.write(character); }
                };
                stripper.writeText(doc, page);
                String part = page.toString().trim();
                if (!part.isEmpty()) { if (text.length() + part.length() > MAX_TEXT) throw DomainExceptions.badRequest("Extracted PDF text exceeds the preview limit"); text.append(part).append('\n'); pages.add("Page " + i); }
            }
            if (text.toString().isBlank()) throw DomainExceptions.badRequest("No selectable text found. Scanned PDF OCR is not supported yet.");
            List<String> warnings = new ArrayList<>(List.of("PDF text extraction may omit images, tables or scanned pages; review the preview."));
            if (pages.size() < doc.getNumberOfPages()) warnings.add("Some pages contained no selectable text; scanned-page OCR is not available.");
            if (text.length() > 15000) warnings.add("Text exceeds the verification limit; edit it to 15,000 characters or fewer.");
            return new IngestionPreview("PDF", text.toString().trim(), null, safeFilename(file), null, null, null,
                    LanguageHint.detect(text.toString()), Instant.now(), warnings, pages);
        } catch (TruthLensException ex) { throw ex; }
        catch (InvalidPasswordException ex) { throw DomainExceptions.badRequest("Encrypted PDFs are not supported"); }
        catch (Exception ex) { throw DomainExceptions.badRequest("PDF is invalid, corrupted or could not be read"); }
    }

    public IngestionPreview image(MultipartFile file, String language) {
        validator.validateImage(file);
        String ocrLanguage = switch (language == null ? "en" : language) {
            case "en" -> "eng"; case "hi" -> "hin"; case "mr" -> "mar";
            default -> throw DomainExceptions.badRequest("Choose English, Hindi or Marathi for OCR");
        };
        if (!ocrSlots.tryAcquire()) throw DomainExceptions.rateLimited("OCR is busy. Please retry shortly.");
        Path tempDir = null, imagePath = null;
        ExecutorService readerPool = Executors.newSingleThreadExecutor(); Process process = null;
        try (InputStream raw = file.getInputStream(); ImageInputStream input = ImageIO.createImageInputStream(raw)) {
            if (input == null) throw DomainExceptions.badRequest("Image could not be decoded");
            Iterator<ImageReader> readers = ImageIO.getImageReaders(input);
            if (!readers.hasNext()) throw DomainExceptions.badRequest("Image format is not supported");
            ImageReader reader = readers.next(); BufferedImage image;
            try {
                reader.setInput(input, true, true); int width = reader.getWidth(0), height = reader.getHeight(0);
                if (width <= 0 || height <= 0 || width > MAX_DIMENSION || height > MAX_DIMENSION || (long)width * height > MAX_PIXELS)
                    throw DomainExceptions.badRequest("Image dimensions exceed the safe limit");
                image = reader.read(0);
                if (image == null) throw DomainExceptions.badRequest("Image could not be decoded");
            } finally { reader.dispose(); }
            tempDir = Files.createTempDirectory("truthlens-ocr-"); imagePath = tempDir.resolve("input.png");
            if (!ImageIO.write(image, "png", imagePath.toFile())) throw DomainExceptions.badRequest("Image could not be decoded");
            ProcessBuilder builder = new ProcessBuilder("tesseract", imagePath.toString(), "stdout", "-l", ocrLanguage);
            builder.redirectError(ProcessBuilder.Redirect.DISCARD); builder.environment().put("OMP_THREAD_LIMIT", "1");
            process = builder.start(); Process active = process;
            Future<byte[]> output = readerPool.submit(() -> { try (InputStream in = active.getInputStream()) { return in.readNBytes(MAX_TEXT * 4 + 1); } });
            if (!process.waitFor(30, TimeUnit.SECONDS)) { process.destroyForcibly(); throw DomainExceptions.badRequest("OCR timed out"); }
            byte[] bytes = output.get(5, TimeUnit.SECONDS);
            if (process.exitValue() != 0) throw DomainExceptions.badRequest("OCR failed; the selected language data may be unavailable");
            if (bytes.length > MAX_TEXT * 4) throw DomainExceptions.badRequest("OCR output exceeds the preview limit");
            String text = new String(bytes, StandardCharsets.UTF_8).trim();
            if (text.isBlank()) throw DomainExceptions.badRequest("OCR could not read text from this image");
            if (text.length() > MAX_TEXT) throw DomainExceptions.badRequest("OCR output exceeds the preview limit");
            List<String> warnings = new ArrayList<>(List.of("OCR can misread text; correct the preview. This does not detect image manipulation."));
            if (text.length() > 15000) warnings.add("Text exceeds the verification limit; edit it to 15,000 characters or fewer.");
            return new IngestionPreview("IMAGE", text, null, safeFilename(file), null, null, null, LanguageHint.detect(text), Instant.now(), warnings, List.of());
        } catch (TruthLensException ex) { throw ex; }
        catch (InterruptedException ex) { Thread.currentThread().interrupt(); throw DomainExceptions.badRequest("OCR was interrupted"); }
        catch (IOException ex) { throw DomainExceptions.badRequest("Image could not be decoded or local OCR is unavailable"); }
        catch (Exception ex) { throw DomainExceptions.badRequest("OCR could not process this image"); }
        finally {
            if (process != null && process.isAlive()) process.destroyForcibly();
            readerPool.shutdownNow();
            try { if (imagePath != null) Files.deleteIfExists(imagePath); if (tempDir != null) Files.deleteIfExists(tempDir); }
            catch (IOException ignored) { /* Best effort; do not expose local paths. */ }
            ocrSlots.release();
        }
    }
}
