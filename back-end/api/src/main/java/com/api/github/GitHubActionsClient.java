
package com.api.github;

import com.api.exception.ExternalIntegrationException;
import com.fasterxml.jackson.annotation.JsonProperty;
import java.net.http.HttpClient;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

@Component
public class GitHubActionsClient {

    private static final String API_VERSION = "2022-11-28";

    private final RestClient restClient;

    public GitHubActionsClient(
        RestClient.Builder builder,
        @Value("${GITHUB_API_URL:https://api.github.com}")
        String apiUrl,
        @Value("${GITHUB_CONNECT_TIMEOUT_MS:10000}")
        long connectTimeoutMs,
        @Value("${GITHUB_READ_TIMEOUT_MS:30000}")
        long readTimeoutMs
    ) {

        HttpClient httpClient = HttpClient.newBuilder()
            .connectTimeout(Duration.ofMillis(connectTimeoutMs))
            .followRedirects(HttpClient.Redirect.NEVER)
            .build();

        JdkClientHttpRequestFactory requestFactory =
            new JdkClientHttpRequestFactory(httpClient);

        requestFactory.setReadTimeout(
            Duration.ofMillis(readTimeoutMs)
        );

        this.restClient = builder.clone()
            .baseUrl(apiUrl)
            .requestFactory(requestFactory)
            .defaultHeader(
                HttpHeaders.ACCEPT,
                "application/vnd.github+json"
            )
            .defaultHeader(
                "X-GitHub-Api-Version",
                API_VERSION
            )
            .build();
    }

    // Validate repository

    public void validateRepository(
        String token,
        String owner,
        String repository
    ) {

        validateRepositoryName(owner, repository);

        try {

            RepositoryInfo response = restClient.get()
                .uri(
                    "/repos/{owner}/{repo}",
                    owner,
                    repository
                )
                .headers(headers -> headers.setBearerAuth(token))
                .retrieve()
                .body(RepositoryInfo.class);

            if (response == null
                || response.fullName() == null
                || !response.fullName().equalsIgnoreCase(
                    owner + "/" + repository
                )) {

                throw new ExternalIntegrationException(
                    "GitHub repository could not be validated."
                );
            }

        } catch (RestClientException exception) {

            throw new ExternalIntegrationException(
                "GitHub repository is unavailable or access was denied."
            );
        }
    }

    // Validate workflow

    public void validateWorkflow(
        String token,
        String owner,
        String repository,
        String workflow
    ) {

        validateRepositoryName(owner, repository);

        String workflowName = normalizeWorkflow(workflow);

        try {

            WorkflowInfo response = restClient.get()
                .uri(
                    "/repos/{owner}/{repo}/actions/workflows/{workflow}",
                    owner,
                    repository,
                    workflowName
                )
                .headers(headers -> headers.setBearerAuth(token))
                .retrieve()
                .body(WorkflowInfo.class);

            if (response == null
                || response.id() == null
                || !"active".equals(response.state())) {

                throw new ExternalIntegrationException(
                    "GitHub workflow is unavailable or inactive."
                );
            }

        } catch (RestClientException exception) {

            throw new ExternalIntegrationException(
                "GitHub workflow could not be validated."
            );
        }
    }

    // Dispatch workflow

    public void dispatchWorkflow(
        String token,
        String owner,
        String repository,
        String workflow,
        String ref,
        String deploymentId,
        String imageTag
    ) {

        validateRepositoryName(owner, repository);

        String workflowName = normalizeWorkflow(workflow);

        if (ref == null || ref.isBlank()
            || deploymentId == null || deploymentId.isBlank()
            || imageTag == null || imageTag.isBlank()) {

            throw new IllegalArgumentException(
                "Invalid workflow dispatch parameters."
            );
        }

        Map<String, Object> payload = Map.of(
            "ref", ref,
            "inputs", Map.of(
                "deployment_id", deploymentId,
                "image_tag", imageTag
            )
        );

        try {

            restClient.post()
                .uri(
                    "/repos/{owner}/{repo}/actions/workflows/{workflow}/dispatches",
                    owner,
                    repository,
                    workflowName
                )
                .headers(headers -> headers.setBearerAuth(token))
                .contentType(MediaType.APPLICATION_JSON)
                .body(payload)
                .retrieve()
                .toBodilessEntity();

        } catch (RestClientException exception) {

            throw new ExternalIntegrationException(
                "GitHub workflow dispatch failed or could not be confirmed."
            );
        }
    }

    // Find the workflow run associated with the deployment

