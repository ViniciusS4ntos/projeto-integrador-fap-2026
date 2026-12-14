
package com.api.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Logs recentes do container de uma aplicação.")
public record DeploymentLogsResponse(

    @Schema(description = "Identificador da aplicação.", example = "1")
    Long applicationId,
    @Schema(description = "Número de linhas retornadas.", example = "100")
    int lines,
    @Schema(description = "Conteúdo das últimas linhas do log.", example = "Application started on port 8080")
    String logs

) {
}
