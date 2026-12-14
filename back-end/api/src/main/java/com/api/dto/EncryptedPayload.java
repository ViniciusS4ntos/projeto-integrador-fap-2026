
package com.api.dto;

public record EncryptedPayload(
    String cipherText,
    String iv,
    String authTag
) {

    @Override
    public String toString() {
        return "EncryptedPayload[REDACTED]";
    }
}
