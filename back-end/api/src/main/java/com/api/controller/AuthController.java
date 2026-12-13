package com.api.controller;


import com.api.dto.response.AuthResponse;
import com.api.dto.response.UserSummaryResponse;
import com.api.dto.request.GitHubLoginRequest;
import com.api.exception.ApiError;
import com.api.service.AuthService;
import jakarta.validation.Valid;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/auth")
@Tag(name = "Authentication", description = "Autenticação GitHub e identidade do usuário atual.")
public class AuthController {

    private final AuthService authService;

    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    @PostMapping("/github")
    @Operation(summary = "Entrar com GitHub", description = "Troca o código OAuth do GitHub por um JWT da FullFast. Esta rota é pública.")
    @ApiResponse(responseCode = "200", description = "Autenticação concluída.")
    @ApiResponse(responseCode = "400", description = "Código OAuth inválido ou ausente.", content = @Content(schema = @Schema(implementation = ApiError.class)))
    @ApiResponse(responseCode = "502", description = "Falha ao comunicar com o GitHub.")
    public ResponseEntity<AuthResponse> loginWithGitHub(@Valid @RequestBody GitHubLoginRequest request) {
        AuthResponse response = authService.authenticateWithGitHub(request.code());
        return ResponseEntity.ok(response);
    }

    @GetMapping("/me")
    @Operation(summary = "Obter usuário atual", description = "Retorna o perfil associado ao JWT informado.")
    @ApiResponse(responseCode = "200", description = "Perfil do usuário autenticado.")
    @ApiResponse(responseCode = "401", description = "JWT ausente ou inválido.")
    @SecurityRequirement(name = "BearerAuth")
    public ResponseEntity<UserSummaryResponse> getMe(Authentication authentication) {
        Long userId = (Long) authentication.getPrincipal();
        return ResponseEntity.ok(authService.getCurrentUser(userId));
    }
}
