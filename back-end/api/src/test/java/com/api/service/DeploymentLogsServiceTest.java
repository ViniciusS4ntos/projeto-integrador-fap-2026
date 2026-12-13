package com.api.service;

import com.api.entity.Application;
import com.api.entity.User;
import com.api.entity.EnvVariable;
import com.api.exception.ExternalIntegrationException;
import com.api.integration.ssh.DockerRemoteClient;
import com.api.repository.ApplicationRepository;
import com.api.repository.EnvVariableRepository;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.http.HttpStatus;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class DeploymentLogsServiceTest {

    private ApplicationRepository applicationRepository;
    private EnvVariableRepository envVariableRepository;
    private DockerRemoteClient dockerClient;
    private CryptoService cryptoService;
    private TransactionTemplate transactionTemplate;

    private DeploymentLogsService logsService;

    private Application application;
    private User owner;

    @BeforeEach
    void setUp() {

        applicationRepository =
                mock(ApplicationRepository.class);

        envVariableRepository =
                mock(EnvVariableRepository.class);

        dockerClient =
                mock(DockerRemoteClient.class);

        cryptoService =
                mock(CryptoService.class);

        PlatformTransactionManager transactionManager =
                mock(PlatformTransactionManager.class);

        TransactionStatus transactionStatus =
                mock(TransactionStatus.class);

        when(transactionManager.getTransaction(any()))
                .thenReturn(transactionStatus);

        transactionTemplate =
                new TransactionTemplate(transactionManager);

        logsService = new DeploymentLogsService(
                applicationRepository,
                envVariableRepository,
                dockerClient,
                cryptoService,
                transactionTemplate,
                1000
        );

        owner = mock(User.class);

        when(owner.getId()).thenReturn(1L);

        application = new Application();

        application.setId(10L);
        application.setOwner(owner);
        application.setSlug("test-api");

        when(applicationRepository.findById(10L))
                .thenReturn(Optional.of(application));

        when(envVariableRepository.findByApplicationId(10L))
                .thenReturn(List.of());

        when(dockerClient.getContainerLogs("test-api", 100))
                .thenReturn("Application started.");
    }

    @Test
    void shouldReturnApplicationLogs() {

        var response = logsService.getLogs(
                1L, 10L, 100
        );

        assertEquals(10L, response.applicationId());
        assertEquals(100, response.lines());

        assertEquals(
                "Application started.",
                response.logs()
        );

        verify(dockerClient)
                .getContainerLogs("test-api", 100);
    }

    @Test
    void shouldAcceptCustomLogLines() {

        when(dockerClient.getContainerLogs("test-api", 50))
                .thenReturn("Custom logs.");

        var response = logsService.getLogs(
                1L, 10L, 50
        );

        assertEquals(50, response.lines());

        assertEquals(
                "Custom logs.",
                response.logs()
        );
    }

    @Test
    void shouldAcceptMaximumLogLines() {

        when(dockerClient.getContainerLogs("test-api", 1000))
                .thenReturn("Maximum logs.");

        var response = logsService.getLogs(
                1L, 10L, 1000
        );

        assertEquals(1000, response.lines());
    }

    @Test
    void shouldRejectZeroLogLines() {

        assertHttpError(
                HttpStatus.BAD_REQUEST,
                1L, 10L, 0
        );

        verifyNoInteractions(dockerClient);
    }

    @Test
    void shouldRejectNegativeLogLines() {

        assertHttpError(
                HttpStatus.BAD_REQUEST,
                1L, 10L, -10
        );

        verifyNoInteractions(dockerClient);
    }

    @Test
    void shouldRejectExcessiveLogLines() {

        assertHttpError(
                HttpStatus.BAD_REQUEST,
                1L, 10L, 1001
        );

        verifyNoInteractions(dockerClient);
    }

    @Test
    void shouldRejectMissingApplication() {

        when(applicationRepository.findById(999L))
                .thenReturn(Optional.empty());

        assertHttpError(
                HttpStatus.NOT_FOUND,
                1L, 999L, 100
        );

        verifyNoInteractions(
                dockerClient,
                cryptoService
        );
    }

    @Test
    void shouldRejectLogsFromAnotherUser() {

        assertHttpError(
                HttpStatus.FORBIDDEN,
                2L, 10L, 100
        );

        verifyNoInteractions(
                dockerClient,
                cryptoService,
                envVariableRepository
        );
    }

    @Test
    void shouldRedactSensitiveEnvironmentValue() {

        EnvVariable variable = createVariable(
                "encrypted-password",
                "iv-1",
                "tag-1"
        );

        when(envVariableRepository.findByApplicationId(10L))
                .thenReturn(List.of(variable));

        when(cryptoService.decrypt(
                "encrypted-password",
                "iv-1",
                "tag-1"
        )).thenReturn("secret-password");

        when(dockerClient.getContainerLogs("test-api", 100))
                .thenReturn(
                        "Password: secret-password"
                );

        var response = logsService.getLogs(
                1L, 10L, 100
        );

        assertEquals(
                "Password: [REDACTED]",
                response.logs()
        );

        assertFalse(
                response.logs().contains("secret-password")
        );
    }

    @Test
    void shouldRedactMultipleSensitiveValues() {

        EnvVariable first = createVariable(
                "encrypted-1",
                "iv-1",
                "tag-1"
        );

        EnvVariable second = createVariable(
                "encrypted-2",
                "iv-2",
                "tag-2"
        );

        when(envVariableRepository.findByApplicationId(10L))
                .thenReturn(List.of(first, second));

        when(cryptoService.decrypt(
                "encrypted-1", "iv-1", "tag-1"
        )).thenReturn("secret-password");

        when(cryptoService.decrypt(
                "encrypted-2", "iv-2", "tag-2"
        )).thenReturn("secret-api-key");

        when(dockerClient.getContainerLogs("test-api", 100))
                .thenReturn(
                        "Password: secret-password\n"
                        + "API Key: secret-api-key"
                );

        var response = logsService.getLogs(
                1L, 10L, 100
        );

        assertEquals(
                "Password: [REDACTED]\n"
                + "API Key: [REDACTED]",
                response.logs()
        );
    }

    @Test
    void shouldRedactLongerValuesFirst() {

        EnvVariable first = createVariable(
                "encrypted-1",
                "iv-1",
                "tag-1"
        );

        EnvVariable second = createVariable(
                "encrypted-2",
                "iv-2",
                "tag-2"
        );

        when(envVariableRepository.findByApplicationId(10L))
                .thenReturn(List.of(first, second));

        when(cryptoService.decrypt(
                "encrypted-1", "iv-1", "tag-1"
        )).thenReturn("secret");

        when(cryptoService.decrypt(
                "encrypted-2", "iv-2", "tag-2"
        )).thenReturn("secret-password");

        when(dockerClient.getContainerLogs("test-api", 100))
                .thenReturn("Password: secret-password");

        var response = logsService.getLogs(
                1L, 10L, 100
        );

        assertEquals(
                "Password: [REDACTED]",
                response.logs()
        );
    }

    @Test
    void shouldIgnoreEmptyEnvironmentValues() {

        EnvVariable variable = createVariable(
                "encrypted-empty",
                "iv-1",
                "tag-1"
        );

        when(envVariableRepository.findByApplicationId(10L))
                .thenReturn(List.of(variable));

        when(cryptoService.decrypt(
                "encrypted-empty",
                "iv-1",
                "tag-1"
        )).thenReturn("");

        var response = logsService.getLogs(
                1L, 10L, 100
        );

        assertEquals(
                "Application started.",
                response.logs()
        );
    }

    @Test
    void shouldRejectLogsWhenDecryptionFails() {

        EnvVariable variable = createVariable(
                "encrypted-invalid",
                "iv-1",
                "tag-1"
        );

        when(envVariableRepository.findByApplicationId(10L))
                .thenReturn(List.of(variable));

        when(cryptoService.decrypt(
                "encrypted-invalid",
                "iv-1",
                "tag-1"
        )).thenThrow(
                new IllegalArgumentException(
                        "Invalid encrypted value."
                )
        );

        assertThrows(
                ExternalIntegrationException.class,
                () -> logsService.getLogs(
                        1L, 10L, 100
                )
        );

        verifyNoInteractions(dockerClient);
    }

    @Test
    void shouldHandleDockerFailure() {

        when(dockerClient.getContainerLogs("test-api", 100))
                .thenThrow(
                        new ExternalIntegrationException(
                                "Docker unavailable."
                        )
                );

        assertThrows(
                ExternalIntegrationException.class,
                () -> logsService.getLogs(
                        1L, 10L, 100
                )
        );
    }

    @Test
    void shouldNotExposeSensitiveErrorMessages() {

        when(dockerClient.getContainerLogs("test-api", 100))
                .thenThrow(
                        new ExternalIntegrationException(
                                "Internal secret-password"
                        )
                );

        var exception = assertThrows(
                ExternalIntegrationException.class,
                () -> logsService.getLogs(
                        1L, 10L, 100
                )
        );

        assertFalse(
                exception.getMessage()
                        .contains("secret-password")
        );

        assertEquals(
                "Unable to retrieve application logs safely.",
                exception.getMessage()
        );
    }

    @Test
    void shouldReturnEmptyLogs() {

        when(dockerClient.getContainerLogs("test-api", 100))
                .thenReturn("");

        var response = logsService.getLogs(
                1L, 10L, 100
        );

        assertEquals("", response.logs());
    }

    @Test
    void shouldRespectConfiguredMaximum() {

        DeploymentLogsService limitedService =
                new DeploymentLogsService(
                        applicationRepository,
                        envVariableRepository,
                        dockerClient,
                        cryptoService,
                        transactionTemplate,
                        200
                );

        var exception = assertThrows(
                ResponseStatusException.class,
                () -> limitedService.getLogs(
                        1L, 10L, 201
                )
        );

        assertEquals(
                HttpStatus.BAD_REQUEST,
                exception.getStatusCode()
        );

        verifyNoInteractions(dockerClient);
    }

    @Test
    void shouldRejectInvalidMaximumConfiguration() {

        assertThrows(
                IllegalArgumentException.class,
                () -> new DeploymentLogsService(
                        applicationRepository,
                        envVariableRepository,
                        dockerClient,
                        cryptoService,
                        transactionTemplate,
                        1001
                )
        );

        assertThrows(
                IllegalArgumentException.class,
                () -> new DeploymentLogsService(
                        applicationRepository,
                        envVariableRepository,
                        dockerClient,
                        cryptoService,
                        transactionTemplate,
                        99
                )
        );
    }

    private EnvVariable createVariable(
            String encryptedValue,
            String iv,
            String authTag
    ) {

        EnvVariable variable = new EnvVariable();

        variable.setEncryptedValue(encryptedValue);
        variable.setIv(iv);
        variable.setAuthTag(authTag);

        return variable;
    }

    private void assertHttpError(
            HttpStatus expectedStatus,
            Long userId,
            Long applicationId,
            int lines
    ) {

        var exception = assertThrows(
                ResponseStatusException.class,
                () -> logsService.getLogs(
                        userId,
                        applicationId,
                        lines
                )
        );

        assertEquals(
                expectedStatus,
                exception.getStatusCode()
        );
    }
}