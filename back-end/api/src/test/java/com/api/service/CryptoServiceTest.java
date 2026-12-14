
package com.api.service;

import java.security.SecureRandom;
import java.util.Base64;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.api.dto.EncryptedPayload;

class CryptoServiceTest {

    private CryptoService cryptoService;

    private String generateKey() {
        byte[] key = new byte[32];
        new SecureRandom().nextBytes(key);

        return Base64.getEncoder().encodeToString(key);
    }

    @BeforeEach
    void setUp() {
        cryptoService = new CryptoService(generateKey());
    }

    // 1. Encryption and decryption

    @Test
    void shouldEncryptAndDecrypt() {

        String original = "DB_PASSWORD=test-password";

        EncryptedPayload payload =
            cryptoService.encrypt(original);

        assertNotNull(payload);
        assertNotEquals(original, payload.cipherText());

        String decrypted = cryptoService.decrypt(payload);

        assertEquals(original, decrypted);
    }

    // 2. Random IV for each encryption

    @Test
    void shouldGenerateDifferentIvForEachEncryption() {

        String original = "same-secret";

        EncryptedPayload first =
            cryptoService.encrypt(original);

        EncryptedPayload second =
            cryptoService.encrypt(original);

        assertNotEquals(first.iv(), second.iv());

        assertEquals(original, cryptoService.decrypt(first));
        assertEquals(original, cryptoService.decrypt(second));
    }

    // 3. Validate IV and authentication tag sizes

    @Test
    void shouldGenerateCorrectIvAndTagSizes() {

        EncryptedPayload payload =
            cryptoService.encrypt("test-secret");

        byte[] iv = Base64.getDecoder()
            .decode(payload.iv());

        byte[] authTag = Base64.getDecoder()
            .decode(payload.authTag());

        assertEquals(12, iv.length);
        assertEquals(16, authTag.length);
    }

    // 4. Reject modified ciphertext

    @Test
    void shouldRejectTamperedCipherText() {

        EncryptedPayload payload =
            cryptoService.encrypt("test-secret");

        byte[] modified = Base64.getDecoder()
            .decode(payload.cipherText());

        modified[0] ^= 1;

        EncryptedPayload tampered = new EncryptedPayload(
            Base64.getEncoder().encodeToString(modified),
            payload.iv(),
            payload.authTag()
        );

        assertThrows(
            IllegalArgumentException.class,
            () -> cryptoService.decrypt(tampered)
        );
    }

    // 5. Reject modified authentication tag

    @Test
    void shouldRejectTamperedAuthTag() {

        EncryptedPayload payload =
            cryptoService.encrypt("test-secret");

        byte[] modifiedTag = Base64.getDecoder()
            .decode(payload.authTag());

        modifiedTag[0] ^= 1;

        EncryptedPayload tampered = new EncryptedPayload(
            payload.cipherText(),
            payload.iv(),
            Base64.getEncoder().encodeToString(modifiedTag)
        );

        assertThrows(
            IllegalArgumentException.class,
            () -> cryptoService.decrypt(tampered)
        );
    }

    // 6. Reject modified IV

    @Test
    void shouldRejectTamperedIv() {

        EncryptedPayload payload =
            cryptoService.encrypt("test-secret");

        byte[] modifiedIv = Base64.getDecoder()
            .decode(payload.iv());

        modifiedIv[0] ^= 1;

        EncryptedPayload tampered = new EncryptedPayload(
            payload.cipherText(),
            Base64.getEncoder().encodeToString(modifiedIv),
            payload.authTag()
        );

        assertThrows(
            IllegalArgumentException.class,
            () -> cryptoService.decrypt(tampered)
        );
    }

    // 7. Reject decryption with a different key

    @Test
    void shouldRejectWrongKey() {

        EncryptedPayload payload =
            cryptoService.encrypt("test-secret");

        CryptoService anotherService =
            new CryptoService(generateKey());

        assertThrows(
            IllegalArgumentException.class,
            () -> anotherService.decrypt(payload)
        );
    }

    // 8. Reject invalid key length

    @Test
    void shouldRejectInvalidKeyLength() {

        String invalidKey = Base64.getEncoder()
            .encodeToString(new byte[16]);

        assertThrows(
            IllegalStateException.class,
            () -> new CryptoService(invalidKey)
        );
    }

    // 9. Reject invalid Base64 key

    @Test
    void shouldRejectInvalidBase64Key() {

        assertThrows(
            IllegalStateException.class,
            () -> new CryptoService("invalid-key!")
        );
    }

    // 10. Support empty strings

    @Test
    void shouldEncryptAndDecryptEmptyString() {

        EncryptedPayload payload =
            cryptoService.encrypt("");

        assertEquals("", cryptoService.decrypt(payload));
    }

    // 11. Support Unicode characters

    @Test
    void shouldSupportUnicodeCharacters() {

        String original = "Senha com acentuação: ação123";

        EncryptedPayload payload =
            cryptoService.encrypt(original);

        assertEquals(original, cryptoService.decrypt(payload));
    }

    // 12. Reject null plaintext

    @Test
    void shouldRejectNullPlainText() {

        assertThrows(
            IllegalArgumentException.class,
            () -> cryptoService.encrypt(null)
        );
    }

    // 13. Reject null payload

    @Test
    void shouldRejectNullPayload() {

        assertThrows(
            IllegalArgumentException.class,
            () -> cryptoService.decrypt(null)
        );
    }

    // 14. Protect payload in logs

    @Test
    void shouldRedactPayloadToString() {

        EncryptedPayload payload =
            cryptoService.encrypt("test-secret");

        assertEquals(
            "EncryptedPayload[REDACTED]",
            payload.toString()
        );
    }
}
