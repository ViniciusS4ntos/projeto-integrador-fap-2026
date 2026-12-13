
package com.api.service;

import com.api.dto.response.DeploymentAcceptedResponse;
import com.api.entity.Application;
import com.api.entity.Deployment;
import com.api.entity.User;
import com.api.entity.enums.ApplicationStatus;
import com.api.entity.enums.DeploymentStatus;
import com.api.repository.ApplicationRepository;
import com.api.repository.DeploymentRepository;
import com.api.repository.UserRepository;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpStatus;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
class DeploymentServiceIntegrationTest {

    @Autowired
    private DeploymentService deploymentService;

    @Autowired
    private DeploymentRollbackService rollbackService;

    @Autowired
    private DeploymentLogsService logsService;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private ApplicationRepository applicationRepository;

    @Autowired
    private DeploymentRepository deploymentRepository;

    private User owner;
    private User anotherUser;
    private Application application;

    @BeforeEach
    void setUp() {

        owner = createUser(
            900001L,
            "deployment-owner"
        );

        anotherUser = createUser(
            900002L,
            "another-user"
        );

        application = new Application();

        application.setOwner(owner);
        application.setName("Deployment Test API");

        application.setSlug(
            "deployment-test-" + UUID.randomUUID()
        );

        application.setRepoOwner("deployment-owner");
        application.setRepoName("test-api");
        application.setBranch("main");
        application.setWorkflowFile("deploy.yml");
        application.setInternalPort(8080);
        application.setExternalPort(15001);
        application.setStatus(ApplicationStatus.CREATED);

        application =
            applicationRepository.saveAndFlush(application);
    }

    @Test
    void shouldCreatePendingDeployment() {

        DeploymentAcceptedResponse response =
            deploymentService.createDeployment(
                owner.getId(),
                application.getId()
            );

        assertNotNull(response.id());
        assertNotNull(response.deployId());
        assertNotNull(response.imageTag());

        assertEquals(
            DeploymentStatus.PENDING,
            response.status()
        );

        assertFalse(response.rollback());

        Deployment saved = deploymentRepository
            .findById(response.id())
            .orElseThrow();

        assertEquals(
            response.deployId(),
            saved.getDeployId()
        );

        assertEquals(
            response.imageTag(),
            saved.getImageTag()
        );

        assertNotNull(saved.getStartedAt());
        assertNull(saved.getFinishedAt());

        assertEquals(
            ApplicationStatus.QUEUED,
            saved.getApplication().getStatus()
        );
    }

    @Test
    void shouldRejectSecondActiveDeployment() {

        deploymentService.createDeployment(
            owner.getId(),
            application.getId()
        );

        ResponseStatusException exception =
            assertThrows(
                ResponseStatusException.class,
                () -> deploymentService.createDeployment(
                    owner.getId(),
                    application.getId()
                )
            );

        assertEquals(
            HttpStatus.CONFLICT,
            exception.getStatusCode()
        );
    }

    @Test
    void shouldRejectDeploymentFromAnotherUser() {

        ResponseStatusException exception =
            assertThrows(
                ResponseStatusException.class,
                () -> deploymentService.createDeployment(
                    anotherUser.getId(),
                    application.getId()
                )
            );

        assertEquals(
            HttpStatus.FORBIDDEN,
            exception.getStatusCode()
        );
    }

    @Test
    void shouldRejectMissingApplication() {

        ResponseStatusException exception =
            assertThrows(
                ResponseStatusException.class,
                () -> deploymentService.createDeployment(
                    owner.getId(),
                    Long.MAX_VALUE
                )
            );

        assertEquals(
            HttpStatus.NOT_FOUND,
            exception.getStatusCode()
        );
    }

    @Test
    void shouldReturnDeploymentHistory() {

        Deployment first = createHistoricalDeployment(
            "image-v1",
            DeploymentStatus.SUCCEEDED
        );

        Deployment second = createHistoricalDeployment(
            "image-v2",
            DeploymentStatus.FAILED
        );

        var history = deploymentService.listDeployments(
            owner.getId(),
            application.getId()
        );

        assertEquals(2, history.size());

        assertEquals(
            second.getId(),
            history.get(0).id()
        );

        assertEquals(
            first.getId(),
            history.get(1).id()
        );
    }

    @Test
    void shouldRejectHistoryFromAnotherUser() {

        ResponseStatusException exception =
            assertThrows(
                ResponseStatusException.class,
                () -> deploymentService.listDeployments(
                    anotherUser.getId(),
                    application.getId()
                )
            );

        assertEquals(
            HttpStatus.FORBIDDEN,
            exception.getStatusCode()
        );
    }

    @Test
    void shouldReturnDeploymentDetails() {

        Deployment deployment = createHistoricalDeployment(
            "image-v1",
            DeploymentStatus.SUCCEEDED
        );

        var response = deploymentService.getDeployment(
            owner.getId(),
            deployment.getId()
        );

        assertEquals(
            deployment.getId(),
            response.id()
        );

        assertEquals(
            "image-v1",
            response.imageTag()
        );

        assertEquals(
            owner.getName(),
            response.triggeredBy()
        );
    }

