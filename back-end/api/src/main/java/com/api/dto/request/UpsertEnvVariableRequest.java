package com.api.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Chave e valor de uma variável de ambiente. O valor é armazenado criptografado.")
public record UpsertEnvVariableRequest(
        @Schema(description = "Nome da variável de ambiente.", example = "DATABASE_URL", maxLength = 120)
        @NotBlank @Size(max = 120) String key,
        @Schema(description = "Valor secreto. Nunca será retornado em texto puro pela API.", example = "postgresql://user:password@host:5432/database", accessMode = Schema.AccessMode.WRITE_ONLY)
        @NotBlank String value
) {}