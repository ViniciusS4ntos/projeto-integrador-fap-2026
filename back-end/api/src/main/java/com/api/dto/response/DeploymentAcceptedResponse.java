
package com.api.dto.response;

import com.api.entity.Deployment;
import com.api.entity.enums.DeploymentStatus;

public record DeploymentAcceptedResponse(

    Long id,
    Long applicationId,
    String deployId,
    String imageTag,
    DeploymentStatus status,
    boolean rollback,
    String message

) {

    public static DeploymentAcceptedResponse from(
        Deployment deployment,
        String message
    ) {

        return new DeploymentAcceptedResponse(
            deployment.getId(),
            deployment.getApplication().getId(),
            deployment.getDeployId(),
            deployment.getImageTag(),
            deployment.getStatus(),
            deployment.isRollback(),
            message
        );
    }
}
