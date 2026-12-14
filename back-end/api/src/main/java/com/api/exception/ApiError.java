package com.api.exception;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.Map;

@Schema(description = "Formato padronizado das respostas de erro da API.")
public record ApiError(

    @Schema(description = "Instante do erro em UTC.")
    Instant timestamp,
    @Schema(description = "Código HTTP.", example = "400")
    int status,
    @Schema(description = "Descrição HTTP.", example = "Bad Request")
    String error,
    @Schema(description = "Mensagem segura para o cliente.", example = "Request validation failed")
    String message,
    @Schema(description = "Caminho da requisição.", example = "/api/applications")
    String path,
    @Schema(description = "Detalhes de validação, quando disponíveis.")
    Map<String, String> details

) {
}