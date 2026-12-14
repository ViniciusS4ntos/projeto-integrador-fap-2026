
package com.api.config;

import jakarta.validation.Valid;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import java.net.URI;
import java.util.Base64;

@Validated
@ConfigurationProperties(prefix = "app")
public record AppProperties(

    @Valid @NotNull Encryption encryption,
    @Valid @NotNull Jwt jwt,
    @Valid @NotNull Github github,
    @Valid @NotNull Deployment deployment,
    @Valid @NotNull Ssh ssh

) {

    // Encryption configuration
    public record Encryption(

        @NotBlank String masterKey

    ) {

        @AssertTrue(message = "Master encryption key must contain 32 Base64-encoded bytes")
        public boolean isMasterKeyValid() {
            return hasValidKey(masterKey, 32, true);
        }
    }

    // JWT configuration
    public record Jwt(

        @NotBlank String secret,

        @Positive long expirationMs

    ) {

        @AssertTrue(message = "JWT secret must contain at least 32 Base64-encoded bytes")
        public boolean isSecretValid() {
            return hasValidKey(secret, 32, false);
        }
    }

    // GitHub integration configuration
    public record Github(

        String clientId,

        String clientSecret,

        @NotNull URI apiUrl,

        @NotNull URI authUrl,

        @NotNull URI tokenUrl

    ) {

        @AssertTrue(message = "GitHub credentials must be configured together")
        public boolean isCredentialsValid() {
            return hasText(clientId) == hasText(clientSecret);
        }

        @AssertTrue(message = "GitHub URLs must use HTTPS")
        public boolean isUrlsValid() {
            return isHttps(apiUrl)
                && isHttps(authUrl)
                && isHttps(tokenUrl);
        }
    }

    // Deployment ports configuration
    public record Deployment(

        @Min(1024)
        @Max(65535)
        int minPort,

        @Min(1024)
        @Max(65535)
        int maxPort

    ) {

        @AssertTrue(message = "Minimum port must not exceed maximum port")
        public boolean isPortRangeValid() {
            return minPort <= maxPort;
        }
    }

    // Remote SSH connection configuration
    public record Ssh(

        String host,

        @Min(1)
        @Max(65535)
        int port,

        String username,

        String privateKeyPath,

        String knownHostsPath,

        @Positive int connectionTimeoutMs,

        @Positive int commandTimeoutMs

    ) {

        @AssertTrue(message = "SSH configuration must be complete when enabled")
        public boolean isConnectionValid() {

            boolean configured = hasText(host)
                || hasText(username)
                || hasText(privateKeyPath)
                || hasText(knownHostsPath);

            if (!configured) {
                return true;
            }

            return hasText(host)
                && hasText(username)
                && hasText(privateKeyPath)
                && hasText(knownHostsPath);
        }
    }

    private static boolean hasText(String value) {
        return value != null && !value.isBlank();
    }

    private static boolean isHttps(URI uri) {
        return uri != null
            && "https".equalsIgnoreCase(uri.getScheme())
            && uri.getHost() != null;
    }

    private static boolean hasValidKey(
        String value,
        int minimumBytes,
        boolean exact
    ) {
        if (!hasText(value)) {
            return false;
        }

        try {
            int length = Base64.getDecoder().decode(value).length;

            return exact
                ? length == minimumBytes
                : length >= minimumBytes;

        } catch (IllegalArgumentException exception) {
            return false;
        }
    }

    // Prevent accidental exposure of credentials in logs
    @Override
    public String toString() {
        return "AppProperties[REDACTED]";
    }
}
