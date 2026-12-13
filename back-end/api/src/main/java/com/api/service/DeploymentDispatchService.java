
package com.api.service;

import com.api.dto.response.DeploymentAcceptedResponse;
import com.api.entity.Application;
import com.api.entity.Deployment;
import com.api.entity.User;
import com.api.entity.enums.ApplicationStatus;
import com.api.entity.enums.DeploymentStatus;
import com.api.exception.ExternalIntegrationException;
import com.api.github.GitHubActionsClient;
import com.api.repository.ApplicationRepository;
import com.api.repository.DeploymentRepository;
import java.time.Instant;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

@Service
public class DeploymentDispatchService {

    private final DeploymentService deploymentService;
    private final DeploymentRepository deploymentRepository;
    private final ApplicationRepository applicationRepository;
    private final CryptoService cryptoService;
    private final GitHubActionsClient gitHubActionsClient;
    private final TransactionTemplate transactionTemplate;

    public DeploymentDispatchService(
        DeploymentService deploymentService,
        DeploymentRepository deploymentRepository,
        ApplicationRepository applicationRepository,
        CryptoService cryptoService,
        GitHubActionsClient gitHubActionsClient,
        TransactionTemplate transactionTemplate
    ) {

        this.deploymentService = deploymentService;
        this.deploymentRepository = deploymentRepository;
        this.applicationRepository = applicationRepository;
        this.cryptoService = cryptoService;
        this.gitHubActionsClient = gitHubActionsClient;
        this.transactionTemplate = transactionTemplate;
    }

    public DeploymentAcceptedResponse deploy(
        Long userId,
        Long applicationId
    ) {

        // Persist deployment before external requests

        DeploymentAcceptedResponse created =
            deploymentService.createDeployment(
                userId,
                applicationId
            );

        Long deploymentId = created.id();

        try {

            DispatchData data = loadDispatchData(
                userId,
                deploymentId
            );

            String token = cryptoService.decrypt(
                data.encryptedToken(),
                data.iv(),
                data.authTag()
            );

            gitHubActionsClient.validateRepository(
                token,
                data.repoOwner(),
                data.repoName()
            );

            gitHubActionsClient.validateWorkflow(
                token,
                data.repoOwner(),
                data.repoName(),
                data.workflowFile()
            );

            gitHubActionsClient.dispatchWorkflow(
                token,
                data.repoOwner(),
                data.repoName(),
                data.workflowFile(),
                data.branch(),
                data.deployId(),
                data.imageTag()
            );

            return markAsRunning(
                userId,
                deploymentId
            );

        } catch (RuntimeException exception) {

            markAsFailed(
                userId,
                deploymentId
            );

            throw new ExternalIntegrationException(
                "Deployment dispatch failed or could not be confirmed."
            );
        }
    }

    private DispatchData loadDispatchData(
        Long userId,
        Long deploymentId
    ) {

        return transactionTemplate.execute(status -> {

            Deployment deployment = deploymentRepository
                .findByIdAndApplicationOwnerId(
                    deploymentId,
                    userId
                )
                .orElseThrow(() ->
                    new IllegalStateException(
                        "Deployment not found."
                    )
                );

            Application application =
                deployment.getApplication();

            User user = application.getOwner();

            return new DispatchData(
                application.getRepoOwner(),
                application.getRepoName(),
                application.getWorkflowFile(),
                application.getBranch(),
                deployment.getDeployId(),
                deployment.getImageTag(),
                user.getEncryptedGithubToken(),
                user.getGithubTokenIv(),
                user.getGithubTokenTag()
            );
        });
    }

    private DeploymentAcceptedResponse markAsRunning(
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

            if (deployment.getStatus()
                != DeploymentStatus.PENDING) {

                throw new IllegalStateException(
                    "Invalid deployment state."
                );
            }

            Application application =
                deployment.getApplication();

            deployment.setStatus(
                DeploymentStatus.RUNNING
            );

            application.setStatus(
                ApplicationStatus.QUEUED
            );

            applicationRepository.save(application);

            Deployment saved =
                deploymentRepository.save(deployment);

            return DeploymentAcceptedResponse.from(
                saved,
                "GitHub workflow dispatched successfully."
            );
        });
    }

    private void markAsFailed(
        Long userId,
        Long deploymentId
    ) {

        transactionTemplate.executeWithoutResult(status -> {

            Deployment deployment = deploymentRepository
                .findByIdAndApplicationOwnerId(
                    deploymentId,
                    userId
                )
                .orElseThrow();

            if (deployment.getStatus()
                    != DeploymentStatus.PENDING
                && deployment.getStatus()
                    != DeploymentStatus.RUNNING) {

                return;
            }

            Application application =
                deployment.getApplication();

            deployment.setStatus(
                DeploymentStatus.FAILED
            );

            deployment.setFinishedAt(
                Instant.now()
            );

            deployment.setErrorMessage(
                "GitHub workflow dispatch failed or could not be confirmed."
            );

            application.setStatus(
                ApplicationStatus.FAILED
            );

            applicationRepository.save(application);

            deploymentRepository.save(deployment);
        });
    }

    private record DispatchData(

        String repoOwner,
        String repoName,
        String workflowFile,
        String branch,
        String deployId,
        String imageTag,
        String encryptedToken,
        String iv,
        String authTag

    ) {

        @Override
        public String toString() {

            return "DispatchData[REDACTED]";
        }
    }
}
