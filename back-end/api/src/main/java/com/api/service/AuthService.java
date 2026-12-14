package com.api.service;

import com.api.dto.EncryptedPayload;
import com.api.dto.response.AuthResponse;
import com.api.dto.response.GitHubUserResponse;
import com.api.dto.response.UserSummaryResponse;
import com.api.entity.User;
import com.api.github.GitHubAuthClient;
import com.api.repository.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuthService {

    private final UserRepository userRepository;
    private final CryptoService cryptoService;
    private final JwtService jwtService;
    private final GitHubAuthClient gitHubAuthClient;

    public AuthService(
            UserRepository userRepository,
            CryptoService cryptoService,
            JwtService jwtService,
            GitHubAuthClient gitHubAuthClient
    ) {
        this.userRepository = userRepository;
        this.cryptoService = cryptoService;
        this.jwtService = jwtService;
        this.gitHubAuthClient = gitHubAuthClient;
    }

    @Transactional
    public AuthResponse authenticateWithGitHub(String code) {

        String githubAccessToken = gitHubAuthClient.exchangeCodeForAccessToken(code);

        GitHubUserResponse ghUser = gitHubAuthClient.fetchAuthenticatedUser(githubAccessToken);

        EncryptedPayload encryptedToken = cryptoService.encrypt(githubAccessToken);

        User user = userRepository.findByGithubId(ghUser.id())
                .orElseGet(User::new);

        user.setGithubId(ghUser.id());
        user.setGithubLogin(ghUser.login());
        user.setName(ghUser.name() != null ? ghUser.name() : ghUser.login());
        user.setEmail(ghUser.email());
        user.setEncryptedGithubToken(encryptedToken.cipherText());
        user.setGithubTokenIv(encryptedToken.iv());
        user.setGithubTokenTag(encryptedToken.authTag());

        user = userRepository.save(user);

        // 5. Gera o JWT da plataforma
        String jwt = jwtService.generateToken(user);

        UserSummaryResponse summary = new UserSummaryResponse(
                user.getId(),
                user.getGithubLogin(),
                user.getName(),
                user.getEmail()
        );

        return new AuthResponse(jwt, jwtService.getExpirationMs(), summary);
    }

    @Transactional(readOnly = true)
    public UserSummaryResponse getCurrentUser(Long userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new IllegalArgumentException("Usuário não encontrado."));

        return new UserSummaryResponse(
                user.getId(),
                user.getGithubLogin(),
                user.getName(),
                user.getEmail()
        );
    }
}
