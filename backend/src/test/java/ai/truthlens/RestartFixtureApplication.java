package ai.truthlens;

import ai.truthlens.ai.AiReasoningProvider;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.beans.factory.support.BeanDefinitionRegistryPostProcessor;
import org.springframework.beans.factory.support.RootBeanDefinition;
import org.springframework.context.annotation.Bean;

/** Separate JVM fixture. Never included in production artifacts. */
public class RestartFixtureApplication {
    public static void main(String[] args) {
        new SpringApplicationBuilder(TruthLensApplication.class, Fixture.class)
                .properties("server.port=0", "truthlens.recovery.quota-resume-poll-ms=200",
                        "truthlens.evidence.search.provider=none")
                .run(args);
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class Fixture {
        @Bean
        org.springframework.boot.ApplicationRunner fixtureReady() {
            return args -> { System.out.println("RESTART_FIXTURE_READY"); System.out.flush(); };
        }
        @Bean
        static BeanDefinitionRegistryPostProcessor fixtureProvider() {
            return registry -> {
                registry.removeBeanDefinition("selectedAiReasoningProvider");
                RootBeanDefinition fixture = new RootBeanDefinition(FixtureAi.class);
                fixture.setPrimary(true);
                registry.registerBeanDefinition("selectedAiReasoningProvider", fixture);
            };
        }
    }

    public static class FixtureAi implements AiReasoningProvider {
        public String providerId() { return "fixture"; }
        public boolean isConfigured() { return true; }
        public AiCompletion generateStructuredJson(String operation, String instruction, String payload,
                                                    String schema, Long userId, Long analysisId) {
            if (!"claim_extraction".equals(operation)) throw new IllegalStateException("Unexpected fixture operation");
            return new AiCompletion("""
                    {"detectedLanguage":"en","claims":[{"originalClaim":"The fixture event occurred.","normalizedClaim":"The fixture event occurred","claimType":"FACTUAL","entities":{"people":[],"organizations":[],"locations":[],"dates":[],"quantities":[]},"searchQueries":["fixture event"]}]}
                    """, "fixture", 1, 1);
        }
    }
}
