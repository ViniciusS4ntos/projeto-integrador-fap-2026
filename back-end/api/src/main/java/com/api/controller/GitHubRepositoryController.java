package com.api.controller;

import com.api.dto.response.GitHubRepoResponse;
import com.api.dto.response.ImportedRepoResponse;
import com.api.dto.request.ImportGitHubRepoRequest;
import com.api.exception.ApiError;
import com.api.service.GitHubRepositoryService;
import jakarta.validation.Valid;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/github/repos")
@Tag(name = "GitHub Repositories", description = "Consulta e importação de repositórios GitHub autorizados pelo usuário.")
@SecurityRequirement(name = "BearerAuth")
public class GitHubRepositoryController {

    private final GitHubRepositoryService gitHubRepositoryService;

    public GitHubRepositoryController(GitHubRepositoryService gitHubRepositoryService) {
        this.gitHubRepositoryService = gitHubRepositoryService;
    }

    @GetMapping
    @Operation(summary = "Listar repositórios GitHub", description = "Lista repositórios acessíveis pelo usuário autenticado.")
    @ApiResponse(responseCode = "200", description = "Repositórios encontrados.")
    @ApiResponse(responseCode = "401", description = "JWT ausente ou inválido.")
    @ApiResponse(responseCode = "502", description = "Falha ao consultar o GitHub.")
    public ResponseEntity<List<GitHubRepoResponse>> listRepositories(Authentication authentication) {
        Long userId = extractUserId(authentication);
        return ResponseEntity.ok(gitHubRepositoryService.listRepositories(userId));
    }

    @PostMapping("/import")
    @Operation(summary = "Importar repositório", description = "Importa um repositório GitHub como aplicação na FullFast.")
    @ApiResponse(responseCode = "201", description = "Repositório importado.")
    @ApiResponse(responseCode = "400", description = "Dados de importação inválidos.", content = @Content(schema = @Schema(implementation = ApiError.class)))
    @ApiResponse(responseCode = "409", description = "Repositório já importado.")
    @ApiResponse(responseCode = "502", description = "Falha ao consultar o GitHub.")
    public ResponseEntity<ImportedRepoResponse> importRepository(
            Authentication authentication,
            @Valid @RequestBody ImportGitHubRepoRequest request
    ) {
        Long userId = extractUserId(authentication);
        ImportedRepoResponse imported = gitHubRepositoryService.importRepository(userId, request);
        return ResponseEntity.status(HttpStatus.CREATED).body(imported);
    }

    private Long extractUserId(Authentication authentication) {
        if (authentication == null || authentication.getPrincipal() == null) {
            throw new IllegalStateException("Missing authenticated principal");
        }
        Object principal = authentication.getPrincipal();
        if (principal instanceof Long userId) {
            return userId;
        }
        if (principal instanceof Number number) {
            return number.longValue();
        }
        return Long.valueOf(principal.toString());
    }
}