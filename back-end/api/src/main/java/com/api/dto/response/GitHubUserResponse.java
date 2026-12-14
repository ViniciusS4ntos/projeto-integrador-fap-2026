package com.api.dto.response;

import com.fasterxml.jackson.annotation.JsonProperty;

public record GitHubUserResponse(
        Long id,
        String login,
        String name,
        String email,
        @JsonProperty("avatar_url") String avatarUrl
) {}