    public Optional<WorkflowRun> findWorkflowRun(
        String token,
        String owner,
        String repository,
        String workflow,
        String deploymentId,
        Instant dispatchedAt
    ) {

        validateRepositoryName(owner, repository);

        String workflowName = normalizeWorkflow(workflow);

        try {

            WorkflowRunsResponse response = restClient.get()
                .uri(uriBuilder -> uriBuilder
                    .path(
                        "/repos/{owner}/{repo}/actions/workflows/{workflow}/runs"
                    )
                    .queryParam("event", "workflow_dispatch")
                    .queryParam("per_page", 100)
                    .build(owner, repository, workflowName)
                )
                .headers(headers -> headers.setBearerAuth(token))
                .retrieve()
                .body(WorkflowRunsResponse.class);

            if (response == null
                || response.workflowRuns() == null) {

                return Optional.empty();
            }

            String expectedTitle = "FullFast " + deploymentId;

            List<WorkflowRun> matches = response.workflowRuns()
                .stream()
                .filter(Objects::nonNull)
                .filter(run -> run.id() != null)
                .filter(run ->
                    expectedTitle.equals(run.displayTitle())
                )
                .filter(run ->
                    run.createdAt() != null
                    && !run.createdAt().isBefore(
                        dispatchedAt.minusSeconds(30)
                    )
                )
                .toList();

            if (matches.size() > 1) {

                throw new ExternalIntegrationException(
                    "Multiple workflow runs match the deployment."
                );
            }

            return matches.stream().findFirst();

        } catch (RestClientException exception) {

            throw new ExternalIntegrationException(
                "GitHub workflow runs could not be retrieved."
            );
        }
    }

    // Get workflow run status

    public WorkflowRun getWorkflowRun(
        String token,
        String owner,
        String repository,
        Long runId
    ) {

        validateRepositoryName(owner, repository);

        if (runId == null || runId <= 0) {

            throw new IllegalArgumentException(
                "Invalid GitHub workflow run ID."
            );
        }

        try {

            WorkflowRun response = restClient.get()
                .uri(
                    "/repos/{owner}/{repo}/actions/runs/{runId}",
                    owner,
                    repository,
                    runId
                )
                .headers(headers -> headers.setBearerAuth(token))
                .retrieve()
                .body(WorkflowRun.class);

            if (response == null
                || !runId.equals(response.id())) {

                throw new ExternalIntegrationException(
                    "GitHub workflow returned an invalid response."
                );
            }

            return response;

        } catch (RestClientException exception) {

            throw new ExternalIntegrationException(
                "GitHub workflow status could not be retrieved."
            );
        }
    }

    // Validate repository parameters

    private void validateRepositoryName(
        String owner,
        String repository
    ) {

        if (owner == null
            || !owner.matches("[A-Za-z0-9-]{1,39}")) {

            throw new IllegalArgumentException(
                "Invalid GitHub repository owner."
            );
        }

        if (repository == null
            || !repository.matches("[A-Za-z0-9._-]{1,100}")
            || ".".equals(repository)
            || "..".equals(repository)) {

            throw new IllegalArgumentException(
                "Invalid GitHub repository name."
            );
        }
    }

    // Normalize workflow path

    private String normalizeWorkflow(String workflow) {

        if (workflow == null || workflow.isBlank()) {

            throw new IllegalArgumentException(
                "GitHub workflow is required."
            );
        }

        String normalized = workflow.trim();

        String prefix = ".github/workflows/";

        if (normalized.startsWith(prefix)) {

            normalized = normalized.substring(prefix.length());
        }

        if (!normalized.matches(
            "[A-Za-z0-9._-]+\\.(yml|yaml)"
        )) {

            throw new IllegalArgumentException(
                "Invalid GitHub workflow file."
            );
        }

        return normalized;
    }

    // GitHub response models

    private record RepositoryInfo(

        Long id,

        @JsonProperty("full_name")
        String fullName

    ) {}

    private record WorkflowInfo(

        Long id,
        String name,
        String state

    ) {}

    private record WorkflowRunsResponse(

        @JsonProperty("workflow_runs")
        List<WorkflowRun> workflowRuns

    ) {}

    public record WorkflowRun(

        Long id,

        String status,

        String conclusion,

        @JsonProperty("display_title")
        String displayTitle,

        @JsonProperty("created_at")
        Instant createdAt,

        @JsonProperty("updated_at")
        Instant updatedAt

    ) {

        public boolean isCompleted() {

            return "completed".equals(status);
        }

        public boolean isSuccessful() {

            return isCompleted()
                && "success".equals(conclusion);
        }
    }
}
