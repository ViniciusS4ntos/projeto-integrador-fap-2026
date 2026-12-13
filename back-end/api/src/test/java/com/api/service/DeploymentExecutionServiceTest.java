package com.api.service;

import com.api.entity.Application;
import com.api.entity.Deployment;
import com.api.entity.EnvVariable;
import com.api.entity.enums.ApplicationStatus;
import com.api.entity.enums.DeploymentStatus;
import com.api.exception.ExternalIntegrationException;
import com.api.integration.ssh.DockerRemoteClient;
import com.api.integration.ssh.SftpClient;
import com.api.repository.DeploymentRepository;
import com.api.repository.EnvVariableRepository;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class DeploymentExecutionServiceTest {

    private DeploymentRepository deploymentRepository;
    private EnvVariableRepository envVariableRepository;
    private CryptoService cryptoService;
    private DockerRemoteClient dockerClient;
    private SftpClient sftpClient;

    private DeploymentExecutionService executionService;

    private Application application;
    private Deployment deployment;

    private static final Long USER_ID = 1L;
    private static final Long APPLICATION_ID = 10L;
    private static final Long DEPLOYMENT_ID = 20L;

    private static final String SLUG = "test-api";

    private static final String IMAGE =
            "ghcr.io/test-owner/test-repo:deploy-test";

    @BeforeEach
    void setup() {

        deploymentRepository =
                mock(DeploymentRepository.class);

        envVariableRepository =
                mock(EnvVariableRepository.class);

        cryptoService =
                mock(CryptoService.class);

        dockerClient =
                mock(DockerRemoteClient.class);

        sftpClient =
                mock(SftpClient.class);

        PlatformTransactionManager transactionManager =
                mock(PlatformTransactionManager.class);

        TransactionStatus transactionStatus =
                mock(TransactionStatus.class);

        when(transactionManager.getTransaction(any()))
                .thenReturn(transactionStatus);

        TransactionTemplate transactionTemplate =
                new TransactionTemplate(transactionManager);

        executionService =
                new DeploymentExecutionService(
                        deploymentRepository,
                        envVariableRepository,
                        cryptoService,
                        dockerClient,
                        sftpClient,
                        transactionTemplate
                );

        application = new Application();

        application.setId(APPLICATION_ID);
        application.setSlug(SLUG);
        application.setRepoOwner("test-owner");
        application.setRepoName("test-repo");
        application.setInternalPort(8080);
        application.setExternalPort(4001);
        application.setStatus(
                ApplicationStatus.DEPLOYING
        );

        deployment = new Deployment();

        deployment.setApplication(application);
        deployment.setDeployId("test-deployment");
        deployment.setImageTag("deploy-test");
        deployment.setStatus(
                DeploymentStatus.RUNNING
        );

        when(deploymentRepository
                .findByIdAndApplicationOwnerId(
                        DEPLOYMENT_ID,
                        USER_ID
                ))
                .thenReturn(Optional.of(deployment));

        when(deploymentRepository.save(any(Deployment.class)))
                .thenAnswer(invocation ->
                        invocation.getArgument(0));

        when(envVariableRepository
                .findByApplicationId(APPLICATION_ID))
                .thenReturn(List.of());

        when(dockerClient.isContainerRunning(SLUG))
                .thenReturn(true);
    }

    @Test
    void shouldExecuteDeploymentSuccessfully() {

        executionService.execute(
                USER_ID,
                DEPLOYMENT_ID
        );

        assertEquals(
                DeploymentStatus.SUCCEEDED,
                deployment.getStatus()
        );

        assertEquals(
                ApplicationStatus.ONLINE,
                application.getStatus()
        );

        assertNotNull(deployment.getFinishedAt());
        assertNull(deployment.getErrorMessage());

        verify(dockerClient).pullImage(IMAGE);

        verify(sftpClient).uploadEnvFile(
                SLUG,
                ""
        );

        verify(dockerClient).runContainer(
                SLUG,
                IMAGE,
                8080,
                4001
        );

        verify(dockerClient, times(3))
                .isContainerRunning(SLUG);
    }

    @Test
    void shouldExecuteOperationsInCorrectOrder() {

        executionService.execute(
                USER_ID,
                DEPLOYMENT_ID
        );

        var order = inOrder(
                dockerClient,
                sftpClient
        );

        order.verify(dockerClient)
                .pullImage(IMAGE);

        order.verify(sftpClient)
                .uploadEnvFile(SLUG, "");

        order.verify(dockerClient)
                .stopContainer(SLUG);

        order.verify(dockerClient)
                .removeContainer(SLUG);

        order.verify(dockerClient)
                .runContainer(
                        SLUG,
                        IMAGE,
                        8080,
                        4001
                );

        order.verify(dockerClient, times(3))
                .isContainerRunning(SLUG);
    }

    @Test
    void shouldDecryptEnvironmentVariables() {

        EnvVariable variable = new EnvVariable();

        variable.setVarKey("APP_ENV");
        variable.setEncryptedValue("encrypted-value");
        variable.setIv("test-iv");
        variable.setAuthTag("test-tag");

        when(envVariableRepository
                .findByApplicationId(APPLICATION_ID))
                .thenReturn(List.of(variable));

        when(cryptoService.decrypt(
                "encrypted-value",
                "test-iv",
                "test-tag"
        )).thenReturn("production");

        executionService.execute(
                USER_ID,
                DEPLOYMENT_ID
        );

        verify(sftpClient).uploadEnvFile(
                SLUG,
                "APP_ENV=production\n"
        );

        assertEquals(
                DeploymentStatus.SUCCEEDED,
                deployment.getStatus()
        );
    }

    @Test
    void shouldFailWhenImagePullFails() {

        doThrow(new ExternalIntegrationException(
                "Image pull failed."
        )).when(dockerClient).pullImage(IMAGE);

        executionService.execute(
                USER_ID,
                DEPLOYMENT_ID
        );

        assertFailedDeployment();

        verifyNoInteractions(sftpClient);

        verify(dockerClient, never())
                .stopContainer(anyString());
    }

    @Test
    void shouldFailWhenSftpUploadFails() {

        when(sftpClient.uploadEnvFile(
                SLUG,
                ""
        )).thenThrow(new ExternalIntegrationException(
                "Upload failed."
        ));

        executionService.execute(
                USER_ID,
                DEPLOYMENT_ID
        );

        assertFailedDeployment();

        verify(dockerClient, never())
                .stopContainer(anyString());
    }

    @Test
    void shouldFailWhenContainerStopFails() {

        doThrow(new ExternalIntegrationException(
                "Container stop failed."
        )).when(dockerClient).stopContainer(SLUG);

        executionService.execute(
                USER_ID,
                DEPLOYMENT_ID
        );

        assertFailedDeployment();

        verify(dockerClient, never())
                .removeContainer(anyString());
    }

    @Test
    void shouldFailWhenContainerRemovalFails() {

        doThrow(new ExternalIntegrationException(
                "Container removal failed."
        )).when(dockerClient).removeContainer(SLUG);

        executionService.execute(
                USER_ID,
                DEPLOYMENT_ID
        );

        assertFailedDeployment();

        verify(dockerClient, never())
                .runContainer(
                        anyString(),
                        anyString(),
                        anyInt(),
                        anyInt()
                );
    }

    @Test
    void shouldFailWhenContainerRunFails() {

        when(dockerClient.runContainer(
                SLUG,
                IMAGE,
                8080,
                4001
        )).thenThrow(new ExternalIntegrationException(
                "Container run failed."
        ));

        executionService.execute(
                USER_ID,
                DEPLOYMENT_ID
        );

        assertFailedDeployment();
    }

    @Test
    void shouldFailWhenContainerIsNotRunning() {

        when(dockerClient.isContainerRunning(SLUG))
                .thenReturn(false);

        executionService.execute(
                USER_ID,
                DEPLOYMENT_ID
        );

        assertFailedDeployment();
    }

    @Test
    void shouldRejectInvalidEnvironmentValue() {

        EnvVariable variable = new EnvVariable();

        variable.setVarKey("APP_ENV");
        variable.setEncryptedValue("encrypted");
        variable.setIv("iv");
        variable.setAuthTag("tag");

        when(envVariableRepository
                .findByApplicationId(APPLICATION_ID))
                .thenReturn(List.of(variable));

        when(cryptoService.decrypt(
                "encrypted",
                "iv",
                "tag"
        )).thenReturn(
                "production\nINVALID=value"
        );

        executionService.execute(
                USER_ID,
                DEPLOYMENT_ID
        );

        assertFailedDeployment();

        verifyNoInteractions(
                dockerClient,
                sftpClient
        );
    }

    @Test
    void shouldFailWhenDecryptionFails() {

        EnvVariable variable = new EnvVariable();

        variable.setVarKey("APP_SECRET");
        variable.setEncryptedValue("encrypted");
        variable.setIv("iv");
        variable.setAuthTag("tag");

        when(envVariableRepository
                .findByApplicationId(APPLICATION_ID))
                .thenReturn(List.of(variable));

        when(cryptoService.decrypt(
                "encrypted",
                "iv",
                "tag"
        )).thenThrow(new IllegalArgumentException(
                "Decryption failed."
        ));

        executionService.execute(
                USER_ID,
                DEPLOYMENT_ID
        );

        assertFailedDeployment();

        verifyNoInteractions(
                dockerClient,
                sftpClient
        );
    }

    @Test
    void shouldIgnoreInactiveDeployment() {

        deployment.setStatus(
                DeploymentStatus.SUCCEEDED
        );

        executionService.execute(
                USER_ID,
                DEPLOYMENT_ID
        );

        verifyNoInteractions(
                dockerClient,
                sftpClient,
                cryptoService
        );

        assertEquals(
                DeploymentStatus.SUCCEEDED,
                deployment.getStatus()
        );
    }

    @Test
    void shouldIgnoreApplicationNotDeploying() {

        application.setStatus(
                ApplicationStatus.BUILDING
        );

        executionService.execute(
                USER_ID,
                DEPLOYMENT_ID
        );

        verifyNoInteractions(
                dockerClient,
                sftpClient,
                cryptoService
        );
    }

    @Test
    void shouldExecuteRollbackSuccessfully() {

        deployment.setStatus(
                DeploymentStatus.ROLLBACK
        );

        deployment.setRollback(true);
        deployment.setImageTag("deploy-previous");

        executionService.execute(
                USER_ID,
                DEPLOYMENT_ID
        );

        verify(dockerClient).pullImage(
                "ghcr.io/test-owner/test-repo:deploy-previous"
        );

        assertEquals(
                DeploymentStatus.SUCCEEDED,
                deployment.getStatus()
        );

        assertEquals(
                ApplicationStatus.ONLINE,
                application.getStatus()
        );

        assertTrue(deployment.isRollback());
    }

    @Test
    void shouldNotExposeSensitiveErrorMessages() {

        doThrow(new ExternalIntegrationException(
                "Sensitive token: secret-test-value"
        )).when(dockerClient).pullImage(IMAGE);

        executionService.execute(
                USER_ID,
                DEPLOYMENT_ID
        );

        assertFailedDeployment();

        assertFalse(
                deployment.getErrorMessage()
                        .contains("secret-test-value")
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
    }
}