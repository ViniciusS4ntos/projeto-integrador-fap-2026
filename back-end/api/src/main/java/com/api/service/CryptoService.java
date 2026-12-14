
package com.api.service;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.Base64;

import javax.crypto.Cipher;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import com.api.dto.EncryptedPayload;

@Service
public class CryptoService {

    private static final String ALGORITHM = "AES";
    private static final String TRANSFORMATION = "AES/GCM/NoPadding";

    private static final int KEY_LENGTH = 32;
    private static final int IV_LENGTH = 12;
    private static final int TAG_LENGTH = 16;
    private static final int TAG_LENGTH_BITS = 128;

    private final SecretKey secretKey;
    private final SecureRandom secureRandom = new SecureRandom();

    public CryptoService(
        @Value("${app.encryption.master-key}") String masterKey
    ) {
        byte[] decodedKey;

        try {
            decodedKey = Base64.getDecoder().decode(masterKey);
        } catch (IllegalArgumentException e) {
            throw new IllegalStateException(
                "Invalid master encryption key format."
            );
        }

        try {
            if (decodedKey.length != KEY_LENGTH) {
                throw new IllegalStateException(
                    "Master encryption key must contain 32 bytes."
                );
            }

            this.secretKey = new SecretKeySpec(
                decodedKey,
                ALGORITHM
            );
        } finally {
            Arrays.fill(decodedKey, (byte) 0);
        }
    }

    public EncryptedPayload encrypt(String plainText) {

        if (plainText == null) {
            throw new IllegalArgumentException(
                "Plain text cannot be null."
            );
        }

        byte[] plainBytes =
            plainText.getBytes(StandardCharsets.UTF_8);

        try {
            byte[] iv = new byte[IV_LENGTH];

            secureRandom.nextBytes(iv);

            Cipher cipher = Cipher.getInstance(TRANSFORMATION);

            GCMParameterSpec parameterSpec =
                new GCMParameterSpec(TAG_LENGTH_BITS, iv);

            cipher.init(
                Cipher.ENCRYPT_MODE,
                secretKey,
                parameterSpec
            );

            byte[] encrypted = cipher.doFinal(plainBytes);

            int cipherTextLength = encrypted.length - TAG_LENGTH;

            byte[] cipherText = Arrays.copyOfRange(
                encrypted,
                0,
                cipherTextLength
            );

            byte[] authTag = Arrays.copyOfRange(
                encrypted,
                cipherTextLength,
                encrypted.length
            );

            return new EncryptedPayload(
                Base64.getEncoder().encodeToString(cipherText),
                Base64.getEncoder().encodeToString(iv),
                Base64.getEncoder().encodeToString(authTag)
            );

        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(
                "Encryption operation failed."
            );
        } finally {
            Arrays.fill(plainBytes, (byte) 0);
        }
    }

    public String decrypt(EncryptedPayload payload) {

        if (payload == null) {
            throw new IllegalArgumentException(
                "Encrypted payload cannot be null."
            );
        }

        return decrypt(
            payload.cipherText(),
            payload.iv(),
            payload.authTag()
        );
    }

    public String decrypt(
        String cipherText,
        String iv,
        String authTag
    ) {

        if (cipherText == null || iv == null || authTag == null) {
            throw new IllegalArgumentException(
                "Encrypted payload fields cannot be null."
            );
        }

        byte[] decrypted = null;

        try {
            byte[] decodedCipherText =
                Base64.getDecoder().decode(cipherText);

            byte[] decodedIv =
                Base64.getDecoder().decode(iv);

            byte[] decodedAuthTag =
                Base64.getDecoder().decode(authTag);

            if (decodedIv.length != IV_LENGTH) {
                throw new IllegalArgumentException(
                    "Invalid IV length."
                );
            }

            if (decodedAuthTag.length != TAG_LENGTH) {
                throw new IllegalArgumentException(
                    "Invalid authentication tag length."
                );
            }

            byte[] encrypted = new byte[
                decodedCipherText.length + decodedAuthTag.length
            ];

            System.arraycopy(
                decodedCipherText,
                0,
                encrypted,
                0,
                decodedCipherText.length
            );

            System.arraycopy(
                decodedAuthTag,
                0,
                encrypted,
                decodedCipherText.length,
                decodedAuthTag.length
            );

            Cipher cipher = Cipher.getInstance(TRANSFORMATION);

            GCMParameterSpec parameterSpec =
                new GCMParameterSpec(TAG_LENGTH_BITS, decodedIv);

            cipher.init(
                Cipher.DECRYPT_MODE,
                secretKey,
                parameterSpec
            );

            decrypted = cipher.doFinal(encrypted);

            return new String(
                decrypted,
                StandardCharsets.UTF_8
            );

        } catch (GeneralSecurityException | IllegalArgumentException e) {
            throw new IllegalArgumentException(
                "Decryption failed or encrypted data is invalid."
            );
        } finally {
            if (decrypted != null) {
                Arrays.fill(decrypted, (byte) 0);
            }
        }
    }
}
