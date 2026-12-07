package ai.truthlens.service;

import ai.truthlens.entity.Analysis;
import ai.truthlens.entity.SavedReport;
import ai.truthlens.entity.DomainEnums.AnalysisStatus;
import ai.truthlens.exception.DomainExceptions;
import ai.truthlens.repository.AnalysisRepository;
import ai.truthlens.repository.SavedReportRepository;
import ai.truthlens.repository.UserRepository;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.*;

@Service
public class WorkspaceService {
    private final NamedParameterJdbcTemplate jdbc;
    private final AnalysisRepository analyses;
    private final SavedReportRepository saved;
    private final UserRepository users;
    private final AnalysisService analysisService;

    public WorkspaceService(NamedParameterJdbcTemplate jdbc, AnalysisRepository analyses, SavedReportRepository saved,
                            UserRepository users, AnalysisService analysisService) {
        this.jdbc = jdbc; this.analyses = analyses; this.saved = saved; this.users = users; this.analysisService = analysisService;
    }

    public record HistoryItem(long id, String text, String status, String verdict, String language,
                              Instant createdAt, Instant updatedAt, boolean saved) {}
    public record HistoryPage(List<HistoryItem> items, long total, int page, int size, int totalPages) {}
    public record Trend(String date, long count) {}
    public record ProviderInfo(String provider, String model) {}
    public record Dashboard(long total, long completed, long failed, long pending, long processing,
                            long supported, long contradicted, long partial, long misleading, long insufficient,
                            long saved, List<Trend> activity, List<HistoryItem> recent) {}

    @Transactional(readOnly = true)
    public Dashboard dashboard(long userId) {
        var p = new MapSqlParameterSource("user", userId);
        Map<String, Long> statuses = new HashMap<>();
        jdbc.query("SELECT status, COUNT(*) AS n FROM analyses WHERE user_id=:user GROUP BY status", p,
                rs -> { statuses.put(rs.getString(1), rs.getLong(2)); });
        Map<String, Long> verdicts = new HashMap<>();
        jdbc.query("SELECT v.verdict, COUNT(*) AS n FROM verification_results v JOIN claims c ON c.id=v.claim_id JOIN analyses a ON a.id=c.analysis_id WHERE a.user_id=:user AND a.status='COMPLETED' GROUP BY v.verdict", p,
                rs -> { verdicts.put(rs.getString(1), rs.getLong(2)); });
        var trendParams = new MapSqlParameterSource("user", userId).addValue("since", Timestamp.from(Instant.now().minusSeconds(30L * 86400)));
        List<Trend> trend = jdbc.query("SELECT CAST(created_at AS DATE) AS activity_date, COUNT(*) AS n FROM analyses WHERE user_id=:user AND created_at>=:since GROUP BY CAST(created_at AS DATE) ORDER BY activity_date", trendParams,
                (rs, n) -> new Trend(rs.getDate(1).toLocalDate().toString(), rs.getLong(2)));
        return new Dashboard(statuses.values().stream().mapToLong(Long::longValue).sum(), statuses.getOrDefault("COMPLETED",0L),
                statuses.getOrDefault("FAILED",0L), statuses.getOrDefault("PENDING",0L), statuses.getOrDefault("PROCESSING",0L),
                verdicts.getOrDefault("SUPPORTED",0L), verdicts.getOrDefault("CONTRADICTED",0L), verdicts.getOrDefault("PARTIALLY_SUPPORTED",0L),
                verdicts.getOrDefault("MISLEADING",0L), verdicts.getOrDefault("INSUFFICIENT_EVIDENCE",0L), saved.countByUserId(userId), trend,
                history(userId, 0, 5, null, null, null, null, null, null, "createdAt", "desc", false).items());
    }

