package com.api.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Dados básicos do usuário autenticado.")
public record UserSummaryResponse(
        @Schema(description = "Identificador interno do usuário.", example = "7")
        Long id,
        @Schema(description = "Login GitHub.", example = "dev-user")
        String githubLogin,
        @Schema(description = "Nome de exibição.", example = "Dev User")
        String name,
        @Schema(description = "E-mail, se disponibilizado pelo GitHub.", example = "dev@example.com")
        String email
) {}
