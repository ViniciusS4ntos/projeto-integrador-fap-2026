package com.api.controller;

import com.api.dto.response.DeploymentAcceptedResponse;
import com.api.dto.response.DeploymentResponse;
import com.api.dto.response.DeploymentLogsResponse;

import com.api.service.DeploymentService;
import com.api.service.DeploymentDispatchService;
import com.api.service.DeploymentAsyncService;
import com.api.service.DeploymentRollbackService;
import com.api.service.DeploymentLogsService;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

@RestController
@RequestMapping("/api")
public class DeploymentController {

    private final DeploymentService deploymentService;
    private final DeploymentDispatchService dispatchService;
    private final DeploymentAsyncService asyncService;
    private final DeploymentRollbackService rollbackService;
    private final DeploymentLogsService logsService;

    public DeploymentController(
            DeploymentService deploymentService,
            DeploymentDispatchService dispatchService,
            DeploymentAsyncService asyncService,
            DeploymentRollbackService rollbackService,
            DeploymentLogsService logsService
    ) {

        this.deploymentService = deploymentService;
        this.dispatchService = dispatchService;
        this.asyncService = asyncService;
        this.rollbackService = rollbackService;
        this.logsService = logsService;
    }

    // Start deployment

    @PostMapping("/applications/{applicationId}/deploy")
    public ResponseEntity<DeploymentAcceptedResponse> deploy(
            Authentication authentication,
            @PathVariable Long applicationId
    ) {

        Long userId = extractUserId(authentication);

        DeploymentAcceptedResponse response =
                dispatchService.deploy(
                        userId,
                        applicationId
                );

        asyncService.monitor(
                userId,
                response.id()
        );

        return ResponseEntity
                .status(HttpStatus.ACCEPTED)
                .body(response);
    }

    // List deployment history

    @GetMapping("/applications/{applicationId}/deployments")
    public ResponseEntity<List<DeploymentResponse>> listDeployments(
            Authentication authentication,
            @PathVariable Long applicationId
    ) {

        Long userId = extractUserId(authentication);

        return ResponseEntity.ok(
                deploymentService.listDeployments(
                        userId,
                        applicationId
                )
        );
    }

    // Get deployment details

    @GetMapping("/deployments/{deploymentId}")
    public ResponseEntity<DeploymentResponse> getDeployment(
            Authentication authentication,
            @PathVariable Long deploymentId
    ) {

        Long userId = extractUserId(authentication);

        return ResponseEntity.ok(
                deploymentService.getDeployment(
                        userId,
                        deploymentId
                )
        );
    }

    // Rollback deployment

    @PostMapping("/deployments/{deploymentId}/rollback")
    public ResponseEntity<DeploymentAcceptedResponse> rollback(
            Authentication authentication,
            @PathVariable Long deploymentId
    ) {

        Long userId = extractUserId(authentication);

        DeploymentAcceptedResponse response =
                rollbackService.rollback(
                        userId,
                        deploymentId
                );

        // Execute the newly registered rollback asynchronously.

        asyncService.executeRollback(
                userId,
                response.id()
        );

        return ResponseEntity
                .status(HttpStatus.ACCEPTED)
                .body(response);
    }

    // Retrieve application logs

    @GetMapping("/applications/{applicationId}/logs")
    public ResponseEntity<DeploymentLogsResponse> getLogs(
            Authentication authentication,
            @PathVariable Long applicationId,
            @RequestParam(defaultValue = "100") int lines
    ) {

        Long userId = extractUserId(authentication);

        return ResponseEntity.ok(
                logsService.getLogs(
                        userId,
                        applicationId,
                        lines
                )
        );
    }

    // Extract authenticated user ID

    private Long extractUserId(
            Authentication authentication
    ) {

        if (authentication == null
                || !authentication.isAuthenticated()
                || authentication.getPrincipal() == null) {

            throw new ResponseStatusException(
                    HttpStatus.UNAUTHORIZED,
                    "Authentication required."
            );
        }

        Object principal =
                authentication.getPrincipal();

        if (principal instanceof Long id) {

            return id;
        }

        if (principal instanceof Number number) {

            return number.longValue();
        }

        try {

            return Long.valueOf(
                    principal.toString()
            );

        } catch (NumberFormatException exception) {

            throw new ResponseStatusException(
                    HttpStatus.UNAUTHORIZED,
                    "Invalid authenticated principal."
            );
        }
    }
}