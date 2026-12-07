package ai.truthlens.controller;

import ai.truthlens.dto.AnalysisDtos.*;
import ai.truthlens.dto.ApiResponse;
import ai.truthlens.security.UserPrincipal;
import ai.truthlens.service.AnalysisService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/analyses")
@Tag(name = "Verification Analyses", description = "Evidence-based claim verification pipeline endpoints")
public class AnalysisController {

    private final AnalysisService analysisService;

    public AnalysisController(AnalysisService analysisService) {
        this.analysisService = analysisService;
    }

    @PostMapping
    @Operation(summary = "Submit news text for asynchronous evidence-based verification")
    public ResponseEntity<ApiResponse<AnalysisSubmissionResponse>> submit(
            @AuthenticationPrincipal UserPrincipal principal,
            @Valid @RequestBody SubmitAnalysisRequest request
    ) {
        AnalysisSubmissionResponse response = analysisService.submitTextAnalysis(principal.getId(), request);
        return ResponseEntity.status(HttpStatus.ACCEPTED)
                .body(ApiResponse.ok("Verification queued", response));
    }

    @GetMapping("/{id}/status")
    @Operation(summary = "Get current processing status and persisted stage events for an analysis")
    public ResponseEntity<ApiResponse<AnalysisStatusResponse>> status(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable Long id
    ) {
        return ResponseEntity.ok(ApiResponse.ok(analysisService.getStatus(id, principal.getId())));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Retrieve a complete evidence-grounded verification report")
    public ResponseEntity<ApiResponse<VerificationReportResponse>> report(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable Long id
    ) {
        return ResponseEntity.ok(ApiResponse.ok(analysisService.getReport(id, principal.getId())));
    }

    @GetMapping("/{id}/claims")
    @Operation(summary = "Retrieve individual extracted claims and verdicts for an analysis")
    public ResponseEntity<ApiResponse<List<ClaimVerificationDto>>> claims(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable Long id
    ) {
        return ResponseEntity.ok(ApiResponse.ok(analysisService.getClaims(id, principal.getId())));
    }

    @GetMapping("/{id}/evidence")
    @Operation(summary = "Retrieve deduplicated external evidence sources associated with an analysis")
    public ResponseEntity<ApiResponse<List<EvidenceItemDto>>> evidence(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable Long id
    ) {
        return ResponseEntity.ok(ApiResponse.ok(analysisService.getEvidence(id, principal.getId())));
    }

    @PostMapping("/{id}/retry")
    @Operation(summary = "Retry a failed verification analysis")
    public ResponseEntity<ApiResponse<AnalysisSubmissionResponse>> retry(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable Long id
    ) {
        AnalysisSubmissionResponse response = analysisService.retryAnalysis(id, principal.getId());
        return ResponseEntity.status(HttpStatus.ACCEPTED)
                .body(ApiResponse.ok("Verification re-queued", response));
    }
}

