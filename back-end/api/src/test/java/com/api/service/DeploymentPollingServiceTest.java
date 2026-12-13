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
    private DeploymentExecutionService executionService;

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

        executionService =
                mock(DeploymentExecutionService.class);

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
                executionService,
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

        mockWorkflowRun(
                createRun("completed", "success")
        );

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

        verify(executionService).execute(1L, 20L);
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

        verify(executionService).execute(1L, 20L);
    }

    @Test
    void shouldFailWhenWorkflowFails() {

        mockWorkflowRun(
                createRun("completed", "failure")
        );

        pollingService.monitorDeployment(1L, 20L);

        assertFailedDeployment();

        verifyNoInteractions(executionService);
    }

    @Test
    void shouldFailWhenWorkflowIsCancelled() {

        mockWorkflowRun(
                createRun("completed", "cancelled")
        );

        pollingService.monitorDeployment(1L, 20L);

        assertFailedDeployment();

        verifyNoInteractions(executionService);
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

        verifyNoInteractions(executionService);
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

        verify(executionService).execute(1L, 20L);
    }

    @Test
    void shouldStopMonitoringInactiveDeployment() {

        deployment.setStatus(DeploymentStatus.FAILED);
        application.setStatus(ApplicationStatus.FAILED);

        pollingService.monitorDeployment(1L, 20L);

        verifyNoInteractions(
                gitHubActionsClient,
                executionService
        );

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

        verifyNoInteractions(
                gitHubActionsClient,
                executionService
        );
    }

    @Test
    void shouldStartRemoteExecutionAfterBuild() {

        mockWorkflowRun(
                createRun("completed", "success")
        );

        doAnswer(invocation -> {

            assertEquals(
                    ApplicationStatus.DEPLOYING,
                    application.getStatus()
            );

            assertEquals(
                    DeploymentStatus.RUNNING,
                    deployment.getStatus()
            );

            return null;

        }).when(executionService).execute(1L, 20L);

        pollingService.monitorDeployment(1L, 20L);

        verify(executionService, times(1))
                .execute(1L, 20L);
    }

    @Test
    void shouldPreserveSuccessfulRemoteExecution() {

        mockWorkflowRun(
                createRun("completed", "success")
        );

        doAnswer(invocation -> {

            deployment.setStatus(
                    DeploymentStatus.SUCCEEDED
            );

            deployment.setFinishedAt(Instant.now());

            application.setStatus(
                    ApplicationStatus.ONLINE
            );

            return null;

        }).when(executionService).execute(1L, 20L);

        pollingService.monitorDeployment(1L, 20L);

        assertEquals(
                DeploymentStatus.SUCCEEDED,
                deployment.getStatus()
        );

        assertEquals(
                ApplicationStatus.ONLINE,
                application.getStatus()
        );

        assertNotNull(deployment.getFinishedAt());
    }

    @Test
    void shouldPreserveFailedRemoteExecution() {

        mockWorkflowRun(
                createRun("completed", "success")
        );

        doAnswer(invocation -> {

            deployment.setStatus(
                    DeploymentStatus.FAILED
            );

            deployment.setFinishedAt(Instant.now());

            deployment.setErrorMessage(
                    "Remote deployment execution failed."
            );

            application.setStatus(
                    ApplicationStatus.FAILED
            );

            return null;

        }).when(executionService).execute(1L, 20L);

        pollingService.monitorDeployment(1L, 20L);

        assertFailedDeployment();

        assertEquals(
                "Remote deployment execution failed.",
                deployment.getErrorMessage()
        );
    }

    @Test
    void shouldFailWhenRemoteExecutionThrowsException() {

        mockWorkflowRun(
                createRun("completed", "success")
        );

        doThrow(new ExternalIntegrationException(
                "Remote execution failed."
        )).when(executionService).execute(1L, 20L);

        pollingService.monitorDeployment(1L, 20L);

        assertFailedDeployment();

        verify(executionService, times(1))
                .execute(1L, 20L);

        verify(gitHubActionsClient, times(1))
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
    void shouldNotStartExecutionAgainWhenAlreadyDeploying() {

        application.setStatus(
                ApplicationStatus.DEPLOYING
        );

        mockWorkflowRun(
                createRun("completed", "success")
        );

        pollingService.monitorDeployment(1L, 20L);

        verifyNoInteractions(executionService);

        assertEquals(
                DeploymentStatus.RUNNING,
                deployment.getStatus()
        );

        assertEquals(
                ApplicationStatus.DEPLOYING,
                application.getStatus()
        );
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