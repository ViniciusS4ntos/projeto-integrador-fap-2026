package com.api.integration.ssh;

import com.api.config.ExecutionProperties;
import com.api.exception.ExternalIntegrationException;

import org.junit.jupiter.api.AfterEach;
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
class DockerRemoteClientIntegrationTest {

    @Autowired
    private DockerRemoteClient dockerClient;

    @Autowired
    private SftpClient sftpClient;

    @Autowired
    private SshClient sshClient;

    @Autowired
    private ExecutionProperties properties;

    private static final String IMAGE = "nginx:alpine";

    private static final int INTERNAL_PORT = 80;

    private static final int EXTERNAL_PORT = 4020;

    private final String slug =
            "docker-test-" + UUID.randomUUID();

    private String startContainer() {

        dockerClient.pullImage(IMAGE);

        sftpClient.uploadEnvFile(
                slug,
                "APP_ENV=test\n"
        );

        return dockerClient.runContainer(
                slug,
                IMAGE,
                INTERNAL_PORT,
                EXTERNAL_PORT
        );
    }

    @AfterEach
    void cleanup() {

        String name =
                dockerClient.containerName(slug);

        try {

            if (dockerClient.containerExists(slug)) {

                sshClient.executeChecked(
                        "docker rm -f '" + name + "'"
                );
            }

        } finally {

            sshClient.executeChecked(
                    "rm -rf -- '"
                            + properties.appsDir()
                            + "/" + slug + "'"
            );
        }
    }

    @Test
    void shouldPullDockerImage() {

        assertDoesNotThrow(
                () -> dockerClient.pullImage(IMAGE)
        );

        SshCommandResult result =
                sshClient.executeChecked(
                        "docker image inspect nginx:alpine "
                                + "--format '{{.Id}}'"
                );

        assertFalse(result.stdout().isBlank());
    }

    @Test
    void shouldCreateContainer() {

        String containerId = startContainer();

        assertNotNull(containerId);

        assertTrue(
                containerId.matches("[a-f0-9]{64}")
        );

        assertTrue(
                dockerClient.containerExists(slug)
        );
    }

    @Test
    void shouldRemoveApplicationContainerAndEnvironmentFiles() {

        startContainer();

        dockerClient.removeApplication(slug);

        assertFalse(dockerClient.containerExists(slug));

        SshCommandResult result =
                sshClient.execute(
                        "test ! -e '"
                                + properties.appsDir()
                                + "/" + slug + "'"
                );

        assertEquals(0, result.exitCode());
    }

    @Test
    void shouldDetectRunningContainer() {

        startContainer();

        assertTrue(
                dockerClient.isContainerRunning(slug)
        );

        assertEquals(
                "running",
                dockerClient.getContainerStatus(slug)
        );
    }

    @Test
    void shouldStopContainer() {

        startContainer();

        dockerClient.stopContainer(slug);

        assertFalse(
                dockerClient.isContainerRunning(slug)
        );

        assertEquals(
                "exited",
                dockerClient.getContainerStatus(slug)
        );
    }

    @Test
    void shouldRemoveContainer() {

        startContainer();

        dockerClient.stopContainer(slug);

        dockerClient.removeContainer(slug);

        assertFalse(
                dockerClient.containerExists(slug)
        );
    }

    @Test
    void shouldRetrieveContainerLogs() {

        startContainer();

        String logs =
                dockerClient.getContainerLogs(slug, 100);

        assertNotNull(logs);
    }

    @Test
    void shouldInjectEnvironmentVariables() {

        startContainer();

        String name =
                dockerClient.containerName(slug);

        SshCommandResult result =
                sshClient.executeChecked(
                        "docker exec '" + name
                                + "' printenv APP_ENV"
                );

        assertEquals(
                "test",
                result.stdout().trim()
        );
    }

    @Test
    void shouldExposeConfiguredPort() {

        startContainer();

        String name =
                dockerClient.containerName(slug);

        SshCommandResult result =
                sshClient.executeChecked(
                        "docker port '" + name + "' 80/tcp"
                );

        assertTrue(
                result.stdout().contains(":4020")
        );
    }

    @Test
    void shouldHandleMissingContainer() {

        assertFalse(
                dockerClient.containerExists(slug)
        );

        assertFalse(
                dockerClient.isContainerRunning(slug)
        );

        assertEquals(
                "not_found",
                dockerClient.getContainerStatus(slug)
        );
    }

    @Test
    void shouldRejectInvalidImage() {

        assertThrows(
                IllegalArgumentException.class,
                () -> dockerClient.pullImage(
                        "nginx; invalid-command"
                )
        );
    }

    @Test
    void shouldRejectInvalidPort() {

        assertThrows(
                IllegalArgumentException.class,
                () -> dockerClient.runContainer(
                        slug,
                        IMAGE,
                        0,
                        EXTERNAL_PORT
                )
        );
    }

    @Test
    void shouldRejectInvalidSlug() {

        assertThrows(
                IllegalArgumentException.class,
                () -> dockerClient.containerName(
                        "../invalid"
                )
        );
    }

    @Test
    void shouldRejectInvalidLogLimit() {

        assertThrows(
                IllegalArgumentException.class,
                () -> dockerClient.getContainerLogs(
                        slug,
                        0
                )
        );
    }

    @Test
    void shouldRejectLogsFromMissingContainer() {

        assertThrows(
                ExternalIntegrationException.class,
                () -> dockerClient.getContainerLogs(
                        slug,
                        100
                )
        );
    }

    @Test
    void shouldHandleMissingImage() {

        assertThrows(
                ExternalIntegrationException.class,
                () -> dockerClient.pullImage(
                        "nginx:fullfast-invalid-"
                                + UUID.randomUUID()
                )
        );
    }
}