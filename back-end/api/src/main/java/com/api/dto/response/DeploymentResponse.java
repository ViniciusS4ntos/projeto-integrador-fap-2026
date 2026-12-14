
package com.api.dto.response;

import com.api.entity.Deployment;
import com.api.entity.User;
import com.api.entity.enums.DeploymentStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;

@Schema(description = "Estado e metadados de um deploy. Não contém tokens ou secrets.")
public record DeploymentResponse(

    @Schema(description = "Identificador do registro.", example = "12")
    Long id,
    @Schema(description = "Identificador da aplicação.", example = "1")
    Long applicationId,
    @Schema(description = "Identificador legível do deploy.", example = "deploy-12")
    String deployId,
    @Schema(description = "Tag da imagem Docker usada.", example = "deploy-12")
    String imageTag,
    @Schema(description = "Estado atual do deploy.", example = "SUCCEEDED")
    DeploymentStatus status,
    @Schema(description = "Indica se o deploy restaura uma versão anterior.", example = "false")
    boolean rollback,
    @Schema(description = "Usuário que iniciou o deploy.", example = "Dev User")
    String triggeredBy,
    @Schema(description = "Mensagem segura de falha, quando disponível.")
    String errorMessage,
    @Schema(description = "Início do deploy em UTC.")
    Instant startedAt,
    @Schema(description = "Conclusão do deploy em UTC.")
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
