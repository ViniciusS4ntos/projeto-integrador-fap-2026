
package com.api.service;

import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

@Service
public class DeploymentAsyncService {

    private final DeploymentPollingService pollingService;

    public DeploymentAsyncService(
        DeploymentPollingService pollingService
    ) {

        this.pollingService = pollingService;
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
}