    @Transactional(readOnly = true)
    public HistoryPage history(long userId, int page, int size, String search, String status, String verdict, String language,
                               LocalDate from, LocalDate to, String sort, String direction, boolean onlySaved) {
        if (page < 0 || page > 100000 || size < 1 || size > 100) throw DomainExceptions.badRequest("Invalid pagination");
        if (from != null && to != null && from.isAfter(to)) throw DomainExceptions.badRequest("Start date must precede end date");
        StringBuilder where = new StringBuilder(" FROM analyses a WHERE a.user_id=:user");
        var p = new MapSqlParameterSource("user", userId);
        if (search != null && !search.isBlank()) {
            if (search.length() > 200) throw DomainExceptions.badRequest("Search is too long");
            where.append(" AND (LOWER(a.original_text) LIKE :search ESCAPE '!' OR EXISTS (SELECT 1 FROM claims c WHERE c.analysis_id=a.id AND LOWER(c.original_claim) LIKE :search ESCAPE '!'))");
            p.addValue("search", "%" + search.trim().toLowerCase(Locale.ROOT).replace("!","!!").replace("%","!%").replace("_","!_") + "%");
        }
        if (status != null && !status.isBlank()) { try { AnalysisStatus.valueOf(status); } catch (IllegalArgumentException ex) { throw DomainExceptions.badRequest("Invalid status"); } where.append(" AND a.status=:status"); p.addValue("status", status); }
        if (verdict != null && !verdict.isBlank()) { try { ai.truthlens.entity.DomainEnums.Verdict.valueOf(verdict); } catch (IllegalArgumentException ex) { throw DomainExceptions.badRequest("Invalid verdict"); } where.append(" AND EXISTS (SELECT 1 FROM claims c JOIN verification_results v ON v.claim_id=c.id WHERE c.analysis_id=a.id AND v.verdict=:verdict)"); p.addValue("verdict", verdict); }
        if (language != null && !language.isBlank()) { if (!Set.of("en","hi","mr").contains(language)) throw DomainExceptions.badRequest("Invalid language"); where.append(" AND a.report_language=:language"); p.addValue("language", language); }
        if (from != null) { where.append(" AND a.created_at>=:fromDate"); p.addValue("fromDate", Timestamp.from(from.atStartOfDay(ZoneOffset.UTC).toInstant())); }
        if (to != null) { where.append(" AND a.created_at<:toDate"); p.addValue("toDate", Timestamp.from(to.plusDays(1).atStartOfDay(ZoneOffset.UTC).toInstant())); }
        if (onlySaved) where.append(" AND EXISTS (SELECT 1 FROM saved_reports s WHERE s.analysis_id=a.id AND s.user_id=:user)");
        Long total = jdbc.queryForObject("SELECT COUNT(*)" + where, p, Long.class);
        String column = switch (sort == null ? "createdAt" : sort) { case "createdAt" -> "a.created_at"; case "updatedAt" -> "a.updated_at"; default -> throw DomainExceptions.badRequest("Invalid sort"); };
        if (!"asc".equalsIgnoreCase(direction) && !"desc".equalsIgnoreCase(direction)) throw DomainExceptions.badRequest("Invalid sort direction");
        p.addValue("limit", size).addValue("offset", (long)page * size);
        String order = "asc".equalsIgnoreCase(direction) ? " ASC" : " DESC";
        String sql = "SELECT a.id,a.original_text,a.status,a.overall_verdict,a.report_language,a.created_at,a.updated_at, CASE WHEN EXISTS (SELECT 1 FROM saved_reports s WHERE s.analysis_id=a.id AND s.user_id=:user) THEN 1 ELSE 0 END AS bookmarked" + where + " ORDER BY " + column + order + ", a.id" + order + " LIMIT :limit OFFSET :offset";
        var items = jdbc.query(sql, p, (rs, n) -> new HistoryItem(rs.getLong(1), rs.getString(2), rs.getString(3), rs.getString(4), rs.getString(5), rs.getTimestamp(6).toInstant(), rs.getTimestamp(7).toInstant(), rs.getInt(8) == 1));
        long count = total == null ? 0 : total;
        return new HistoryPage(items, count, page, size, (int)((count + size - 1) / size));
    }

    private Analysis lockOwned(long id, long userId) {
        users.lockById(userId).orElseThrow(() -> DomainExceptions.notFound("User not found"));
        Analysis a = analyses.lockById(id).orElseThrow(() -> DomainExceptions.notFound("Analysis not found"));
        if (!a.getUser().getId().equals(userId)) throw DomainExceptions.forbidden("You do not have permission to access this analysis");
        return a;
    }

    @Transactional
    public void bookmark(long id, long userId, boolean enable) {
        Analysis a = lockOwned(id, userId);
        var existing = saved.findByUserIdAndAnalysisId(userId, id);
        if (enable && existing.isEmpty()) { SavedReport item = new SavedReport(); item.setUser(a.getUser()); item.setAnalysis(a); saved.save(item); }
        if (!enable) existing.ifPresent(saved::delete);
    }

    @Transactional(readOnly = true)
    public boolean isBookmarked(long id, long userId) {
        Analysis a = analyses.findById(id).orElseThrow(() -> DomainExceptions.notFound("Analysis not found"));
        if (!a.getUser().getId().equals(userId)) throw DomainExceptions.forbidden("You do not have permission to access this analysis");
        return saved.findByUserIdAndAnalysisId(userId, id).isPresent();
    }

    @Transactional(readOnly = true)
    public List<ProviderInfo> providers(long id, long userId) {
        if (analyses.findByIdAndUserId(id, userId).isEmpty()) throw DomainExceptions.notFound("Analysis not found");
        var p = new MapSqlParameterSource("id", id).addValue("user", userId);
        return jdbc.query("SELECT DISTINCT provider, model_name FROM api_usage WHERE analysis_id=:id AND user_id=:user AND success=TRUE ORDER BY provider, model_name", p,
                (rs, n) -> new ProviderInfo(rs.getString(1), rs.getString(2)));
    }

    @Transactional
    public void delete(long id, long userId) {
        Analysis a = lockOwned(id, userId);
        if (a.getStatus() == AnalysisStatus.PENDING || a.getStatus() == AnalysisStatus.PROCESSING || a.getStatus() == AnalysisStatus.WAITING_FOR_QUOTA)
            throw DomainExceptions.conflict("An active analysis cannot be deleted. Wait until processing finishes.");
        analyses.delete(a);
    }

    @Transactional
    public ai.truthlens.dto.AnalysisDtos.AnalysisSubmissionResponse reverify(long id, long userId) {
        Analysis a = lockOwned(id, userId);
        if (a.getStatus() != AnalysisStatus.COMPLETED) throw DomainExceptions.badRequest("Only completed analyses can be reverified");
        return analysisService.submitTextAnalysis(userId, analysisService.copyForReverification(a));
    }
}
