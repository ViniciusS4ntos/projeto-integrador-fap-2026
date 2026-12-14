package com.api.dto.response;

import com.api.entity.enums.ApplicationStatus;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;

@Schema(description = "Dados públicos de uma aplicação. Não contém secrets.")
public record ApplicationResponse(
        @Schema(description = "Identificador da aplicação.", example = "1")
        Long id,
        @Schema(description = "Nome de exibição.", example = "Orders API")
        String name,
        @Schema(description = "Slug único usado no servidor de execução.", example = "orders-api-a1b2c3d4")
        String slug,
        @Schema(description = "Repositório GitHub.", example = "acme/orders-api")
        String repoFullName,
        @Schema(description = "Branch configurada.", example = "main")
        String branch,
        @Schema(description = "Workflow de deploy configurado.", example = ".github/workflows/deploy.yml")
        String workflowFile,
        @Schema(description = "Porta dentro do container.", example = "8080")
        int internalPort,
        @Schema(description = "Porta exposta no servidor.", example = "4001")
        int externalPort,
        @Schema(description = "Estado atual da aplicação.", example = "ONLINE")
        ApplicationStatus status,
        @Schema(description = "Data de criação em UTC.")
        Instant createdAt,
        @Schema(description = "Data da última atualização em UTC.")
        Instant updatedAt
) {}
