package com.api.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "JWT da FullFast e perfil resumido do usuário autenticado.")
public record AuthResponse(
        @Schema(description = "JWT da plataforma. Use no botão Authorize do Swagger.", example = "eyJhbGciOiJIUzI1NiJ9...")
        String token,
        @Schema(description = "Tipo de token.", example = "Bearer")
        String type,
        @Schema(description = "Validade do token em milissegundos.", example = "86400000")
        Long expiresInMs,
        @Schema(description = "Perfil resumido do usuário.")
        UserSummaryResponse user
) {
    public AuthResponse(String token, Long expiresInMs, UserSummaryResponse user) {
        this(token, "Bearer", expiresInMs, user);
    }
}
