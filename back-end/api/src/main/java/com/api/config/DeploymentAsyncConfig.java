
package com.api.config;

import java.util.concurrent.Executor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

@Configuration
@EnableAsync
public class DeploymentAsyncConfig {

    @Bean(name = "deploymentExecutor")
    public Executor deploymentExecutor() {

        ThreadPoolTaskExecutor executor =
            new ThreadPoolTaskExecutor();

        executor.setCorePoolSize(2);
        executor.setMaxPoolSize(5);
        executor.setQueueCapacity(20);
        executor.setThreadNamePrefix("deployment-");

        executor.setWaitForTasksToCompleteOnShutdown(false);

        executor.initialize();

        return executor;
    }
}
