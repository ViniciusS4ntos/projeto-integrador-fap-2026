
package com.api.dto.response;

import com.api.entity.Deployment;
import com.api.entity.enums.DeploymentStatus;
import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Confirmação de deploy ou rollback aceito para processamento assíncrono.")
public record DeploymentAcceptedResponse(

    @Schema(description = "Identificador do registro de deploy.", example = "12")
    Long id,
    @Schema(description = "Identificador da aplicação.", example = "1")
    Long applicationId,
    @Schema(description = "Identificador legível do deploy.", example = "deploy-12")
    String deployId,
    @Schema(description = "Tag da imagem Docker.", example = "deploy-12")
    String imageTag,
    @Schema(description = "Estado inicial do deploy.", example = "PENDING")
    DeploymentStatus status,
    @Schema(description = "Indica se esta operação é um rollback.", example = "false")
    boolean rollback,
    @Schema(description = "Mensagem de acompanhamento.", example = "Deploy accepted.")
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
