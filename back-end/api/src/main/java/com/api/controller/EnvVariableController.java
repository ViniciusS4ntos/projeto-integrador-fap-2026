package com.api.controller;

import com.api.dto.request.UpsertEnvVariableRequest;
import com.api.dto.response.EnvVariableResponse;
import com.api.exception.ApiError;
import com.api.service.EnvVariableService;
import jakarta.validation.Valid;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/applications/{applicationId}/env")
@Tag(name = "Environment Variables", description = "Gerenciamento seguro de variáveis de ambiente. O valor original nunca é retornado.")
@SecurityRequirement(name = "BearerAuth")
public class EnvVariableController {

    private final EnvVariableService envVariableService;

    public EnvVariableController(EnvVariableService envVariableService) {
        this.envVariableService = envVariableService;
    }

    @GetMapping
    @Operation(summary = "Listar variáveis", description = "Lista as variáveis da aplicação com valores mascarados.")
    @ApiResponse(responseCode = "200", description = "Variáveis listadas.")
    @ApiResponse(responseCode = "404", description = "Aplicação inexistente ou sem acesso.")
    public ResponseEntity<List<EnvVariableResponse>> listVariables(
            Authentication authentication,
            @Parameter(description = "Identificador da aplicação.", example = "1")
            @PathVariable Long applicationId
    ) {
        Long userId = extractUserId(authentication);
        return ResponseEntity.ok(envVariableService.listMaskedVariables(userId, applicationId));
    }

    @PostMapping
    @Operation(summary = "Criar ou salvar variável", description = "Cria uma variável ou salva seu valor. O valor é criptografado e nunca retornado em texto puro.")
    @ApiResponse(responseCode = "201", description = "Variável salva.")
    @ApiResponse(responseCode = "400", description = "Chave ou valor inválido.", content = @Content(schema = @Schema(implementation = ApiError.class)))
    @ApiResponse(responseCode = "404", description = "Aplicação inexistente ou sem acesso.")
    public ResponseEntity<EnvVariableResponse> createOrUpsertVariable(
            Authentication authentication,
            @Parameter(description = "Identificador da aplicação.", example = "1")
            @PathVariable Long applicationId,
            @Valid @RequestBody UpsertEnvVariableRequest request
    ) {
        Long userId = extractUserId(authentication);
        EnvVariableResponse saved = envVariableService.upsertVariable(userId, applicationId, request);
        return ResponseEntity.status(HttpStatus.CREATED).body(saved);
    }

    @PutMapping("/{envId}")
    @Operation(summary = "Atualizar variável", description = "Atualiza a chave e o valor criptografado de uma variável.")
    @ApiResponse(responseCode = "200", description = "Variável atualizada.")
    @ApiResponse(responseCode = "400", description = "Chave ou valor inválido.", content = @Content(schema = @Schema(implementation = ApiError.class)))
    @ApiResponse(responseCode = "404", description = "Aplicação ou variável inexistente, ou sem acesso.")
    public ResponseEntity<EnvVariableResponse> updateVariable(
            Authentication authentication,
            @Parameter(description = "Identificador da aplicação.", example = "1")
            @PathVariable Long applicationId,
            @Parameter(description = "Identificador da variável.", example = "5")
            @PathVariable Long envId,
            @Valid @RequestBody UpsertEnvVariableRequest request
    ) {
        Long userId = extractUserId(authentication);
        return ResponseEntity.ok(envVariableService.updateVariable(userId, applicationId, envId, request));
    }

    @DeleteMapping("/{envId}")
    @Operation(summary = "Excluir variável", description = "Remove uma variável da aplicação.")
    @ApiResponse(responseCode = "204", description = "Variável removida.")
    @ApiResponse(responseCode = "404", description = "Aplicação ou variável inexistente, ou sem acesso.")
    public ResponseEntity<Void> deleteVariable(
            Authentication authentication,
            @Parameter(description = "Identificador da aplicação.", example = "1")
            @PathVariable Long applicationId,
            @Parameter(description = "Identificador da variável.", example = "5")
            @PathVariable Long envId
    ) {
        Long userId = extractUserId(authentication);
        envVariableService.deleteVariable(userId, applicationId, envId);
        return ResponseEntity.noContent().build();
    }

    private Long extractUserId(Authentication authentication) {
        if (authentication == null || authentication.getPrincipal() == null) {
            throw new IllegalStateException("Missing authenticated principal");
        }
        Object principal = authentication.getPrincipal();
        if (principal instanceof Long id) {
            return id;
        }
        if (principal instanceof Number number) {
            return number.longValue();
        }
        return Long.valueOf(principal.toString());
    }
}
