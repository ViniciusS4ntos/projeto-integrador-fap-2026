package com.api.integration.ssh;

import com.api.config.ExecutionProperties;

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
class SftpClientIntegrationTest {

    @Autowired
    private SftpClient sftpClient;

    @Autowired
    private SshClient sshClient;

    @Autowired
    private ExecutionProperties properties;

    private final String slug =
            "sftp-test-" + UUID.randomUUID();

    private String remoteDirectory() {
        return properties.appsDir() + "/" + slug;
    }

    private String remoteFile() {
        return remoteDirectory() + "/.env";
    }

    @AfterEach
    void cleanup() {

        sshClient.executeChecked(
                "rm -rf -- '" + remoteDirectory() + "'"
        );
    }

    @Test
    void shouldUploadEnvironmentFile() {

        String content = "APP_ENV=development\n";

        String path = sftpClient.uploadEnvFile(
                slug,
                content
        );

        assertEquals(remoteFile(), path);

        SshCommandResult result =
                sshClient.executeChecked(
                        "cat '" + path + "'"
                );

        assertEquals(content, result.stdout());
    }

    @Test
    void shouldSetFilePermissionTo600() {

        sftpClient.uploadEnvFile(
                slug,
                "APP_ENV=test\n"
        );

        SshCommandResult result =
                sshClient.executeChecked(
                        "stat -c '%a' '" + remoteFile() + "'"
                );

        assertEquals("600", result.stdout().trim());
    }

    @Test
    void shouldSetDirectoryPermissionTo700() {

        sftpClient.uploadEnvFile(
                slug,
                "APP_ENV=test\n"
        );

        SshCommandResult result =
                sshClient.executeChecked(
                        "stat -c '%a' '" + remoteDirectory() + "'"
                );

        assertEquals("700", result.stdout().trim());
    }

    @Test
    void shouldReplaceExistingEnvironmentFile() {

        sftpClient.uploadEnvFile(
                slug,
                "VERSION=1\n"
        );

        sftpClient.uploadEnvFile(
                slug,
                "VERSION=2\n"
        );

        SshCommandResult result =
                sshClient.executeChecked(
                        "cat '" + remoteFile() + "'"
                );

        assertEquals(
                "VERSION=2\n",
                result.stdout()
        );
    }

    @Test
    void shouldRemoveTemporaryRemoteFiles() {

        sftpClient.uploadEnvFile(
                slug,
                "APP_ENV=test\n"
        );

        SshCommandResult result =
                sshClient.executeChecked(
                        "find '" + remoteDirectory()
                                + "' -name '.env-*'"
                );

        assertTrue(result.stdout().isBlank());
    }

    @Test
    void shouldRejectPathTraversal() {

        assertThrows(
                IllegalArgumentException.class,
                () -> sftpClient.uploadEnvFile(
                        "../invalid",
                        "APP_ENV=test\n"
                )
        );
    }

    @Test
    void shouldRejectInvalidSlug() {

        assertThrows(
                IllegalArgumentException.class,
                () -> sftpClient.uploadEnvFile(
                        "invalid;command",
                        "APP_ENV=test\n"
                )
        );
    }

    @Test
    void shouldRejectNullContent() {

        assertThrows(
                IllegalArgumentException.class,
                () -> sftpClient.uploadEnvFile(
                        slug,
                        null
                )
        );
    }

    @Test
    void shouldRejectOversizedFile() {

        String content =
                "A".repeat(1024 * 1024 + 1);

        assertThrows(
                IllegalArgumentException.class,
                () -> sftpClient.uploadEnvFile(
                        slug,
                        content
                )
        );
    }

    @Test
    void shouldUploadEmptyEnvironmentFile() {

        sftpClient.uploadEnvFile(slug, "");

        SshCommandResult result =
                sshClient.executeChecked(
                        "cat '" + remoteFile() + "'"
                );

        assertTrue(result.stdout().isEmpty());
    }
}