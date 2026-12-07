package ai.truthlens.controller;

import ai.truthlens.dto.ApiResponse;
import ai.truthlens.security.UserPrincipal;
import ai.truthlens.service.WorkspaceService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import java.time.LocalDate;

@RestController
@RequestMapping("/api/v1")
public class WorkspaceController {
    private final WorkspaceService workspace;
    public WorkspaceController(WorkspaceService workspace) { this.workspace = workspace; }

    @GetMapping("/dashboard")
    public ApiResponse<WorkspaceService.Dashboard> dashboard(@AuthenticationPrincipal UserPrincipal user) { return ApiResponse.ok(workspace.dashboard(user.getId())); }

    @GetMapping("/analyses")
    public ApiResponse<WorkspaceService.HistoryPage> history(@AuthenticationPrincipal UserPrincipal user,
            @RequestParam(defaultValue="0") int page, @RequestParam(defaultValue="10") int size,
            @RequestParam(required=false) String search, @RequestParam(required=false) String status,
            @RequestParam(required=false) String verdict, @RequestParam(required=false) String language,
            @RequestParam(required=false) @DateTimeFormat(iso=DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required=false) @DateTimeFormat(iso=DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(defaultValue="createdAt") String sort, @RequestParam(defaultValue="desc") String direction,
            @RequestParam(defaultValue="false") boolean saved) {
        return ApiResponse.ok(workspace.history(user.getId(), page, size, search, status, verdict, language, from, to, sort, direction, saved));
    }

    @PutMapping("/analyses/{id}/bookmark")
    public ApiResponse<Void> save(@AuthenticationPrincipal UserPrincipal user, @PathVariable long id) { workspace.bookmark(id, user.getId(), true); return ApiResponse.ok("Report saved", null); }
    @GetMapping("/analyses/{id}/bookmark")
    public ApiResponse<Boolean> isSaved(@AuthenticationPrincipal UserPrincipal user, @PathVariable long id) { return ApiResponse.ok(workspace.isBookmarked(id, user.getId())); }
    @GetMapping("/analyses/{id}/providers")
    public ApiResponse<?> providers(@AuthenticationPrincipal UserPrincipal user, @PathVariable long id) { return ApiResponse.ok(workspace.providers(id, user.getId())); }
    @DeleteMapping("/analyses/{id}/bookmark")
    public ApiResponse<Void> unsave(@AuthenticationPrincipal UserPrincipal user, @PathVariable long id) { workspace.bookmark(id, user.getId(), false); return ApiResponse.ok("Bookmark removed", null); }
    @DeleteMapping("/analyses/{id}")
    public ApiResponse<Void> delete(@AuthenticationPrincipal UserPrincipal user, @PathVariable long id) { workspace.delete(id, user.getId()); return ApiResponse.ok("Analysis deleted", null); }
    @PostMapping("/analyses/{id}/reverify")
    public ApiResponse<?> reverify(@AuthenticationPrincipal UserPrincipal user, @PathVariable long id) { return ApiResponse.ok(workspace.reverify(id, user.getId())); }
}
