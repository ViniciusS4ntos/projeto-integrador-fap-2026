package com.api.config;

import jakarta.annotation.PostConstruct;

import org.springframework.context.annotation.Profile;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

import java.util.Locale;

@Component
@Profile("prod")
public class ProductionConfigValidator {

    private final Environment environment;
    private final AppProperties properties;

    public ProductionConfigValidator(
            Environment environment,
            AppProperties properties
    ) {
        this.environment = environment;
        this.properties = properties;
    }

    @PostConstruct
    public void validate() {

        requireSecure("DB_USERNAME");
        requireSecure("DB_PASSWORD");
        requireSecure("REDIS_PASSWORD");

        requireSecure("MASTER_ENCRYPTION_KEY");
        requireSecure("JWT_SECRET");

        requireSecure("GITHUB_CLIENT_ID");
        requireSecure("GITHUB_CLIENT_SECRET");

        requireSecure("SSH_HOST");
        requireSecure("SSH_USERNAME");
        requireSecure("SSH_PRIVATE_KEY_PATH");
        requireSecure("SSH_KNOWN_HOSTS_PATH");

        requireSecure("VPS_APPS_DIR");
        requireSecure("VPS_DOCKER_NETWORK");
        requireSecure("VPS_PUBLIC_URL_BASE");

        String databaseUrl = requireSecure("DB_URL");

        if (!databaseUrl.startsWith("jdbc:postgresql://")) {

            throw new IllegalStateException(
                    "Production requires PostgreSQL."
            );
        }

        String masterKey =
                properties.encryption().masterKey();

        String jwtSecret =
                properties.jwt().secret();

        if (masterKey.equals(jwtSecret)) {

            throw new IllegalStateException(
                    "Encryption and JWT keys must be different."
            );
        }

        rejectKnownKey(masterKey);
        rejectKnownKey(jwtSecret);
    }

    private String requireSecure(String name) {

        String value = environment.getProperty(name);

        if (value == null || value.isBlank()) {

            throw new IllegalStateException(
                    "Missing production configuration: " + name
            );
        }

        String normalized =
                value.trim().toLowerCase(Locale.ROOT);

        if (normalized.startsWith("dummy")
                || normalized.startsWith("changeme")
                || normalized.equals("password")
                || normalized.equals("secret")
                || normalized.equals("adminpassword")) {

            throw new IllegalStateException(
                    "Insecure production configuration: " + name
            );
        }

        return value;
    }

    private void rejectKnownKey(String value) {

        if (value.equals(
                "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA="
        ) || value.equals(
                "BBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBA="
        ) || value.equals(
                "MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY="
        ) || value.equals(
                "JgR+32HZEHIw7NM39t8NnMKGqeqS6jg21v4Ff/LsKsM="
        )) {

            throw new IllegalStateException(
                    "Known insecure key is not allowed in production."
            );
        }
    }
}