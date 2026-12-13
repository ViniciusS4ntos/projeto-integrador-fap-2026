package com.api.integration.ssh;

import com.api.config.AppProperties;
import com.api.exception.ExternalIntegrationException;

import net.schmizz.sshj.SSHClient;
import net.schmizz.sshj.connection.channel.direct.Session;

import org.springframework.stereotype.Component;

import java.io.File;
import java.io.InputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

@Component
public class SshClient {

    private static final int MAX_OUTPUT_BYTES = 1024 * 1024;

    private final AppProperties.Ssh properties;

    public SshClient(AppProperties appProperties) {
        this.properties = appProperties.ssh();
    }

    public SSHClient connect() {

        if (properties.host() == null
                || properties.host().isBlank()) {

            throw new ExternalIntegrationException(
                    "SSH connection is not configured."
            );
        }

        SSHClient client = new SSHClient();

        try {

            client.setConnectTimeout(
                    properties.connectionTimeoutMs()
            );

            client.setTimeout(
                    properties.commandTimeoutMs()
            );

            client.loadKnownHosts(
                    new File(properties.knownHostsPath())
            );

            client.connect(
                    properties.host(),
                    properties.port()
            );

            client.authPublickey(
                    properties.username(),
                    client.loadKeys(
                            properties.privateKeyPath()
                    )
            );

            return client;

        } catch (Exception exception) {

            try {
                client.close();
            } catch (Exception ignored) {
                // Do not expose connection details.
            }

            throw new ExternalIntegrationException(
                    "Could not establish a secure SSH connection."
            );
        }
    }

    public SshCommandResult execute(String command) {

        if (command == null || command.isBlank()) {
            throw new IllegalArgumentException(
                    "SSH command must not be empty."
            );
        }

        ExecutorService executor =
                Executors.newVirtualThreadPerTaskExecutor();

        try (
                SSHClient client = connect();
                Session session = client.startSession();
                Session.Command remoteCommand = session.exec(command)
        ) {

            long deadline = System.nanoTime()
                    + TimeUnit.MILLISECONDS.toNanos(
                            properties.commandTimeoutMs()
                    );

            Future<String> stdout = executor.submit(
                    () -> readOutput(
                            remoteCommand.getInputStream()
                    )
            );

            Future<String> stderr = executor.submit(
                    () -> readOutput(
                            remoteCommand.getErrorStream()
                    )
            );

            remoteCommand.join(
                    properties.commandTimeoutMs(),
                    TimeUnit.MILLISECONDS
            );

            Integer exitCode = remoteCommand.getExitStatus();

            if (exitCode == null) {

                throw new ExternalIntegrationException(
                        "Remote command timed out or did not return an exit status."
                );
            }

            String output = stdout.get(
                    Math.max(0, deadline - System.nanoTime()),
                    TimeUnit.NANOSECONDS
            );

            String error = stderr.get(
                    Math.max(0, deadline - System.nanoTime()),
                    TimeUnit.NANOSECONDS
            );

            return new SshCommandResult(
                    exitCode,
                    output,
                    error
            );

        } catch (InterruptedException exception) {

            Thread.currentThread().interrupt();

            throw new ExternalIntegrationException(
                    "Remote command execution was interrupted."
            );

        } catch (ExternalIntegrationException exception) {

            throw exception;

        } catch (Exception exception) {

            throw new ExternalIntegrationException(
                    "Remote command execution failed."
            );

        } finally {

            executor.shutdownNow();
        }
    }

    public SshCommandResult executeChecked(String command) {

        SshCommandResult result = execute(command);

        if (!result.isSuccessful()) {

            throw new ExternalIntegrationException(
                    "Remote command returned a non-zero exit code."
            );
        }

        return result;
    }

    private String readOutput(InputStream input)
            throws IOException {

        byte[] buffer = new byte[8192];

        java.io.ByteArrayOutputStream output =
                new java.io.ByteArrayOutputStream();

        int bytesRead;
        boolean truncated = false;

        while ((bytesRead = input.read(buffer)) != -1) {

            int remaining = MAX_OUTPUT_BYTES - output.size();

            if (remaining > 0) {

                output.write(
                        buffer,
                        0,
                        Math.min(bytesRead, remaining)
                );
            }

            if (bytesRead > remaining) {
                truncated = true;
            }
        }

        String result = output.toString(
                StandardCharsets.UTF_8
        );

        return truncated
                ? result + "\n[Output truncated]"
                : result;
    }
}