
package com.api.service;

import com.api.entity.Application;
import com.api.entity.Deployment;
import com.api.entity.User;
import com.api.entity.enums.ApplicationStatus;
import com.api.entity.enums.DeploymentStatus;
import com.api.exception.ExternalIntegrationException;
import com.api.github.GitHubActionsClient;
import com.api.github.GitHubActionsClient.WorkflowRun;
import com.api.repository.DeploymentRepository;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

@Service
public class DeploymentPollingService {

    private final DeploymentRepository deploymentRepository;
    private final CryptoService cryptoService;
    private final GitHubActionsClient gitHubActionsClient;
    private final TransactionTemplate transactionTemplate;

    private final long pollIntervalMs;
    private final long pollTimeoutMs;
    private final int maxAttempts;

    public DeploymentPollingService(
        DeploymentRepository deploymentRepository,
        CryptoService cryptoService,
        GitHubActionsClient gitHubActionsClient,
        TransactionTemplate transactionTemplate,
        @Value("${app.github.actions.poll-interval-ms:5000}")
        long pollIntervalMs,
        @Value("${app.github.actions.poll-timeout-ms:600000}")
        long pollTimeoutMs,
        @Value("${app.github.actions.max-attempts:120}")
        int maxAttempts
    ) {

        if (pollIntervalMs <= 0
            || pollTimeoutMs <= 0
            || maxAttempts <= 0) {

            throw new IllegalArgumentException(
                "Invalid polling configuration."
            );
        }

        this.deploymentRepository = deploymentRepository;
        this.cryptoService = cryptoService;
        this.gitHubActionsClient = gitHubActionsClient;
        this.transactionTemplate = transactionTemplate;
        this.pollIntervalMs = pollIntervalMs;
        this.pollTimeoutMs = pollTimeoutMs;
        this.maxAttempts = maxAttempts;
    }

    public void monitorDeployment(
        Long userId,
        Long deploymentId
    ) {

        try {

            PollingData data = loadPollingData(
                userId,
                deploymentId
            );

            String token = cryptoService.decrypt(
                data.encryptedToken(),
                data.iv(),
                data.authTag()
            );

            Instant deadline = Instant.now()
                .plusMillis(pollTimeoutMs);

            Long runId = null;

            for (
                int attempt = 0;
                attempt < maxAttempts
                    && Instant.now().isBefore(deadline);
                attempt++
            ) {

                if (!isRunning(userId, deploymentId)) {
                    return;
                }

                try {

                    WorkflowRun run;

                    if (runId == null) {

                        Optional<WorkflowRun> result =
                            gitHubActionsClient.findWorkflowRun(
                                token,
                                data.repoOwner(),
                                data.repoName(),
                                data.workflowFile(),
                                data.deployId(),
                                data.startedAt()
                            );

                        if (result.isEmpty()) {

                            waitForNextAttempt(deadline);
                            continue;
                        }

                        run = result.get();
                        runId = run.id();

                    } else {

                        run = gitHubActionsClient.getWorkflowRun(
                            token,
                            data.repoOwner(),
                            data.repoName(),
                            runId
                        );
                    }

                    if (run.isCompleted()) {

                        if (run.isSuccessful()) {

                            markBuildCompleted(
                                userId,
                                deploymentId
                            );

                        } else {

                            markFailed(
                                userId,
                                deploymentId,
                                "GitHub workflow did not complete successfully."
                            );
                        }

                        return;
                    }

                    if ("in_progress".equals(run.status())) {

                        updateApplicationStatus(
                            userId,
                            deploymentId,
                            ApplicationStatus.BUILDING
                        );
                    }

                } catch (ExternalIntegrationException exception) {

                    // Retry read-only GitHub requests.
                    // Never repeat workflow dispatch here.
                }

                waitForNextAttempt(deadline);
            }

            markFailed(
                userId,
                deploymentId,
                "GitHub workflow monitoring timed out."
            );

        } catch (InterruptedException exception) {

            Thread.currentThread().interrupt();

            markFailed(
                userId,
                deploymentId,
                "Deployment monitoring was interrupted."
            );

        } catch (RuntimeException exception) {

            markFailed(
                userId,
                deploymentId,
                "Deployment monitoring failed."
            );
        }
    }

    private PollingData loadPollingData(
        Long userId,
        Long deploymentId
    ) {

        return transactionTemplate.execute(status -> {

            Deployment deployment = deploymentRepository
                .findByIdAndApplicationOwnerId(
                    deploymentId,
                    userId
                )
                .orElseThrow();

            Application application =
                deployment.getApplication();

            User user = application.getOwner();

            return new PollingData(
                application.getRepoOwner(),
                application.getRepoName(),
                application.getWorkflowFile(),
                deployment.getDeployId(),
                deployment.getStartedAt(),
                user.getEncryptedGithubToken(),
                user.getGithubTokenIv(),
                user.getGithubTokenTag()
            );
        });
    }

    private boolean isRunning(
        Long userId,
        Long deploymentId
    ) {

        return Boolean.TRUE.equals(
            transactionTemplate.execute(status ->
                deploymentRepository
                    .findByIdAndApplicationOwnerId(
                        deploymentId,
                        userId
                    )
                    .map(deployment ->
                        deployment.getStatus()
                            == DeploymentStatus.RUNNING
                    )
                    .orElse(false)
            )
        );
    }

    private void updateApplicationStatus(
        Long userId,
        Long deploymentId,
        ApplicationStatus applicationStatus
    ) {

        transactionTemplate.executeWithoutResult(status -> {

            Deployment deployment = deploymentRepository
                .findByIdAndApplicationOwnerId(
                    deploymentId,
                    userId
                )
                .orElseThrow();

            if (deployment.getStatus()
                != DeploymentStatus.RUNNING) {

                return;
            }

            deployment.getApplication()
                .setStatus(applicationStatus);

            deploymentRepository.save(deployment);
        });
    }

    private void markBuildCompleted(
        Long userId,
        Long deploymentId
    ) {

        // Remote execution will be integrated in T9.

        updateApplicationStatus(
            userId,
            deploymentId,
            ApplicationStatus.DEPLOYING
        );
    }

    private void markFailed(
        Long userId,
        Long deploymentId,
        String message
    ) {

        transactionTemplate.executeWithoutResult(status -> {

            Deployment deployment = deploymentRepository
                .findByIdAndApplicationOwnerId(
                    deploymentId,
                    userId
                )
                .orElseThrow();

            if (deployment.getStatus()
                != DeploymentStatus.RUNNING) {

                return;
            }

            deployment.setStatus(
                DeploymentStatus.FAILED
            );

            deployment.setErrorMessage(message);
            deployment.setFinishedAt(Instant.now());

            deployment.getApplication()
                .setStatus(ApplicationStatus.FAILED);

            deploymentRepository.save(deployment);
        });
    }

    private void waitForNextAttempt(
        Instant deadline
    ) throws InterruptedException {

        long remainingMs = Duration.between(
            Instant.now(),
            deadline
        ).toMillis();

        if (remainingMs > 0) {

            Thread.sleep(
                Math.min(pollIntervalMs, remainingMs)
            );
        }
    }

    private record PollingData(

        String repoOwner,
        String repoName,
        String workflowFile,
        String deployId,
        Instant startedAt,
        String encryptedToken,
        String iv,
        String authTag

    ) {

        @Override
        public String toString() {

            return "PollingData[REDACTED]";
        }
    }
}
