package com.api.dto.request;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Campos editáveis de uma aplicação. Campos omitidos permanecem inalterados.")
public record UpdateApplicationRequest(
        @Schema(description = "Nome de exibição.", example = "Minha API v2", maxLength = 100)
        @Size(max = 100) String name,
        @Schema(description = "Branch usada para deploy.", example = "main", maxLength = 100)
        @Size(max = 100) String branch,
        @Schema(description = "Caminho do workflow GitHub Actions.", example = ".github/workflows/deploy.yml", maxLength = 255)
        @Size(max = 255) String workflowFile,
        @Schema(description = "Porta interna da aplicação.", example = "8080", minimum = "1", maximum = "65535")
        @Min(1) @Max(65535) Integer internalPort
) {}
