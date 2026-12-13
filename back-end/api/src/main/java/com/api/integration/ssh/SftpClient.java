package com.api.integration.ssh;

import com.api.config.ExecutionProperties;
import com.api.exception.ExternalIntegrationException;

import net.schmizz.sshj.SSHClient;
import net.schmizz.sshj.sftp.SFTPClient;

import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;

@Component
public class SftpClient {

    private static final int MAX_ENV_BYTES = 1024 * 1024;

    private final SshClient sshClient;
    private final ExecutionProperties properties;

    public SftpClient(
            SshClient sshClient,
            ExecutionProperties properties
    ) {
        this.sshClient = sshClient;
        this.properties = properties;
    }

    public String uploadEnvFile(
            String slug,
            String content
    ) {

        validateSlug(slug);

        if (content == null) {
            throw new IllegalArgumentException(
                    "Environment content must not be null."
            );
        }

        if (content.getBytes(StandardCharsets.UTF_8).length
                > MAX_ENV_BYTES) {

            throw new IllegalArgumentException(
                    "Environment file exceeds the allowed size."
            );
        }

        String remoteDirectory =
                properties.appsDir() + "/" + slug;

        String remoteFile =
                remoteDirectory + "/.env";

        String temporaryRemoteFile =
                remoteDirectory + "/.env-" + UUID.randomUUID();

        Path localFile = null;

        try {

            localFile = Files.createTempFile(
                    "fullfast-env-",
                    ".tmp"
            );

            Files.writeString(
                    localFile,
                    content,
                    StandardCharsets.UTF_8
            );

            try (
                    SSHClient connection = sshClient.connect();
                    SFTPClient sftp = connection.newSFTPClient()
            ) {

                sftp.mkdirs(remoteDirectory);

                if (sftp.lstat(remoteDirectory)
                        .getType()
                        != net.schmizz.sshj.sftp.FileMode.Type.DIRECTORY) {

                    throw new ExternalIntegrationException(
                            "Invalid remote application directory."
                    );
                }

                sftp.chmod(remoteDirectory, 0700);

                try {

                    sftp.put(
                            localFile.toString(),
                            temporaryRemoteFile
                    );

                    sftp.chmod(
                            temporaryRemoteFile,
                            0600
                    );

                    sshClient.executeChecked(
                            "mv -fT -- '"
                                    + temporaryRemoteFile
                                    + "' '"
                                    + remoteFile
                                    + "'"
                    );

                } finally {

                    try {
                        sftp.rm(temporaryRemoteFile);
                    } catch (Exception ignored) {
                        // Temporary file may already have been moved.
                    }
                }

                return remoteFile;
            }

        } catch (ExternalIntegrationException exception) {

            throw exception;

        } catch (Exception exception) {

            throw new ExternalIntegrationException(
                    "Could not upload application environment file."
            );

        } finally {

            if (localFile != null) {

                try {
                    Files.deleteIfExists(localFile);
                } catch (Exception ignored) {
                    // Do not expose environment file contents.
                }
            }
        }
    }

    private void validateSlug(String slug) {

        if (slug == null
                || !slug.matches(
                        "[a-z0-9][a-z0-9-]{0,127}"
                )) {

            throw new IllegalArgumentException(
                    "Invalid application slug."
            );
        }
    }
}