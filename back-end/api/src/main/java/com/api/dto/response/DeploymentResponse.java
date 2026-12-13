
package com.api.dto.response;

import com.api.entity.Deployment;
import com.api.entity.User;
import com.api.entity.enums.DeploymentStatus;
import java.time.Instant;

public record DeploymentResponse(

    Long id,
    Long applicationId,
    String deployId,
    String imageTag,
    DeploymentStatus status,
    boolean rollback,
    String triggeredBy,
    String errorMessage,
    Instant startedAt,
    Instant finishedAt

) {

    public static DeploymentResponse from(
        Deployment deployment
    ) {

        User user = deployment.getTriggeredBy();

        String triggeredBy = null;

        if (user != null) {

            triggeredBy =
                user.getName() != null
                && !user.getName().isBlank()
                    ? user.getName()
                    : user.getGithubLogin();
        }

        DeploymentStatus status =
            deployment.getStatus();

        if (status == DeploymentStatus.SUCCESS) {

            status = DeploymentStatus.SUCCEEDED;
        }

        return new DeploymentResponse(
            deployment.getId(),
            deployment.getApplication().getId(),
            deployment.getDeployId(),
            deployment.getImageTag(),
            status,
            deployment.isRollback(),
            triggeredBy,
            deployment.getErrorMessage(),
            deployment.getStartedAt(),
            deployment.getFinishedAt()
        );
    }
}
