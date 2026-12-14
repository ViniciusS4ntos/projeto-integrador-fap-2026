
package com.api.service;

import com.api.dto.response.DeploymentAcceptedResponse;
import com.api.dto.response.DeploymentResponse;
import com.api.entity.Application;
import com.api.entity.Deployment;
import com.api.entity.User;
import com.api.entity.enums.ApplicationStatus;
import com.api.entity.enums.DeploymentStatus;
import com.api.repository.ApplicationRepository;
import com.api.repository.DeploymentRepository;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class DeploymentService {

    private static final Set<DeploymentStatus> ACTIVE_STATUSES =
        Set.of(
            DeploymentStatus.PENDING,
            DeploymentStatus.RUNNING,
            DeploymentStatus.ROLLBACK
        );

    private final ApplicationRepository applicationRepository;
    private final DeploymentRepository deploymentRepository;

    public DeploymentService(
        ApplicationRepository applicationRepository,
        DeploymentRepository deploymentRepository
    ) {

        this.applicationRepository = applicationRepository;
        this.deploymentRepository = deploymentRepository;
    }

    // Create deployment

    @Transactional
    public DeploymentAcceptedResponse createDeployment(
        Long userId,
        Long applicationId
    ) {

        Application application =
            findOwnedApplicationForUpdate(
                userId,
                applicationId
            );

        ensureNoActiveDeployment(applicationId);

        User owner = application.getOwner();

        String deployId = UUID.randomUUID().toString();

        String imageTag = "deploy-" + deployId;

        Deployment deployment = new Deployment();

        deployment.setApplication(application);
        deployment.setTriggeredBy(owner);
        deployment.setDeployId(deployId);
        deployment.setImageTag(imageTag);
        deployment.setStatus(DeploymentStatus.PENDING);
        deployment.setRollback(false);
        deployment.setStartedAt(Instant.now());
        deployment.setFinishedAt(null);
        deployment.setErrorMessage(null);

        application.setStatus(ApplicationStatus.QUEUED);

        applicationRepository.save(application);

        Deployment saved =
            deploymentRepository.saveAndFlush(deployment);

        return DeploymentAcceptedResponse.from(
            saved,
            "Deployment registered."
        );
    }

    // List deployment history

    @Transactional(readOnly = true)
    public List<DeploymentResponse> listDeployments(
        Long userId,
        Long applicationId
    ) {

        findOwnedApplication(userId, applicationId);

        return deploymentRepository
            .findByApplicationIdOrderByIdDesc(applicationId)
            .stream()
            .map(DeploymentResponse::from)
            .toList();
    }

    // Get deployment details

    @Transactional(readOnly = true)
    public DeploymentResponse getDeployment(
        Long userId,
        Long deploymentId
    ) {

        Deployment deployment =
            findOwnedDeployment(userId, deploymentId);

        return DeploymentResponse.from(deployment);
    }

    // Prevent simultaneous deployments

    private void ensureNoActiveDeployment(
        Long applicationId
    ) {

        boolean activeDeployment =
            deploymentRepository
                .existsByApplicationIdAndStatusIn(
                    applicationId,
                    ACTIVE_STATUSES
                );

        if (activeDeployment) {

            throw new ResponseStatusException(
                HttpStatus.CONFLICT,
                "An active deployment already exists."
            );
        }
    }

    // Validate application ownership

    private Application findOwnedApplication(
        Long userId,
        Long applicationId
    ) {

        Application application = applicationRepository
            .findById(applicationId)
            .orElseThrow(() ->
                new ResponseStatusException(
                    HttpStatus.NOT_FOUND,
                    "Application not found."
                )
            );

        if (application.getOwner() == null
            || !application.getOwner().getId().equals(userId)) {

            throw new ResponseStatusException(
                HttpStatus.FORBIDDEN,
                "Access denied to this application."
            );
        }

        return application;
    }

    // Validate ownership and lock application

    private Application findOwnedApplicationForUpdate(
        Long userId,
        Long applicationId
    ) {

        findOwnedApplication(userId, applicationId);

        return applicationRepository
            .findByIdAndOwnerIdForUpdate(
                applicationId,
                userId
            )
            .orElseThrow(() ->
                new ResponseStatusException(
                    HttpStatus.NOT_FOUND,
                    "Application not found."
                )
            );
    }

    // Validate deployment ownership

    private Deployment findOwnedDeployment(
        Long userId,
        Long deploymentId
    ) {

        Deployment deployment = deploymentRepository
            .findById(deploymentId)
            .orElseThrow(() ->
                new ResponseStatusException(
                    HttpStatus.NOT_FOUND,
                    "Deployment not found."
                )
            );

        if (!deployment.getApplication()
            .getOwner()
            .getId()
            .equals(userId)) {

            throw new ResponseStatusException(
                HttpStatus.FORBIDDEN,
                "Access denied to this deployment."
            );
        }

        return deployment;
    }
}
