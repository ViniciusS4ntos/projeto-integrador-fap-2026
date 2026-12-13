
package com.api.service;

import com.api.controller.DeploymentController;
import com.api.dto.response.DeploymentAcceptedResponse;
import com.api.dto.response.DeploymentLogsResponse;
import com.api.dto.response.DeploymentResponse;
import com.api.entity.enums.DeploymentStatus;
import com.api.exception.GlobalExceptionHandler;
import com.api.exception.ExternalIntegrationException;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.List;

import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class DeploymentControllerTest {

    private MockMvc mockMvc;

    private DeploymentService deploymentService;
    private DeploymentDispatchService dispatchService;
    private DeploymentAsyncService asyncService;
    private DeploymentRollbackService rollbackService;
    private DeploymentLogsService logsService;

    private UsernamePasswordAuthenticationToken authentication;

    @BeforeEach
    void setUp() {

        deploymentService = mock(DeploymentService.class);
        dispatchService = mock(DeploymentDispatchService.class);
        asyncService = mock(DeploymentAsyncService.class);
        rollbackService = mock(DeploymentRollbackService.class);
        logsService = mock(DeploymentLogsService.class);

        DeploymentController controller =
            new DeploymentController(
                deploymentService,
                dispatchService,
                asyncService,
                rollbackService,
                logsService
            );

        mockMvc = MockMvcBuilders
            .standaloneSetup(controller)
            .setControllerAdvice(new GlobalExceptionHandler())
            .build();

        authentication =
            new UsernamePasswordAuthenticationToken(
                1L,
                null,
                List.of()
            );
    }

    @Test
    void shouldAcceptDeployment() throws Exception {

        var response = new DeploymentAcceptedResponse(
            20L,
            10L,
            "test-deployment",
            "deploy-test",
            DeploymentStatus.RUNNING,
            false,
            "Deployment accepted."
        );

        when(dispatchService.deploy(1L, 10L))
            .thenReturn(response);

        mockMvc.perform(
            post("/api/applications/10/deploy")
                .principal(authentication)
        )
            .andExpect(status().isAccepted())
            .andExpect(jsonPath("$.id").value(20))
            .andExpect(jsonPath("$.applicationId").value(10))
            .andExpect(jsonPath("$.status").value("RUNNING"));

        verify(asyncService).monitor(1L, 20L);
    }

    @Test
    void shouldRejectConcurrentDeployment() throws Exception {

        when(dispatchService.deploy(1L, 10L))
            .thenThrow(new ResponseStatusException(
                HttpStatus.CONFLICT,
                "Active deployment exists."
            ));

        mockMvc.perform(
            post("/api/applications/10/deploy")
                .principal(authentication)
        )
            .andExpect(status().isConflict());

        verifyNoInteractions(asyncService);
    }

    @Test
    void shouldRejectUnauthorizedDeployment() throws Exception {

        mockMvc.perform(
            post("/api/applications/10/deploy")
        )
            .andExpect(status().isUnauthorized());

        verifyNoInteractions(dispatchService);
    }

    @Test
    void shouldRejectDeploymentFromAnotherUser()
        throws Exception {

        when(dispatchService.deploy(1L, 10L))
            .thenThrow(new ResponseStatusException(
                HttpStatus.FORBIDDEN,
                "Access denied."
            ));

        mockMvc.perform(
            post("/api/applications/10/deploy")
                .principal(authentication)
        )
            .andExpect(status().isForbidden());
    }

    @Test
    void shouldReturnBadGatewayWhenGithubFails()
        throws Exception {

        when(dispatchService.deploy(1L, 10L))
            .thenThrow(new ExternalIntegrationException(
                "GitHub integration failed."
            ));

        mockMvc.perform(
            post("/api/applications/10/deploy")
                .principal(authentication)
        )
            .andExpect(status().isBadGateway());

        verifyNoInteractions(asyncService);
    }

    @Test
    void shouldReturnDeploymentHistory() throws Exception {

        DeploymentResponse response = createResponse();

        when(deploymentService.listDeployments(1L, 10L))
            .thenReturn(List.of(response));

        mockMvc.perform(
            get("/api/applications/10/deployments")
                .principal(authentication)
        )
            .andExpect(status().isOk())
            .andExpect(jsonPath("$[0].id").value(20))
            .andExpect(jsonPath("$[0].status").value("SUCCEEDED"));
    }

    @Test
    void shouldReturnDeploymentDetails() throws Exception {

        DeploymentResponse response = createResponse();

        when(deploymentService.getDeployment(1L, 20L))
            .thenReturn(response);

        mockMvc.perform(
            get("/api/deployments/20")
                .principal(authentication)
        )
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.id").value(20))
            .andExpect(jsonPath("$.imageTag").value("deploy-test"));
    }

    @Test
    void shouldReturnNotFoundForMissingDeployment()
        throws Exception {

        when(deploymentService.getDeployment(1L, 999L))
            .thenThrow(new ResponseStatusException(
                HttpStatus.NOT_FOUND,
                "Deployment not found."
            ));

        mockMvc.perform(
            get("/api/deployments/999")
                .principal(authentication)
        )
            .andExpect(status().isNotFound());
    }

    @Test
    void shouldAcceptRollback() throws Exception {

        var response = new DeploymentAcceptedResponse(
            21L,
            10L,
            "rollback-deployment",
            "deploy-previous",
            DeploymentStatus.ROLLBACK,
            true,
            "Rollback registered."
        );

        when(rollbackService.rollback(1L, 20L))
            .thenReturn(response);

        mockMvc.perform(
            post("/api/deployments/20/rollback")
                .principal(authentication)
        )
            .andExpect(status().isAccepted())
            .andExpect(jsonPath("$.rollback").value(true))
            .andExpect(jsonPath("$.status").value("ROLLBACK"));
    }

    @Test
    void shouldRejectRollbackWithoutPreviousVersion()
        throws Exception {

        when(rollbackService.rollback(1L, 20L))
            .thenThrow(new ResponseStatusException(
                HttpStatus.CONFLICT,
                "No previous version."
            ));

        mockMvc.perform(
            post("/api/deployments/20/rollback")
                .principal(authentication)
        )
            .andExpect(status().isConflict());
    }

    @Test
    void shouldUseDefaultLogLines() throws Exception {

        when(logsService.getLogs(1L, 10L, 100))
            .thenReturn(new DeploymentLogsResponse(
                10L,
                100,
                "Application started."
            ));

        mockMvc.perform(
            get("/api/applications/10/logs")
                .principal(authentication)
        )
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.lines").value(100));

        verify(logsService).getLogs(1L, 10L, 100);
    }

    @Test
    void shouldAcceptCustomLogLines() throws Exception {

        when(logsService.getLogs(1L, 10L, 50))
            .thenReturn(new DeploymentLogsResponse(
                10L,
                50,
                "Application started."
            ));

        mockMvc.perform(
            get("/api/applications/10/logs")
                .param("lines", "50")
                .principal(authentication)
        )
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.lines").value(50));
    }

    @Test
    void shouldRejectInvalidLogLines() throws Exception {

        when(logsService.getLogs(1L, 10L, 0))
            .thenThrow(new ResponseStatusException(
                HttpStatus.BAD_REQUEST,
                "Invalid lines."
            ));

        mockMvc.perform(
            get("/api/applications/10/logs")
                .param("lines", "0")
                .principal(authentication)
        )
            .andExpect(status().isBadRequest());
    }

    @Test
    void shouldRejectNonNumericLogLines() throws Exception {

        mockMvc.perform(
            get("/api/applications/10/logs")
                .param("lines", "abc")
                .principal(authentication)
        )
            .andExpect(status().isBadRequest());

        verifyNoInteractions(logsService);
    }

    private DeploymentResponse createResponse() {

        return new DeploymentResponse(
            20L,
            10L,
            "test-deployment",
            "deploy-test",
            DeploymentStatus.SUCCEEDED,
            false,
            "Test User",
            null,
            Instant.now().minusSeconds(60),
            Instant.now()
        );
    }
}
