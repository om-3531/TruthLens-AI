package ai.truthlens.controller;

import ai.truthlens.dto.ApiResponse;
import ai.truthlens.ingestion.ArticleExtractionService;
import ai.truthlens.ingestion.DocumentExtractionService;
import ai.truthlens.ingestion.IngestionPreview;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/v1/ingestion")
public class IngestionController {
    private final ArticleExtractionService articles;
    private final DocumentExtractionService documents;
    public IngestionController(ArticleExtractionService articles, DocumentExtractionService documents) { this.articles = articles; this.documents = documents; }
    public record UrlRequest(@NotBlank @Size(max=2048) String url) {}
    @PostMapping("/url") public ApiResponse<IngestionPreview> url(@Valid @RequestBody UrlRequest input) { return ApiResponse.ok(articles.extract(input.url())); }
    @PostMapping("/image") public ApiResponse<IngestionPreview> image(@RequestParam("file") MultipartFile file, @RequestParam(defaultValue="en") String language) { return ApiResponse.ok(documents.image(file, language)); }
    @PostMapping("/pdf") public ApiResponse<IngestionPreview> pdf(@RequestParam("file") MultipartFile file) { return ApiResponse.ok(documents.pdf(file)); }
}
