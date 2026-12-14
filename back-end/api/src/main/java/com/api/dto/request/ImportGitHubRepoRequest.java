package com.api.dto.request;

import jakarta.validation.constraints.NotBlank;
import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Repositório GitHub que será importado como aplicação.")
public record ImportGitHubRepoRequest(
        @Schema(description = "Nome completo do repositório no formato owner/repository.", example = "acme/orders-api")
        @NotBlank(message = "fullName is required")
        String fullName,
        @Schema(description = "Nome opcional para a aplicação importada.", example = "Orders API")
        String appName,
        @Schema(description = "Branch usada pela aplicação.", example = "main")
        String branch
) {}