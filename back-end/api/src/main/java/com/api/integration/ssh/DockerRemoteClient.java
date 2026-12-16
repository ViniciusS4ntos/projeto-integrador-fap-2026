package com.api.integration.ssh;

import com.api.config.ExecutionProperties;
import com.api.exception.ExternalIntegrationException;

import org.springframework.stereotype.Component;

@Component
public class DockerRemoteClient {

    private final SshClient sshClient;
    private final ExecutionProperties properties;

    public DockerRemoteClient(
            SshClient sshClient,
            ExecutionProperties properties
    ) {
        this.sshClient = sshClient;
        this.properties = properties;
    }

    public void pullImage(String image) {

        validateImage(image);

        sshClient.executeChecked(
                "docker pull '" + image + "'"
        );
    }

    public boolean containerExists(String slug) {

        String name = containerName(slug);

        SshCommandResult result =
                sshClient.executeChecked(
                        "docker container ls -a "
                                + "--filter 'name=^/"
                                + name + "$' "
                                + "--format '{{.Names}}'"
                );

        return result.stdout()
                .lines()
                .anyMatch(name::equals);
    }

    public void stopContainer(String slug) {

        String name = containerName(slug);

        if (containerExists(slug)) {

            sshClient.executeChecked(
                    "docker stop '" + name + "'"
            );
        }
    }

    public void removeContainer(String slug) {

        String name = containerName(slug);

        if (containerExists(slug)) {

            sshClient.executeChecked(
                    "docker rm '" + name + "'"
            );
        }
    }

    public void removeApplication(String slug) {

        stopContainer(slug);
        removeContainer(slug);

        sshClient.executeChecked(
                "rm -rf -- '"
                        + properties.appsDir()
                        + "/" + slug + "'"
        );
    }

    public String runContainer(
            String slug,
            String image,
            int internalPort,
            int externalPort
    ) {

        String name = containerName(slug);

        validateImage(image);
        validatePort(internalPort);
        validatePort(externalPort);

        String envFile =
                properties.appsDir()
                        + "/" + slug + "/.env";

        String command =
                "docker run -d"
                        + " --name '" + name + "'"
                        + " --network '"
                        + properties.dockerNetwork() + "'"
                        + " --restart unless-stopped"
                        + " --env-file '" + envFile + "'"
                        + " -p " + externalPort
                        + ":" + internalPort
                        + " '" + image + "'";

        SshCommandResult result =
                sshClient.executeChecked(command);

        String containerId =
                result.stdout().trim();

        if (!containerId.matches("[a-f0-9]{64}")) {

            throw new ExternalIntegrationException(
                    "Docker did not return a valid container ID."
            );
        }

        return containerId;
    }

    public boolean isContainerRunning(String slug) {

        String name = containerName(slug);

        if (!containerExists(slug)) {
            return false;
        }

        SshCommandResult result =
                sshClient.executeChecked(
                        "docker inspect "
                                + "--format '{{.State.Running}}' "
                                + "'" + name + "'"
                );

        return "true".equals(
                result.stdout().trim()
        );
    }

    public String getContainerStatus(String slug) {

        String name = containerName(slug);

        if (!containerExists(slug)) {
            return "not_found";
        }

        SshCommandResult result =
                sshClient.executeChecked(
                        "docker inspect "
                                + "--format '{{.State.Status}}' "
                                + "'" + name + "'"
                );

        return result.stdout().trim();
    }

    public String getContainerLogs(
            String slug,
            int lines
    ) {

        String name = containerName(slug);

        if (lines < 1 || lines > 1000) {

            throw new IllegalArgumentException(
                    "Invalid number of log lines."
            );
        }

        if (!containerExists(slug)) {

            throw new ExternalIntegrationException(
                    "Application container was not found."
            );
        }

        SshCommandResult result =
                sshClient.executeChecked(
                        "docker logs --tail "
                                + lines
                                + " '" + name + "'"
                );

        String stdout = result.stdout();
        String stderr = result.stderr();

        if (stdout.isBlank()) {
            return stderr;
        }

        if (stderr.isBlank()) {
            return stdout;
        }

        return stdout + "\n" + stderr;
    }

    public String containerName(String slug) {

        validateSlug(slug);

        return "fullfast-" + slug;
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

    private void validateImage(String image) {

        if (image == null
                || image.length() > 512
                || !image.matches(
                        "[a-z0-9][a-z0-9._/-]*"
                                + "(:[a-zA-Z0-9_][a-zA-Z0-9_.-]{0,127})?"
                )) {

            throw new IllegalArgumentException(
                    "Invalid Docker image reference."
            );
        }
    }

    private void validatePort(int port) {

        if (port < 1 || port > 65535) {

            throw new IllegalArgumentException(
                    "Invalid container port."
            );
        }
    }
}