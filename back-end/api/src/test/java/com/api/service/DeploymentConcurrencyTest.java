
package com.api.service;

import com.api.entity.Application;
import com.api.entity.User;
import com.api.entity.enums.ApplicationStatus;
import com.api.entity.enums.DeploymentStatus;
import com.api.repository.ApplicationRepository;
import com.api.repository.DeploymentRepository;
import com.api.repository.UserRepository;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@ActiveProfiles("test")
class DeploymentConcurrencyTest {

    @Autowired
    private DeploymentService deploymentService;

    @Autowired
    private ApplicationRepository applicationRepository;

    @Autowired
    private DeploymentRepository deploymentRepository;

    @Autowired
    private UserRepository userRepository;

    private Long userId;
    private Long applicationId;

    @BeforeEach
    void setUp() {

        User user = new User();

        user.setGithubId(950001L);
        user.setGithubLogin("concurrency-user");
        user.setName("Concurrency User");
        user.setEmail("concurrency@example.com");

        user.setEncryptedGithubToken("encrypted-token");
        user.setGithubTokenIv("test-iv");
        user.setGithubTokenTag("test-tag");

        user = userRepository.saveAndFlush(user);

        userId = user.getId();

        Application application = new Application();

        application.setOwner(user);
        application.setName("Concurrency Test");

        application.setSlug(
            "concurrency-" + UUID.randomUUID()
        );

        application.setRepoOwner("concurrency-user");
        application.setRepoName("test-api");
        application.setBranch("main");
        application.setWorkflowFile("deploy.yml");

        application.setInternalPort(8080);
        application.setExternalPort(15999);

        application.setStatus(ApplicationStatus.CREATED);

        application = applicationRepository
            .saveAndFlush(application);

        applicationId = application.getId();
    }

    @AfterEach
    void cleanUp() {

        if (applicationId != null) {

            deploymentRepository.deleteAll(
                deploymentRepository
                    .findByApplicationId(applicationId)
            );

            applicationRepository.deleteById(applicationId);
        }

        if (userId != null) {
            userRepository.deleteById(userId);
        }
    }

    @Test
    void shouldAllowOnlyOneConcurrentDeployment()
        throws Exception {

        ExecutorService executor =
            Executors.newFixedThreadPool(2);

        CountDownLatch ready =
            new CountDownLatch(2);

        CountDownLatch start =
            new CountDownLatch(1);

        try {

            Future<Integer> first = executor.submit(() -> {

                ready.countDown();

                if (!start.await(5, TimeUnit.SECONDS)) {
                    throw new IllegalStateException(
                        "Start signal timed out."
                    );
                }

                return attemptDeployment();
            });

            Future<Integer> second = executor.submit(() -> {

                ready.countDown();

                if (!start.await(5, TimeUnit.SECONDS)) {
                    throw new IllegalStateException(
                        "Start signal timed out."
                    );
                }

                return attemptDeployment();
            });

            assertTrue(
                ready.await(5, TimeUnit.SECONDS)
            );

            start.countDown();

            int firstResult =
                first.get(15, TimeUnit.SECONDS);

            int secondResult =
                second.get(15, TimeUnit.SECONDS);

            int successfulRequests = 0;
            int rejectedRequests = 0;

            if (firstResult == 202) {
                successfulRequests++;
            }

            if (secondResult == 202) {
                successfulRequests++;
            }

            if (firstResult == 409) {
                rejectedRequests++;
            }

            if (secondResult == 409) {
                rejectedRequests++;
            }

            assertEquals(1, successfulRequests);
            assertEquals(1, rejectedRequests);

            var deployments =
                deploymentRepository
                    .findByApplicationId(applicationId);

            assertEquals(1, deployments.size());

            assertEquals(
                DeploymentStatus.PENDING,
                deployments.get(0).getStatus()
            );

            Application application =
                applicationRepository
                    .findById(applicationId)
                    .orElseThrow();

            assertEquals(
                ApplicationStatus.QUEUED,
                application.getStatus()
            );

        } finally {

            start.countDown();

            executor.shutdownNow();

            executor.awaitTermination(
                15,
                TimeUnit.SECONDS
            );
        }
    }

    private int attemptDeployment() {

        try {

            deploymentService.createDeployment(
                userId,
                applicationId
            );

            return 202;

        } catch (ResponseStatusException exception) {

            if (exception.getStatusCode()
                .equals(HttpStatus.CONFLICT)) {

                return 409;
            }

            throw exception;
        }
    }
}
