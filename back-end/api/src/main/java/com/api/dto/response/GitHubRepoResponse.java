package com.api.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Repositório acessível pela conta GitHub autenticada.")
public record GitHubRepoResponse(
        @Schema(description = "Identificador no GitHub.", example = "123456789")
        Long id,
        @Schema(description = "Nome do repositório.", example = "orders-api")
        String name,
        @Schema(description = "Nome completo no formato owner/repository.", example = "acme/orders-api")
        String fullName,
        @Schema(description = "Descrição do repositório.", example = "Orders service")
        String description,
        @Schema(description = "URL da página do repositório.", example = "https://github.com/acme/orders-api")
        String htmlUrl,
        @Schema(description = "URL de clone Git.", example = "https://github.com/acme/orders-api.git")
        String cloneUrl,
        @Schema(description = "Branch padrão.", example = "main")
        String defaultBranch,
        @Schema(description = "Indica se o repositório é privado.", example = "true")
        boolean privateRepo,
        @Schema(description = "Linguagem principal, quando informada pelo GitHub.", example = "Java")
        String language
) {}
