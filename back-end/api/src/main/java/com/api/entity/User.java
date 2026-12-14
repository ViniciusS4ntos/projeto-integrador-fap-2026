
package com.api.entity;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;

@Entity
@Table(name = "users")
public class User {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "github_id", nullable = false, unique = true)
    private Long githubId;

    @Column(name = "github_login", nullable = false)
    private String githubLogin;

    @Column(name = "name")
    private String name;

    @Column(name = "email")
    private String email;

    @Column(name = "encrypted_github_token", nullable = false, length = 4096)
    private String encryptedGithubToken;

    @Column(name = "github_token_iv", nullable = false)
    private String githubTokenIv;

    @Column(name = "github_token_tag", nullable = false)
    private String githubTokenTag;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    // Constructor required by JPA
    public User() {
    }

    // Lifecycle callbacks
    @PrePersist
    protected void onCreate() {
        Instant now = Instant.now();
        createdAt = now;
        updatedAt = now;
    }

    @PreUpdate
    protected void onUpdate() {
        updatedAt = Instant.now();
    }

    // Getters and Setters

    public Long getId() {
        return id;
    }

    public Long getGithubId() {
        return githubId;
    }

    public void setGithubId(Long githubId) {
        this.githubId = githubId;
    }

    public String getGithubLogin() {
        return githubLogin;
    }

    public void setGithubLogin(String githubLogin) {
        this.githubLogin = githubLogin;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        this.email = email;
    }

    public String getEncryptedGithubToken() {
        return encryptedGithubToken;
    }

    public void setEncryptedGithubToken(String encryptedGithubToken) {
        this.encryptedGithubToken = encryptedGithubToken;
    }

    public String getGithubTokenIv() {
        return githubTokenIv;
    }

    public void setGithubTokenIv(String githubTokenIv) {
        this.githubTokenIv = githubTokenIv;
    }

    public String getGithubTokenTag() {
        return githubTokenTag;
    }

    public void setGithubTokenTag(String githubTokenTag) {
        this.githubTokenTag = githubTokenTag;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
