package com.api.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api")
@Tag(name = "Health", description = "Verificação de disponibilidade da API.")
public class HealthController {

    @GetMapping("/health")
    @Operation(summary = "Health check", description = "Verifica se a API está disponível. Esta rota é pública.")
    @ApiResponse(responseCode = "200", description = "API disponível.")
    public Map<String, String> health() {

        return Map.of(
            "status", "UP",
            "application", "FullFast API"
        );
    }
}