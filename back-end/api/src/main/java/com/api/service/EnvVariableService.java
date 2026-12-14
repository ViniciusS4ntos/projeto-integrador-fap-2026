package com.api.service;

import com.api.dto.EncryptedPayload;
import com.api.dto.request.UpsertEnvVariableRequest;
import com.api.dto.response.EnvVariableResponse;
import com.api.entity.Application;
import com.api.entity.EnvVariable;
import com.api.repository.ApplicationRepository;
import com.api.repository.EnvVariableRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

@Service
public class EnvVariableService {

    private static final Pattern VALID_ENV_KEY = Pattern.compile("^[A-Z_][A-Z0-9_]*$");
    private static final String MASKED_VALUE = "********";

    private final EnvVariableRepository envVariableRepository;
    private final ApplicationRepository applicationRepository;
    private final CryptoService cryptoService;

    public EnvVariableService(
            EnvVariableRepository envVariableRepository,
            ApplicationRepository applicationRepository,
            CryptoService cryptoService
    ) {
        this.envVariableRepository = envVariableRepository;
        this.applicationRepository = applicationRepository;
        this.cryptoService = cryptoService;
    }

    @Transactional(readOnly = true)
    public List<EnvVariableResponse> listMaskedVariables(Long userId, Long applicationId) {
        findOwnedApplicationOrThrow(userId, applicationId);
        return envVariableRepository.findByApplicationId(applicationId)
                .stream()
                .map(this::toMaskedResponse)
                .toList();
    }

    @Transactional
    public EnvVariableResponse upsertVariable(Long userId, Long applicationId, UpsertEnvVariableRequest request) {
        Application application = findOwnedApplicationOrThrow(userId, applicationId);
        String normalizedKey = normalizeAndValidateKey(request.key());
        String rawValue = request.value();

        if (rawValue == null || rawValue.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Environment variable value is required");
        }

        EnvVariable variable = envVariableRepository
                .findByApplicationAndVarKey(application, normalizedKey)
                .orElseGet(() -> {
                    EnvVariable created = new EnvVariable();
                    created.setApplication(application);
                    created.setVarKey(normalizedKey);
                    return created;
                });

        EncryptedPayload encrypted = cryptoService.encrypt(rawValue);
        variable.setEncryptedValue(encrypted.cipherText());
        variable.setIv(encrypted.iv());
        variable.setAuthTag(encrypted.authTag());

        EnvVariable saved = envVariableRepository.save(variable);
        return toMaskedResponse(saved);
    }

    @Transactional
    public EnvVariableResponse updateVariable(
            Long userId,
            Long applicationId,
            Long envId,
            UpsertEnvVariableRequest request
    ) {
        Application application = findOwnedApplicationOrThrow(userId, applicationId);

        EnvVariable variable = envVariableRepository.findById(envId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Environment variable not found"));

        if (variable.getApplication() == null || !variable.getApplication().getId().equals(applicationId)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Environment variable does not belong to this application");
        }

        String normalizedKey = normalizeAndValidateKey(request.key());
        String rawValue = request.value();
        if (rawValue == null || rawValue.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Environment variable value is required");
        }

        envVariableRepository.findByApplicationAndVarKey(application, normalizedKey)
                .filter(existing -> !existing.getId().equals(variable.getId()))
                .ifPresent(existing -> {
                    throw new ResponseStatusException(HttpStatus.CONFLICT, "Environment variable key already exists in this application");
                });

        variable.setVarKey(normalizedKey);
        EncryptedPayload encrypted = cryptoService.encrypt(rawValue);
        variable.setEncryptedValue(encrypted.cipherText());
        variable.setIv(encrypted.iv());
        variable.setAuthTag(encrypted.authTag());

        EnvVariable saved = envVariableRepository.save(variable);
        return toMaskedResponse(saved);
    }

    @Transactional
    public void deleteVariable(Long userId, Long applicationId, Long envId) {
        findOwnedApplicationOrThrow(userId, applicationId);

        EnvVariable variable = envVariableRepository.findById(envId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Environment variable not found"));

        if (variable.getApplication() == null || !variable.getApplication().getId().equals(applicationId)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Environment variable does not belong to this application");
        }

        envVariableRepository.delete(variable);
    }

    private String normalizeAndValidateKey(String rawKey) {
        if (rawKey == null || rawKey.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Environment variable key is required");
        }
        String normalized = rawKey.trim().toUpperCase(Locale.ROOT);
        if (!VALID_ENV_KEY.matcher(normalized).matches()) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Invalid environment variable key. Use only uppercase letters, numbers, and underscores (not starting with a digit)."
            );
        }
        return normalized;
    }

    private Application findOwnedApplicationOrThrow(Long userId, Long applicationId) {
        Application application = applicationRepository.findById(applicationId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Application not found"));

        if (application.getOwner() == null || !application.getOwner().getId().equals(userId)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Access denied to this application");
        }
        return application;
    }

    private EnvVariableResponse toMaskedResponse(EnvVariable variable) {
        Long appId = variable.getApplication() != null ? variable.getApplication().getId() : null;
        return new EnvVariableResponse(
                variable.getId(),
                appId,
                variable.getVarKey(),
                MASKED_VALUE,
                variable.getUpdatedAt()
        );
    }
}