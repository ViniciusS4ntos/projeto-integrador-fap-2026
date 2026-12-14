package com.api.dto.request;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Dados necessários para criar uma aplicação.")
public record CreateApplicationRequest(
        @Schema(description = "Nome de exibição da aplicação.", example = "Minha API", maxLength = 100)
        @NotBlank @Size(max = 100) String name,
        @Schema(description = "Proprietário/organização do repositório GitHub.", example = "acme", maxLength = 100)
        @NotBlank @Size(max = 100) String repoOwner,
        @Schema(description = "Nome do repositório GitHub.", example = "orders-api", maxLength = 100)
        @NotBlank @Size(max = 100) String repoName,
        @Schema(description = "Branch usada para deploy. Se omitida, o backend aplica o padrão configurado.", example = "main", maxLength = 100)
        @Size(max = 100) String branch,
        @Schema(description = "Caminho do workflow GitHub Actions.", example = ".github/workflows/deploy.yml", maxLength = 255)
        @Size(max = 255) String workflowFile,
        @Schema(description = "Porta interna em que a aplicação escuta.", example = "8080", minimum = "1", maximum = "65535")
        @Min(1) @Max(65535) Integer internalPort
) {}
