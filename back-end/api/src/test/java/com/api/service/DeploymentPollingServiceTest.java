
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

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Instant;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;

class DeploymentPollingServiceTest {

    private DeploymentRepository deploymentRepository;
    private CryptoService cryptoService;
    private GitHubActionsClient gitHubActionsClient;

    private DeploymentPollingService pollingService;

    private Application application;
    private Deployment deployment;

    @BeforeEach
    void setUp() {

        deploymentRepository =
            mock(DeploymentRepository.class);

        cryptoService =
            mock(CryptoService.class);

        gitHubActionsClient =
            mock(GitHubActionsClient.class);

        PlatformTransactionManager transactionManager =
            mock(PlatformTransactionManager.class);

        TransactionStatus transactionStatus =
            mock(TransactionStatus.class);

        when(transactionManager.getTransaction(any()))
            .thenReturn(transactionStatus);

        TransactionTemplate transactionTemplate =
            new TransactionTemplate(transactionManager);

        pollingService = new DeploymentPollingService(
            deploymentRepository,
            cryptoService,
            gitHubActionsClient,
            transactionTemplate,
            1L,
            5000L,
            3
        );

        User user = new User();

        user.setEncryptedGithubToken("encrypted-token");
        user.setGithubTokenIv("test-iv");
        user.setGithubTokenTag("test-tag");

        application = new Application();

        application.setId(10L);
        application.setOwner(user);
        application.setRepoOwner("test-owner");
        application.setRepoName("test-repo");
        application.setWorkflowFile("deploy.yml");
        application.setBranch("main");
        application.setStatus(ApplicationStatus.QUEUED);

        deployment = new Deployment();

        deployment.setApplication(application);
        deployment.setTriggeredBy(user);
        deployment.setDeployId("test-deployment");
        deployment.setImageTag("deploy-test");
        deployment.setStatus(DeploymentStatus.RUNNING);
        deployment.setStartedAt(Instant.now());

        when(deploymentRepository
            .findByIdAndApplicationOwnerId(20L, 1L))
            .thenReturn(Optional.of(deployment));

        when(deploymentRepository.save(any(Deployment.class)))
            .thenAnswer(invocation ->
                invocation.getArgument(0)
            );

        when(cryptoService.decrypt(
            "encrypted-token",
            "test-iv",
            "test-tag"
        )).thenReturn("fake-github-token");
    }

    @Test
    void shouldCompleteBuildSuccessfully() {

        WorkflowRun completed =
            createRun("completed", "success");

        mockWorkflowRun(completed);

        pollingService.monitorDeployment(1L, 20L);

        assertEquals(
            ApplicationStatus.DEPLOYING,
            application.getStatus()
        );

        assertEquals(
            DeploymentStatus.RUNNING,
            deployment.getStatus()
        );

        assertNull(deployment.getFinishedAt());
        assertNull(deployment.getErrorMessage());
    }

    @Test
    void shouldUpdateApplicationToBuilding() {

        WorkflowRun running =
            createRun("in_progress", null);

        WorkflowRun completed =
            createRun("completed", "success");

        mockWorkflowRun(running);

        when(gitHubActionsClient.getWorkflowRun(
            "fake-github-token",
            "test-owner",
            "test-repo",
            100L
        )).thenAnswer(invocation -> {

            assertEquals(
                ApplicationStatus.BUILDING,
                application.getStatus()
            );

            return completed;
        });

        pollingService.monitorDeployment(1L, 20L);

        assertEquals(
            ApplicationStatus.DEPLOYING,
            application.getStatus()
        );
    }

    @Test
    void shouldFailWhenWorkflowFails() {

        WorkflowRun failed =
            createRun("completed", "failure");

        mockWorkflowRun(failed);

        pollingService.monitorDeployment(1L, 20L);

        assertFailedDeployment();
    }

    @Test
    void shouldFailWhenWorkflowIsCancelled() {

        WorkflowRun cancelled =
            createRun("completed", "cancelled");

        mockWorkflowRun(cancelled);

        pollingService.monitorDeployment(1L, 20L);

        assertFailedDeployment();
    }

    @Test
    void shouldFailWhenPollingTimesOut() {

        when(gitHubActionsClient.findWorkflowRun(
            anyString(),
            anyString(),
            anyString(),
            anyString(),
            anyString(),
            any(Instant.class)
        )).thenReturn(Optional.empty());

        pollingService.monitorDeployment(1L, 20L);

        assertFailedDeployment();

        assertTrue(
            deployment.getErrorMessage()
                .toLowerCase()
                .contains("timed out")
        );

        verify(gitHubActionsClient, times(3))
            .findWorkflowRun(
                anyString(),
                anyString(),
                anyString(),
                anyString(),
                anyString(),
                any(Instant.class)
            );
    }

    @Test
    void shouldRetryAfterTemporaryGithubFailure() {

        WorkflowRun completed =
            createRun("completed", "success");

        when(gitHubActionsClient.findWorkflowRun(
            anyString(),
            anyString(),
            anyString(),
            anyString(),
            anyString(),
            any(Instant.class)
        ))
            .thenThrow(new ExternalIntegrationException(
                "Temporary GitHub failure."
            ))
            .thenReturn(Optional.of(completed));

        pollingService.monitorDeployment(1L, 20L);

        assertEquals(
            ApplicationStatus.DEPLOYING,
            application.getStatus()
        );

        assertEquals(
            DeploymentStatus.RUNNING,
            deployment.getStatus()
        );

        verify(gitHubActionsClient, times(2))
            .findWorkflowRun(
                anyString(),
                anyString(),
                anyString(),
                anyString(),
                anyString(),
                any(Instant.class)
            );
    }

    @Test
    void shouldStopMonitoringInactiveDeployment() {

        deployment.setStatus(DeploymentStatus.FAILED);
        application.setStatus(ApplicationStatus.FAILED);

        pollingService.monitorDeployment(1L, 20L);

        verifyNoInteractions(gitHubActionsClient);

        assertEquals(
            DeploymentStatus.FAILED,
            deployment.getStatus()
        );
    }

    @Test
    void shouldFailWhenTokenCannotBeDecrypted() {

        when(cryptoService.decrypt(
            anyString(),
            anyString(),
            anyString()
        )).thenThrow(
            new IllegalArgumentException(
                "Invalid encrypted token."
            )
        );

        pollingService.monitorDeployment(1L, 20L);

        assertFailedDeployment();

        verifyNoInteractions(gitHubActionsClient);
    }

    private WorkflowRun createRun(
        String status,
        String conclusion
    ) {

        return new WorkflowRun(
            100L,
            status,
            conclusion,
            "FullFast test-deployment",
            Instant.now(),
            Instant.now()
        );
    }

    private void mockWorkflowRun(WorkflowRun run) {

        when(gitHubActionsClient.findWorkflowRun(
            anyString(),
            anyString(),
            anyString(),
            anyString(),
            anyString(),
            any(Instant.class)
        )).thenReturn(Optional.of(run));
    }

    private void assertFailedDeployment() {

        assertEquals(
            DeploymentStatus.FAILED,
            deployment.getStatus()
        );

        assertEquals(
            ApplicationStatus.FAILED,
            application.getStatus()
        );

        assertNotNull(deployment.getFinishedAt());
        assertNotNull(deployment.getErrorMessage());

        verify(deploymentRepository, atLeastOnce())
            .save(deployment);
    }
}
