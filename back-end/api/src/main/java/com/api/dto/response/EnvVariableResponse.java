package com.api.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;

@Schema(description = "Metadados de uma variável. O valor original nunca é exposto.")
public record EnvVariableResponse(
        @Schema(description = "Identificador da variável.", example = "5")
        Long id,
        @Schema(description = "Identificador da aplicação.", example = "1")
        Long applicationId,
        @Schema(description = "Nome da variável.", example = "DATABASE_URL")
        String key,
        @Schema(description = "Valor mascarado, nunca o secret original.", example = "********")
        String maskedValue,
        @Schema(description = "Última atualização em UTC.")
        Instant updatedAt
) {}
