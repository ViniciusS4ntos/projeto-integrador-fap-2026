package com.api.github;

import com.api.dto.response.GitHubUserResponse;
import com.fasterxml.jackson.annotation.JsonProperty;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.util.Map;

@Component
public class GitHubAuthClient {

    private final RestClient restClient;
    private final String clientId;
    private final String clientSecret;
    private final String tokenUrl;
    private final String apiUrl;

    public GitHubAuthClient(
            RestClient.Builder restClientBuilder,
            @Value("${GITHUB_CLIENT_ID}") String clientId,
            @Value("${GITHUB_CLIENT_SECRET}") String clientSecret,
            @Value("${GITHUB_TOKEN_URL:https://github.com/login/oauth/access_token}") String tokenUrl,
            @Value("${GITHUB_API_URL:https://api.github.com}") String apiUrl
    ) {
        this.restClient = restClientBuilder.build();
        this.clientId = clientId;
        this.clientSecret = clientSecret;
        this.tokenUrl = tokenUrl;
        this.apiUrl = apiUrl;
    }

    public String exchangeCodeForAccessToken(String code) {
        Map<String, String> body = Map.of(
                "client_id", clientId,
                "client_secret", clientSecret,
                "code", code
        );

        TokenResponse response = restClient.post()
                .uri(tokenUrl)
                .contentType(MediaType.APPLICATION_JSON)
                .accept(MediaType.APPLICATION_JSON)
                .body(body)
                .retrieve()
                .body(TokenResponse.class);

        if (response == null || response.accessToken() == null || response.accessToken().isBlank()) {
            throw new IllegalArgumentException("Falha ao obter access_token do GitHub. Código inválido ou expirado.");
        }

        return response.accessToken();
    }

    public GitHubUserResponse fetchAuthenticatedUser(String githubAccessToken) {
        GitHubUserResponse user = restClient.get()
                .uri(apiUrl + "/user")
                .header("Authorization", "Bearer " + githubAccessToken)
                .accept(MediaType.APPLICATION_JSON)
                .retrieve()
                .body(GitHubUserResponse.class);

        if (user == null || user.id() == null) {
            throw new IllegalStateException("Não foi possível recuperar os dados do perfil no GitHub.");
        }

        return user;
    }

    private record TokenResponse(
            @JsonProperty("access_token") String accessToken,
            @JsonProperty("token_type") String tokenType,
            String scope,
            String error,
            @JsonProperty("error_description") String errorDescription
    ) {}
}
