package com.api.service;


import com.api.dto.response.GitHubRepoResponse;
import com.api.dto.response.ImportedRepoResponse;
import com.api.dto.request.ImportGitHubRepoRequest;
import com.api.entity.Application;
import com.api.entity.User;
import com.api.entity.enums.ApplicationStatus;
import com.api.repository.ApplicationRepository;
import com.api.repository.GitHubRepositoryClient;
import com.api.repository.UserRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.text.Normalizer;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

@Service
public class GitHubRepositoryService {

    private final UserRepository userRepository;
    private final ApplicationRepository applicationRepository;
    private final CryptoService cryptoService;
    private final GitHubRepositoryClient gitHubRepositoryClient;
    private final int minPort;
    private final int maxPort;

    public GitHubRepositoryService(
            UserRepository userRepository,
            ApplicationRepository applicationRepository,
            CryptoService cryptoService,
            GitHubRepositoryClient gitHubRepositoryClient,
            @Value("${MIN_PORT:10000}") int minPort,
            @Value("${MAX_PORT:20000}") int maxPort
    ) {
        this.userRepository = userRepository;
        this.applicationRepository = applicationRepository;
        this.cryptoService = cryptoService;
        this.gitHubRepositoryClient = gitHubRepositoryClient;
        this.minPort = minPort;
        this.maxPort = maxPort;
    }

    @Transactional(readOnly = true)
    public List<GitHubRepoResponse> listRepositories(Long userId) {
        String githubToken = resolveDecryptedGitHubToken(userId);
        return gitHubRepositoryClient.listUserRepositories(githubToken);
    }

    @Transactional
    public ImportedRepoResponse importRepository(Long userId, ImportGitHubRepoRequest request) {
        User user = findUserOrThrow(userId);
        String githubToken = resolveDecryptedGitHubToken(user);

        GitHubRepoResponse repo = gitHubRepositoryClient.getRepository(githubToken, request.fullName());

        String resolvedName = (request.appName() != null && !request.appName().isBlank())
                ? request.appName().trim()
                : repo.name();

        String resolvedBranch = (request.branch() != null && !request.branch().isBlank())
                ? request.branch().trim()
                : (repo.defaultBranch() != null && !repo.defaultBranch().isBlank() ? repo.defaultBranch().trim() : "main");

        String[] repoParts = repo.fullName().trim().split("/", 2);
        String ownerLogin = repoParts[0];
        String repositoryName = repoParts.length > 1 ? repoParts[1] : repo.name();

        Application application = new Application();
        application.setOwner(user);
        application.setName(resolvedName);
        application.setSlug(buildUniqueSlug(resolvedName));
        application.setRepoOwner(ownerLogin);
        application.setRepoName(repositoryName);
        application.setBranch(resolvedBranch);
        application.setWorkflowFile(".github/workflows/deploy.yml");
        application.setInternalPort(8080);
        application.setExternalPort(allocateExternalPort());
        application.setStatus(ApplicationStatus.CREATED);

        Application saved = applicationRepository.save(application);
        String fullName = saved.getRepoOwner() + "/" + saved.getRepoName();
        String repoUrl = repo.htmlUrl() != null ? repo.htmlUrl() : "https://github.com/" + fullName;

        return new ImportedRepoResponse(
                saved.getId(),
                saved.getName(),
                fullName,
                repoUrl,
                saved.getBranch(),
                saved.getCreatedAt()
        );
    }

    private String resolveDecryptedGitHubToken(Long userId) {
        return resolveDecryptedGitHubToken(findUserOrThrow(userId));
    }

    private String resolveDecryptedGitHubToken(User user) {
        if (user.getEncryptedGithubToken() == null || user.getEncryptedGithubToken().isBlank()) {
            throw new IllegalStateException("GitHub token is not configured for the current user");
        }
        return cryptoService.decrypt(
                user.getEncryptedGithubToken(),
                user.getGithubTokenIv(),
                user.getGithubTokenTag()
        );
    }

    private User findUserOrThrow(Long userId) {
        return userRepository.findById(userId)
                .orElseThrow(() -> new IllegalArgumentException("Authenticated user not found"));
    }

    private String buildUniqueSlug(String source) {
        String normalized = Normalizer.normalize(source, Normalizer.Form.NFD)
                .replaceAll("\\p{InCombiningDiacriticalMarks}+", "")
                .toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9]+", "-")
                .replaceAll("^-+|-+$", "");

        String base = normalized.isBlank() ? "app" : normalized;
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        return base + "-" + suffix;
    }

    private int allocateExternalPort() {
        if (minPort > maxPort) {
            throw new IllegalStateException("Invalid port range: MIN_PORT cannot be greater than MAX_PORT");
        }
        return ThreadLocalRandom.current().nextInt(minPort, maxPort + 1);
    }
}