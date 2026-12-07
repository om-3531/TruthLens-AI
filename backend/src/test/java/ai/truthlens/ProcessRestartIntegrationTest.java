package ai.truthlens;

import ai.truthlens.entity.Analysis;
import ai.truthlens.entity.DomainEnums.*;
import ai.truthlens.entity.User;
import ai.truthlens.repository.AnalysisRepository;
import ai.truthlens.repository.UserRepository;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.file.Path;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.*;

import static org.junit.jupiter.api.Assertions.*;

/** Runs only when explicitly selected against a disposable PostgreSQL database. */
@Tag("integration")
@SpringBootTest(properties = "truthlens.recovery.quota-resume-poll-ms=3600000")
@ActiveProfiles("test")
class ProcessRestartIntegrationTest {
    @Autowired UserRepository users;
    @Autowired AnalysisRepository analyses;
    @Autowired JdbcTemplate jdbc;

    @Test
    void waitingAnalysisSurvivesTwoActualBackendProcesses() throws Exception {
        String url = System.getProperty("spring.datasource.url", "");
        assertTrue(url.matches("jdbc:postgresql://(localhost|127\\.0\\.0\\.1):55440/truthlens_test"),
                "Restart test requires the explicitly isolated test database");
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        User user = new User(); user.setUsername("restart" + suffix); user.setEmail("restart" + suffix + "@truthlens.test");
        user.setPasswordHash("fixture"); user.setFullName("Restart Fixture"); user = users.saveAndFlush(user);
        Analysis analysis = new Analysis(); analysis.setUser(user); analysis.setInputType(InputType.TEXT);
        analysis.setOriginalText("The fixture event occurred in a mock verification report."); analysis.setContentHash("e".repeat(64));
        analysis.setStatus(AnalysisStatus.WAITING_FOR_QUOTA); analysis.setCurrentStage(PipelineStage.WAITING_FOR_QUOTA);
        analysis.setQuotaResumeAt(Instant.now().plusSeconds(3600));
        long id = analyses.saveAndFlush(analysis).getId();
        Process first = startBackend(url);
        try {
            assertEquals("WAITING_FOR_QUOTA", jdbc.queryForObject("SELECT status FROM analyses WHERE id=?", String.class, id));
        } finally { stopBackend(first); }
        assertFalse(first.isAlive());
        jdbc.update("UPDATE analyses SET quota_resume_at=? WHERE id=?", Timestamp.from(Instant.now().minusSeconds(1)), id);
        Process second = startBackend(url);
        try {
            String status = "";
            for (int i = 0; i < 200; i++) {
                status = jdbc.queryForObject("SELECT status FROM analyses WHERE id=?", String.class, id);
                if (status.equals("COMPLETED") || status.equals("FAILED")) break;
                Thread.sleep(100);
            }
            assertEquals("COMPLETED", status);
            assertEquals("INSUFFICIENT_EVIDENCE", jdbc.queryForObject("SELECT overall_verdict FROM analyses WHERE id=?", String.class, id));
        } finally { stopBackend(second); }
    }

    private Process startBackend(String url) throws Exception {
        String javaCommand = Path.of(System.getProperty("java.home"), "bin", "java.exe").toString();
        ProcessBuilder builder = new ProcessBuilder(javaCommand, "-cp", System.getProperty("surefire.test.class.path"),
                RestartFixtureApplication.class.getName());
        builder.redirectErrorStream(true);
        var environment = builder.environment();
        environment.put("SPRING_DATASOURCE_URL", url);
        environment.put("SPRING_DATASOURCE_USERNAME", "truthlens_test");
        environment.put("SPRING_DATASOURCE_PASSWORD", "truthlens_test");
        environment.put("SPRING_DATASOURCE_DRIVER_CLASS_NAME", "org.postgresql.Driver");
        environment.put("SPRING_PROFILES_ACTIVE", "test");
        environment.put("SERVER_PORT", "0");
        environment.put("SEARCH_PROVIDER", "none");
        environment.put("JWT_SECRET", "dGVzdC1zZWNyZXQta2V5LWZvci1qd3QtdG9rZW4tc2lnbmluZy1hdC1sZWFzdC0zMi1ieXRlcw==");
        Process process = builder.start();
        ExecutorService reader = Executors.newSingleThreadExecutor();
        StringBuilder errors = new StringBuilder();
        try {
            Future<Boolean> ready = reader.submit(() -> {
                try (var lines = new BufferedReader(new InputStreamReader(process.getInputStream()))) {
                    String line;
                    while ((line = lines.readLine()) != null) {
                        if (line.contains("RESTART_FIXTURE_READY")) return true;
                        var match = java.util.regex.Pattern.compile("(?:Caused by: )?([a-zA-Z0-9_.$]+(?:Exception|Error))").matcher(line);
                        if (match.find()) errors.append(match.group(1)).append(' ');
                    }
                    return false;
                }
            });
            if (!ready.get(90, TimeUnit.SECONDS)) throw new IllegalStateException("Fixture backend did not become ready: " + errors);
            return process;
        } catch (Exception ex) { stopBackend(process); throw ex; }
        finally { reader.shutdownNow(); }
    }

    private void stopBackend(Process process) throws Exception {
        process.destroy();
        if (!process.waitFor(15, TimeUnit.SECONDS)) { process.destroyForcibly(); process.waitFor(10, TimeUnit.SECONDS); }
    }
}
