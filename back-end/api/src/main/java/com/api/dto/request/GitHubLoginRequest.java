package com.api.dto.request;

import jakarta.validation.constraints.NotBlank;
import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Código temporário retornado pelo OAuth do GitHub.")
public record GitHubLoginRequest(
        @Schema(description = "Código OAuth de autorização do GitHub.", example = "github-oauth-code")
        @NotBlank(message = "O código de autorização do GitHub é obrigatório")
        String code
) {}