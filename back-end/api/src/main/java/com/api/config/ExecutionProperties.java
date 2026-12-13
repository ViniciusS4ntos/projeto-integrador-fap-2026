package com.api.config;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import java.net.URI;

@Validated
@ConfigurationProperties(prefix = "app.execution")
public record ExecutionProperties(

        @NotBlank String appsDir,

        @NotBlank String dockerNetwork,

        @NotNull URI publicUrlBase

) {

    @AssertTrue(message = "Applications directory must be a safe absolute path")
    public boolean isAppsDirValid() {

        return appsDir != null
                && appsDir.matches("/[a-zA-Z0-9_-]+(?:/[a-zA-Z0-9_-]+)*");
    }

    @AssertTrue(message = "Docker network name is invalid")
    public boolean isDockerNetworkValid() {

        return dockerNetwork != null
                && dockerNetwork.matches("[a-zA-Z0-9][a-zA-Z0-9_.-]{0,127}");
    }

    @AssertTrue(message = "Public URL must use HTTP or HTTPS")
    public boolean isPublicUrlValid() {

        if (publicUrlBase == null) {
            return false;
        }

        String scheme = publicUrlBase.getScheme();

        return ("http".equalsIgnoreCase(scheme)
                || "https".equalsIgnoreCase(scheme))
                && publicUrlBase.getHost() != null
                && publicUrlBase.getUserInfo() == null
                && publicUrlBase.getQuery() == null
                && publicUrlBase.getFragment() == null
                && (publicUrlBase.getPath() == null
                    || publicUrlBase.getPath().isEmpty()
                    || "/".equals(publicUrlBase.getPath()));
    }
}