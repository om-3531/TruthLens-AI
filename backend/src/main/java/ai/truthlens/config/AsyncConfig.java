package ai.truthlens.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.beans.factory.annotation.Value;

import java.util.concurrent.Executor;

@Configuration
public class AsyncConfig {

    @Bean(name = "verificationExecutor")
    public Executor verificationExecutor(@Value("${truthlens.pipeline.worker-concurrency:2}") int configuredConcurrency) {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        int concurrency = Math.max(1, Math.min(configuredConcurrency, 12));
        executor.setCorePoolSize(concurrency);
        executor.setMaxPoolSize(concurrency);
        executor.setQueueCapacity(50);
        executor.setThreadNamePrefix("truthlens-verify-");
        executor.initialize();
        return executor;
    }
}

