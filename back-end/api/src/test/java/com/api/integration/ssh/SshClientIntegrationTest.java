package com.api.integration.ssh;

import com.api.config.AppProperties;
import com.api.exception.ExternalIntegrationException;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@ActiveProfiles("test")
@EnabledIfEnvironmentVariable(
        named = "RUN_SSH_INTEGRATION_TESTS",
        matches = "true"
)
class SshClientIntegrationTest {

    @Autowired
    private SshClient sshClient;

    @Autowired
    private AppProperties appProperties;

    @BeforeEach
    void validateConfiguration() {

        assertNotNull(appProperties.ssh().host());

        assertFalse(
                appProperties.ssh().host().isBlank()
        );
    }

    @Test
    void shouldConnectAndExecuteCommand() {

        SshCommandResult result =
                sshClient.executeChecked("whoami");

        assertEquals(0, result.exitCode());

        assertEquals(
                appProperties.ssh().username(),
                result.stdout().trim()
        );
    }

    @Test
    void shouldRetrieveHostname() {

        SshCommandResult result =
                sshClient.executeChecked("hostname");

        assertEquals(
                "fullfast-execution-server",
                result.stdout().trim()
        );
    }

    @Test
    void shouldAccessDockerEngine() {

        SshCommandResult result =
                sshClient.executeChecked(
                        "docker info --format '{{.ServerVersion}}'"
                );

        assertTrue(result.isSuccessful());
        assertFalse(result.stdout().isBlank());
    }

    @Test
    void shouldFindDockerNetwork() {

        SshCommandResult result =
                sshClient.executeChecked(
                        "docker network inspect fullfast-net --format '{{.Name}}'"
                );

        assertEquals(
                "fullfast-net",
                result.stdout().trim()
        );
    }

    @Test
    void shouldRetrieveContainerLogs() {

        String containerName =
                "fullfast-ssh-logs-" + UUID.randomUUID();

        try {

            sshClient.executeChecked(
                    "docker run --name '" + containerName
                            + "' nginx:alpine sh -c 'echo fullfast-log-ok'"
            );

            SshCommandResult result =
                    sshClient.executeChecked(
                            "docker logs --tail 100 '" + containerName + "'"
                    );

            assertTrue(result.isSuccessful());

            assertTrue(
                    result.stdout().contains("fullfast-log-ok")
                            || result.stderr().contains("fullfast-log-ok")
            );

        } finally {

            sshClient.execute(
                    "docker rm -f '" + containerName + "'"
            );
        }
    }

    @Test
    void shouldCaptureStandardError() {

        SshCommandResult result =
                sshClient.execute(
                        "printf 'test-error' >&2"
                );

        assertEquals(0, result.exitCode());

        assertEquals(
                "test-error",
                result.stderr().trim()
        );
    }

    @Test
    void shouldCaptureNonZeroExitCode() {

        SshCommandResult result =
                sshClient.execute("exit 7");

        assertEquals(7, result.exitCode());
        assertFalse(result.isSuccessful());
    }

    @Test
    void shouldRejectFailedCheckedCommand() {

        assertThrows(
                ExternalIntegrationException.class,
                () -> sshClient.executeChecked("exit 1")
        );
    }

    @Test
    void shouldRejectEmptyCommand() {

        assertThrows(
                IllegalArgumentException.class,
                () -> sshClient.execute("")
        );
    }
}