    @Test
    void shouldRejectDeploymentDetailsFromAnotherUser() {

        Deployment deployment = createHistoricalDeployment(
            "image-v1",
            DeploymentStatus.SUCCEEDED
        );

        ResponseStatusException exception =
            assertThrows(
                ResponseStatusException.class,
                () -> deploymentService.getDeployment(
                    anotherUser.getId(),
                    deployment.getId()
                )
            );

        assertEquals(
            HttpStatus.FORBIDDEN,
            exception.getStatusCode()
        );
    }

    @Test
    void shouldCreateRollbackUsingPreviousImage() {

        createHistoricalDeployment(
            "image-v1",
            DeploymentStatus.SUCCEEDED
        );

        Deployment current = createHistoricalDeployment(
            "image-v2",
            DeploymentStatus.FAILED
        );

        var response = rollbackService.rollback(
            owner.getId(),
            current.getId()
        );

        assertTrue(response.rollback());

        assertEquals(
            DeploymentStatus.ROLLBACK,
            response.status()
        );

        assertEquals(
            "image-v1",
            response.imageTag()
        );

        assertEquals(
            3,
            deploymentRepository
                .findByApplicationIdOrderByIdDesc(
                    application.getId()
                )
                .size()
        );

        assertEquals(
            ApplicationStatus.DEPLOYING,
            application.getStatus()
        );
    }

    @Test
    void shouldRejectRollbackWithoutPreviousVersion() {

        Deployment current = createHistoricalDeployment(
            "image-v1",
            DeploymentStatus.FAILED
        );

        ResponseStatusException exception =
            assertThrows(
                ResponseStatusException.class,
                () -> rollbackService.rollback(
                    owner.getId(),
                    current.getId()
                )
            );

        assertEquals(
            HttpStatus.CONFLICT,
            exception.getStatusCode()
        );
    }

    @Test
    void shouldRejectRollbackDuringActiveDeployment() {

        createHistoricalDeployment(
            "image-v1",
            DeploymentStatus.SUCCEEDED
        );

        Deployment current = createHistoricalDeployment(
            "image-v2",
            DeploymentStatus.FAILED
        );

        deploymentService.createDeployment(
            owner.getId(),
            application.getId()
        );

        ResponseStatusException exception =
            assertThrows(
                ResponseStatusException.class,
                () -> rollbackService.rollback(
                    owner.getId(),
                    current.getId()
                )
            );

        assertEquals(
            HttpStatus.CONFLICT,
            exception.getStatusCode()
        );
    }

    @Test
    void shouldRejectInvalidLogLines() {

        ResponseStatusException exception =
            assertThrows(
                ResponseStatusException.class,
                () -> logsService.getLogs(
                    owner.getId(),
                    application.getId(),
                    0
                )
            );

        assertEquals(
            HttpStatus.BAD_REQUEST,
            exception.getStatusCode()
        );
    }

    @Test
    void shouldRejectLogsFromAnotherUser() {

        ResponseStatusException exception =
            assertThrows(
                ResponseStatusException.class,
                () -> logsService.getLogs(
                    anotherUser.getId(),
                    application.getId(),
                    100
                )
            );

        assertEquals(
            HttpStatus.FORBIDDEN,
            exception.getStatusCode()
        );
    }

    @Test
    void shouldReportRemoteLogsNotImplemented() {

        ResponseStatusException exception =
            assertThrows(
                ResponseStatusException.class,
                () -> logsService.getLogs(
                    owner.getId(),
                    application.getId(),
                    100
                )
            );

        assertEquals(
            HttpStatus.NOT_IMPLEMENTED,
            exception.getStatusCode()
        );
    }

    private User createUser(
        Long githubId,
        String login
    ) {

        User user = new User();

        user.setGithubId(githubId);
        user.setGithubLogin(login);
        user.setName(login);
        user.setEmail(login + "@example.com");

        user.setEncryptedGithubToken("test-token");
        user.setGithubTokenIv("test-iv");
        user.setGithubTokenTag("test-tag");

        return userRepository.saveAndFlush(user);
    }

    private Deployment createHistoricalDeployment(
        String imageTag,
        DeploymentStatus status
    ) {

        Deployment deployment = new Deployment();

        deployment.setApplication(application);
        deployment.setTriggeredBy(owner);

        deployment.setDeployId(
            UUID.randomUUID().toString()
        );

        deployment.setImageTag(imageTag);
        deployment.setStatus(status);
        deployment.setRollback(false);
        deployment.setStartedAt(Instant.now());
        deployment.setFinishedAt(Instant.now());

        return deploymentRepository.saveAndFlush(
            deployment
        );
    }
}
