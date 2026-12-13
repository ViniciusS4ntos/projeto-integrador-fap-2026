package com.api.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;

@Schema(description = "Confirmação de que o repositório foi importado como aplicação.")
public record ImportedRepoResponse(
        @Schema(description = "Identificador da aplicação criada.", example = "1")
        Long id,
        @Schema(description = "Nome da aplicação.", example = "Orders API")
        String name,
        @Schema(description = "Repositório GitHub.", example = "acme/orders-api")
        String repoFullName,
        @Schema(description = "URL do repositório.", example = "https://github.com/acme/orders-api")
        String repoUrl,
        @Schema(description = "Branch associada.", example = "main")
        String branch,
        @Schema(description = "Data de importação em UTC.")
        Instant importedAt
) {}
