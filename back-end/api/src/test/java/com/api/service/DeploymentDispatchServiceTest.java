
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

class DeploymentDispatchServiceTest {

    private DeploymentService deploymentService;
    private DeploymentRepository deploymentRepository;
    private ApplicationRepository applicationRepository;
    private CryptoService cryptoService;
    private GitHubActionsClient gitHubActionsClient;

    private DeploymentDispatchService dispatchService;

    private Application application;
    private Deployment deployment;

    @BeforeEach
    void setUp() {

        deploymentService = mock(DeploymentService.class);
        deploymentRepository = mock(DeploymentRepository.class);
        applicationRepository = mock(ApplicationRepository.class);
        cryptoService = mock(CryptoService.class);
        gitHubActionsClient = mock(GitHubActionsClient.class);

        PlatformTransactionManager transactionManager =
            mock(PlatformTransactionManager.class);

        TransactionStatus transactionStatus =
            mock(TransactionStatus.class);

        when(transactionManager.getTransaction(any()))
            .thenReturn(transactionStatus);

        TransactionTemplate transactionTemplate =
            new TransactionTemplate(transactionManager);

        dispatchService = new DeploymentDispatchService(
            deploymentService,
            deploymentRepository,
            applicationRepository,
            cryptoService,
            gitHubActionsClient,
            transactionTemplate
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

        deployment = spy(new Deployment());

        doReturn(20L).when(deployment).getId();

        deployment.setApplication(application);
        deployment.setTriggeredBy(user);
        deployment.setDeployId("test-deployment");
        deployment.setImageTag("deploy-test");
        deployment.setStatus(DeploymentStatus.PENDING);
        deployment.setStartedAt(Instant.now());

        DeploymentAcceptedResponse acceptedResponse =
    DeploymentAcceptedResponse.from(
        deployment,
        "Deployment registered."
    );

when(deploymentService.createDeployment(1L, 10L))
    .thenReturn(acceptedResponse);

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
    void shouldDispatchWorkflowSuccessfully() {

        var response = dispatchService.deploy(1L, 10L);

        assertEquals(
            DeploymentStatus.RUNNING,
            response.status()
        );

        assertEquals(
            ApplicationStatus.QUEUED,
            application.getStatus()
        );

        assertNull(deployment.getFinishedAt());

        verify(gitHubActionsClient).validateRepository(
            "fake-github-token",
            "test-owner",
            "test-repo"
        );

        verify(gitHubActionsClient).validateWorkflow(
            "fake-github-token",
            "test-owner",
            "test-repo",
            "deploy.yml"
        );

        verify(gitHubActionsClient).dispatchWorkflow(
            "fake-github-token",
            "test-owner",
            "test-repo",
            "deploy.yml",
            "main",
            "test-deployment",
            "deploy-test"
        );
    }

    @Test
    void shouldPersistBeforeDispatchingWorkflow() {

        dispatchService.deploy(1L, 10L);

        var order = inOrder(
            deploymentService,
            gitHubActionsClient
        );

        order.verify(deploymentService)
            .createDeployment(1L, 10L);

        order.verify(gitHubActionsClient)
            .validateRepository(
                anyString(),
                anyString(),
                anyString()
            );

        order.verify(gitHubActionsClient)
            .validateWorkflow(
                anyString(),
                anyString(),
                anyString(),
                anyString()
            );

        order.verify(gitHubActionsClient)
            .dispatchWorkflow(
                anyString(),
                anyString(),
                anyString(),
                anyString(),
                anyString(),
                anyString(),
                anyString()
            );
    }

    @Test
    void shouldFailWhenGithubAuthenticationIsRejected() {

        doThrow(new ExternalIntegrationException(
            "GitHub authentication failed."
        )).when(gitHubActionsClient)
            .validateRepository(
                anyString(),
                anyString(),
                anyString()
            );

        assertThrows(
            ExternalIntegrationException.class,
            () -> dispatchService.deploy(1L, 10L)
        );

        assertFailedDeployment();

        verify(gitHubActionsClient, never())
            .dispatchWorkflow(
                anyString(),
                anyString(),
                anyString(),
                anyString(),
                anyString(),
                anyString(),
                anyString()
            );
    }

    @Test
    void shouldFailWhenWorkflowIsInvalid() {

        doThrow(new ExternalIntegrationException(
            "Invalid workflow."
        )).when(gitHubActionsClient)
            .validateWorkflow(
                anyString(),
                anyString(),
                anyString(),
                anyString()
            );

        assertThrows(
            ExternalIntegrationException.class,
            () -> dispatchService.deploy(1L, 10L)
        );

        assertFailedDeployment();
    }

    @Test
    void shouldFailWhenTokenCannotBeDecrypted() {

        when(cryptoService.decrypt(
            anyString(),
            anyString(),
            anyString()
        )).thenThrow(
            new IllegalArgumentException(
                "Decryption failed."
            )
        );

        assertThrows(
            ExternalIntegrationException.class,
            () -> dispatchService.deploy(1L, 10L)
        );

        assertFailedDeployment();

        verifyNoInteractions(gitHubActionsClient);
    }

    @Test
    void shouldFailWhenDispatchIsRejected() {

        doThrow(new ExternalIntegrationException(
            "Dispatch rejected."
        )).when(gitHubActionsClient)
            .dispatchWorkflow(
                anyString(),
                anyString(),
                anyString(),
                anyString(),
                anyString(),
                anyString(),
                anyString()
            );

        assertThrows(
            ExternalIntegrationException.class,
            () -> dispatchService.deploy(1L, 10L)
        );

        assertFailedDeployment();
    }

    @Test
    void shouldNotExposeSensitiveErrorDetails() {

        doThrow(new ExternalIntegrationException(
            "Sensitive information: fake-github-token"
        )).when(gitHubActionsClient)
            .validateRepository(
                anyString(),
                anyString(),
                anyString()
            );

        var exception = assertThrows(
            ExternalIntegrationException.class,
            () -> dispatchService.deploy(1L, 10L)
        );

        assertFalse(
            exception.getMessage()
                .contains("fake-github-token")
        );

        assertFalse(
            deployment.getErrorMessage()
                .contains("fake-github-token")
        );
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

        verify(deploymentRepository)
            .save(deployment);
    }
}
