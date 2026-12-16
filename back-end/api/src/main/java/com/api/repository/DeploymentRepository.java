
package com.api.repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import com.api.entity.Application;
import com.api.entity.Deployment;
import com.api.entity.enums.DeploymentStatus;

@Repository
public interface DeploymentRepository extends JpaRepository<Deployment, Long> {

    Optional<Deployment> findByDeployId(String deployId);

    List<Deployment> findByApplication(Application application);

    List<Deployment> findByApplicationId(Long applicationId);

    boolean existsByApplicationId(Long applicationId);

    void deleteByApplicationId(Long applicationId);

    List<Deployment> findByApplicationOrderByIdDesc(
        Application application
    );

    List<Deployment> findByApplicationIdOrderByIdDesc(
        Long applicationId
    );

    Optional<Deployment> findFirstByApplicationAndStatusOrderByIdDesc(
        Application application,
        DeploymentStatus status
    );

    List<Deployment> findByStatus(DeploymentStatus status);

    boolean existsByApplicationIdAndStatusIn(
        Long applicationId,
        Collection<DeploymentStatus> statuses
    );

    Optional<Deployment> findByIdAndApplicationOwnerId(
        Long id,
        Long ownerId
    );

    Optional<Deployment> findFirstByApplicationIdAndIdLessThanAndStatusInOrderByIdDesc(
        Long applicationId,
        Long deploymentId,
        Collection<DeploymentStatus> statuses
    );

    Optional<Deployment> findFirstByApplicationIdAndStatusInOrderByIdDesc(
        Long applicationId,
        Collection<DeploymentStatus> statuses
    );
}
