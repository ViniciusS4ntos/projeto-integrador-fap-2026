package com.api.repository;

import com.api.dto.response.GitHubRepoResponse;
import com.fasterxml.jackson.annotation.JsonProperty;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.util.List;

@Component
public class GitHubRepositoryClient {

    private final RestClient restClient;

    public GitHubRepositoryClient(
            RestClient.Builder restClientBuilder,
            @Value("${GITHUB_API_URL:https://api.github.com}") String githubApiUrl
    ) {
        this.restClient = restClientBuilder
                .baseUrl(githubApiUrl)
                .defaultHeader(HttpHeaders.ACCEPT, MediaType.APPLICATION_JSON_VALUE)
                .defaultHeader("X-GitHub-Api-Version", "2022-11-28")
                .build();
    }

    public List<GitHubRepoResponse> listUserRepositories(String githubAccessToken) {
        List<GitHubApiRepoPayload> payload = restClient.get()
                .uri(uriBuilder -> uriBuilder
                        .path("/user/repos")
                        .queryParam("sort", "updated")
                        .queryParam("per_page", 100)
                        .build())
                .headers(headers -> headers.setBearerAuth(githubAccessToken))
                .retrieve()
                .onStatus(HttpStatusCode::isError, (req, res) -> {
                    throw new IllegalStateException(
                            "Failed to fetch repositories from GitHub (status " + res.getStatusCode().value() + ")"
                    );
                })
                .body(new ParameterizedTypeReference<>() {});

        if (payload == null) {
            return List.of();
        }

        return payload.stream()
                .map(this::toResponse)
                .toList();
    }

    public GitHubRepoResponse getRepository(String githubAccessToken, String fullName) {
        String[] parts = fullName.trim().split("/", 2);
        if (parts.length != 2 || parts[0].isBlank() || parts[1].isBlank()) {
            throw new IllegalArgumentException("Invalid repository fullName. Expected format: owner/repo");
        }

        GitHubApiRepoPayload payload = restClient.get()
                .uri("/repos/{owner}/{repo}", parts[0], parts[1])
                .headers(headers -> headers.setBearerAuth(githubAccessToken))
                .retrieve()
                .onStatus(HttpStatusCode::isError, (req, res) -> {
                    throw new IllegalStateException(
                            "Failed to fetch repository from GitHub (status " + res.getStatusCode().value() + ")"
                    );
                })
                .body(GitHubApiRepoPayload.class);

        if (payload == null) {
            throw new IllegalStateException("Empty response from GitHub for repository " + fullName);
        }

        return toResponse(payload);
    }

    private GitHubRepoResponse toResponse(GitHubApiRepoPayload item) {
        return new GitHubRepoResponse(
                item.id(),
                item.name(),
                item.fullName(),
                item.description(),
                item.htmlUrl(),
                item.cloneUrl(),
                item.defaultBranch(),
                item.privateRepo(),
                item.language()
        );
    }

    private record GitHubApiRepoPayload(
            Long id,
            String name,
            @JsonProperty("full_name") String fullName,
            String description,
            @JsonProperty("html_url") String htmlUrl,
            @JsonProperty("clone_url") String cloneUrl,
            @JsonProperty("default_branch") String defaultBranch,
            @JsonProperty("private") boolean privateRepo,
            String language
    ) {}
}
