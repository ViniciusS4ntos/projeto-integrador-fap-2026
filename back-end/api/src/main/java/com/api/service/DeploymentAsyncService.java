package com.api.service;

import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

@Service
public class DeploymentAsyncService {

    private final DeploymentPollingService pollingService;
    private final DeploymentExecutionService executionService;

    public DeploymentAsyncService(
            DeploymentPollingService pollingService,
            DeploymentExecutionService executionService
    ) {

        this.pollingService = pollingService;
        this.executionService = executionService;
    }

    @Async("deploymentExecutor")
    public void monitor(
            Long userId,
            Long deploymentId
    ) {

        pollingService.monitorDeployment(
                userId,
                deploymentId
        );
    }

    @Async("deploymentExecutor")
    public void executeRollback(
            Long userId,
            Long deploymentId
    ) {

        executionService.execute(
                userId,
                deploymentId
        );
    }
}