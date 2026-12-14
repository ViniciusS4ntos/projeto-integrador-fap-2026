
package com.api.repository;

import java.time.Instant;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import com.api.entity.Application;
import com.api.entity.Deployment;
import com.api.entity.EnvVariable;
import com.api.entity.User;
import com.api.entity.enums.ApplicationStatus;
import com.api.entity.enums.DeploymentStatus;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
class RepositoryIntegrationTest {

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private ApplicationRepository applicationRepository;

    @Autowired
    private EnvVariableRepository envVariableRepository;

    @Autowired
    private DeploymentRepository deploymentRepository;

    @Test
    void shouldPersistAndQueryAllEntities() {

        

        User user = new User();

        user.setGithubId(123456L);
        user.setGithubLogin("test-user");
        user.setName("Test User");
        user.setEmail("test@example.com");
        user.setEncryptedGithubToken("encrypted-token-test");
        user.setGithubTokenIv("iv-test");
        user.setGithubTokenTag("tag-test");

        user = userRepository.saveAndFlush(user);

        assertNotNull(user.getId());
        assertNotNull(user.getCreatedAt());
        assertTrue(userRepository.existsByGithubId(123456L));

        assertEquals(
            user.getId(),
            userRepository.findByGithubId(123456L)
                .orElseThrow().getId()
        );

        

        Application application = new Application();

        application.setOwner(user);
        application.setName("Test API");
        application.setSlug("test-api");
        application.setRepoOwner("test-user");
        application.setRepoName("test-repository");
        application.setBranch("main");
        application.setWorkflowFile("deploy.yml");
        application.setInternalPort(8080);
        application.setExternalPort(10001);
        application.setStatus(ApplicationStatus.CREATED);

        application = applicationRepository.saveAndFlush(application);

        assertNotNull(application.getId());
        assertTrue(applicationRepository.existsBySlug("test-api"));
        assertTrue(applicationRepository.existsByExternalPort(10001));

        assertEquals(
            application.getId(),
            applicationRepository.findBySlug("test-api")
                .orElseThrow().getId()
        );

        assertEquals(
            application.getId(),
            applicationRepository.findByExternalPort(10001)
                .orElseThrow().getId()
        );

        assertEquals(
            1,
            applicationRepository.findByOwnerId(user.getId()).size()
        );

        

        EnvVariable envVariable = new EnvVariable();

        envVariable.setApplication(application);
        envVariable.setVarKey("DB_PASSWORD");
        envVariable.setEncryptedValue("encrypted-value-test");
        envVariable.setIv("iv-test");
        envVariable.setAuthTag("auth-tag-test");

        envVariable = envVariableRepository.saveAndFlush(envVariable);

        assertNotNull(envVariable.getId());
        assertNotNull(envVariable.getUpdatedAt());

        assertEquals(
            1,
            envVariableRepository
                .findByApplicationId(application.getId()).size()
        );

        assertTrue(
            envVariableRepository.existsByApplicationAndVarKey(
                application,
                "DB_PASSWORD"
            )
        );

        

        Deployment firstDeployment = new Deployment();

        firstDeployment.setApplication(application);
        firstDeployment.setTriggeredBy(user);
        firstDeployment.setDeployId("deploy-001");
        firstDeployment.setImageTag("v1.0.0");
        firstDeployment.setStatus(DeploymentStatus.SUCCESS);
        firstDeployment.setRollback(false);
        firstDeployment.setStartedAt(Instant.now());
        firstDeployment.setFinishedAt(Instant.now());

        firstDeployment =
            deploymentRepository.saveAndFlush(firstDeployment);

        assertNotNull(firstDeployment.getId());

        

        Deployment secondDeployment = new Deployment();

        secondDeployment.setApplication(application);
        secondDeployment.setTriggeredBy(user);
        secondDeployment.setDeployId("deploy-002");
        secondDeployment.setImageTag("v1.0.1");
        secondDeployment.setStatus(DeploymentStatus.FAILED);
        secondDeployment.setRollback(false);
        secondDeployment.setErrorMessage("Test deployment failure");
        secondDeployment.setStartedAt(Instant.now());
        secondDeployment.setFinishedAt(Instant.now());

        secondDeployment =
            deploymentRepository.saveAndFlush(secondDeployment);

        assertNotNull(secondDeployment.getId());

        

        var history = deploymentRepository
            .findByApplicationIdOrderByIdDesc(application.getId());

        assertEquals(2, history.size());

        assertEquals(
            secondDeployment.getId(),
            history.get(0).getId()
        );

        assertEquals(
            firstDeployment.getId(),
            history.get(1).getId()
        );

        

        var lastSuccessfulDeployment = deploymentRepository
            .findFirstByApplicationAndStatusOrderByIdDesc(
                application,
                DeploymentStatus.SUCCESS
            );

        assertTrue(lastSuccessfulDeployment.isPresent());

        assertEquals(
            firstDeployment.getId(),
            lastSuccessfulDeployment.orElseThrow().getId()
        );

        System.out.println("T2 - Repository integration test passed!");
    }
}
