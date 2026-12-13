
package com.api.service;

import com.api.dto.response.DeploymentLogsResponse;
import com.api.entity.Application;
import com.api.repository.ApplicationRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class DeploymentLogsService {

    private final ApplicationRepository applicationRepository;
    private final int maxLines;

    public DeploymentLogsService(
        ApplicationRepository applicationRepository,
        @Value("${app.deployment.logs.max-lines:1000}")
        int maxLines
    ) {

        if (maxLines < 100) {

            throw new IllegalArgumentException(
                "Maximum log lines must be at least 100."
            );
        }

        this.applicationRepository = applicationRepository;
        this.maxLines = maxLines;
    }

    @Transactional(readOnly = true)
    public DeploymentLogsResponse getLogs(
        Long userId,
        Long applicationId,
        int lines
    ) {

        Application application = applicationRepository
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
                "Log lines must be between 1 and " + maxLines + "."
            );
        }

        // Remote log retrieval will be implemented in T9.

        throw new ResponseStatusException(
            HttpStatus.NOT_IMPLEMENTED,
            "Remote log retrieval is not available yet."
        );
    }
}
