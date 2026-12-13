package com.api.service;

import com.api.dto.response.DeploymentLogsResponse;
import com.api.entity.Application;
import com.api.entity.EnvVariable;
import com.api.exception.ExternalIntegrationException;
import com.api.integration.ssh.DockerRemoteClient;
import com.api.repository.ApplicationRepository;
import com.api.repository.EnvVariableRepository;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

@Service
public class DeploymentLogsService {

    private final ApplicationRepository applicationRepository;
    private final EnvVariableRepository envVariableRepository;
    private final DockerRemoteClient dockerClient;
    private final CryptoService cryptoService;
    private final TransactionTemplate transactionTemplate;

    private final int maxLines;

    public DeploymentLogsService(
            ApplicationRepository applicationRepository,
            EnvVariableRepository envVariableRepository,
            DockerRemoteClient dockerClient,
            CryptoService cryptoService,
            TransactionTemplate transactionTemplate,
            @Value("${app.deployment.logs.max-lines:1000}")
            int maxLines
    ) {

        if (maxLines < 100 || maxLines > 1000) {

            throw new IllegalArgumentException(
                    "Maximum log lines must be between 100 and 1000."
            );
        }

        this.applicationRepository = applicationRepository;
        this.envVariableRepository = envVariableRepository;
        this.dockerClient = dockerClient;
        this.cryptoService = cryptoService;
        this.transactionTemplate = transactionTemplate;
        this.maxLines = maxLines;
    }

    public DeploymentLogsResponse getLogs(
            Long userId,
            Long applicationId,
            int lines
    ) {

        LogAccessData data = loadAccessData(
                userId,
                applicationId,
                lines
        );

        try {

            List<String> sensitiveValues =
                    decryptSensitiveValues(data);

            String logs = dockerClient.getContainerLogs(
                    data.slug(),
                    lines
            );

            if (logs == null) {
                logs = "";
            }

            String sanitizedLogs = sanitizeLogs(
                    logs,
                    sensitiveValues
            );

            return new DeploymentLogsResponse(
                    applicationId,
                    lines,
                    sanitizedLogs
            );

        } catch (RuntimeException exception) {

            throw new ExternalIntegrationException(
                    "Unable to retrieve application logs safely."
            );
        }
    }

    private LogAccessData loadAccessData(
            Long userId,
            Long applicationId,
            int lines
    ) {

        return transactionTemplate.execute(status -> {

            Application application =
                    applicationRepository
                            .findById(applicationId)
                            .orElseThrow(() ->
                                    new ResponseStatusException(
                                            HttpStatus.NOT_FOUND,
                                            "Application not found."
                                    )
                            );

            if (!application.getOwner()
                    .getId()
                    .equals(userId)) {

                throw new ResponseStatusException(
                        HttpStatus.FORBIDDEN,
                        "Access denied to this application."
                );
            }

            if (lines < 1 || lines > maxLines) {

                throw new ResponseStatusException(
                        HttpStatus.BAD_REQUEST,
                        "Invalid number of log lines."
                );
            }

            List<EncryptedValue> encryptedValues =
                    envVariableRepository
                            .findByApplicationId(applicationId)
                            .stream()
                            .map(this::toEncryptedValue)
                            .toList();

            return new LogAccessData(
                    application.getSlug(),
                    encryptedValues
            );
        });
    }

    private EncryptedValue toEncryptedValue(
            EnvVariable variable
    ) {

        return new EncryptedValue(
                variable.getEncryptedValue(),
                variable.getIv(),
                variable.getAuthTag()
        );
    }

    private List<String> decryptSensitiveValues(
            LogAccessData data
    ) {

        List<String> values = new ArrayList<>();

        for (EncryptedValue encrypted :
                data.encryptedValues()) {

            String value = cryptoService.decrypt(
                    encrypted.cipherText(),
                    encrypted.iv(),
                    encrypted.authTag()
            );

            if (value != null && !value.isEmpty()) {
                values.add(value);
            }
        }

        // Replace longer values first.

        values.sort(
                Comparator.comparingInt(String::length)
                        .reversed()
        );

        return values;
    }

    private String sanitizeLogs(
            String logs,
            List<String> sensitiveValues
    ) {

        if (sensitiveValues.isEmpty()) {
            return logs;
        }

        StringBuilder sanitized = new StringBuilder();

        int index = 0;

        while (index < logs.length()) {

            String matchedValue = null;

            for (String value : sensitiveValues) {

                if (logs.startsWith(value, index)) {

                    matchedValue = value;
                    break;
                }
            }

            if (matchedValue != null) {

                sanitized.append("[REDACTED]");
                index += matchedValue.length();

            } else {

                sanitized.append(logs.charAt(index));
                index++;
            }
        }

        return sanitized.toString();
    }

    private record EncryptedValue(
            String cipherText,
            String iv,
            String authTag
    ) {

        @Override
        public String toString() {
            return "EncryptedValue[REDACTED]";
        }
    }

    private record LogAccessData(
            String slug,
            List<EncryptedValue> encryptedValues
    ) {

        @Override
        public String toString() {
            return "LogAccessData[REDACTED]";
        }
    }
}