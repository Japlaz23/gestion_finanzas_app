package com.gestionfinanzas.backend.banking;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.Base64;
import org.junit.jupiter.api.Test;

class BankDataEncryptionServiceTest {

    private static final String ENCRYPTION_KEY = Base64.getEncoder().encodeToString(new byte[32]);

    @Test
    void encryptsSessionDataWithFreshNonceAndDecryptsIt() {
        BankDataEncryptionService service = service(ENCRYPTION_KEY);

        String firstCiphertext = service.encrypt("provider-session-secret", "user:connection");
        String secondCiphertext = service.encrypt("provider-session-secret", "user:connection");

        assertNotEquals("provider-session-secret", firstCiphertext);
        assertNotEquals(firstCiphertext, secondCiphertext);
        assertEquals("provider-session-secret", service.decrypt(firstCiphertext, "user:connection"));
        assertThrows(BankingConfigurationException.class,
                () -> service.decrypt(firstCiphertext, "another-user:connection"));
    }

    @Test
    void rejectsTamperedCiphertext() {
        BankDataEncryptionService service = service(ENCRYPTION_KEY);
        byte[] ciphertext = Base64.getDecoder().decode(
                service.encrypt("provider-session-secret", "user:connection"));
        ciphertext[ciphertext.length - 1] ^= 1;

        assertThrows(BankingConfigurationException.class,
                () -> service.decrypt(Base64.getEncoder().encodeToString(ciphertext), "user:connection"));
    }

    @Test
    void requiresASeparateValidEncryptionKey() {
        BankDataEncryptionService service = service("");

        assertThrows(BankingConfigurationException.class, service::verifyKeyConfigured);
    }

    private BankDataEncryptionService service(String encryptionKey) {
        EnableBankingProperties properties = new EnableBankingProperties(
                "test-app-id",
                "",
                "",
                "http://localhost:8080/api/v1/banking/enablebanking/callback",
                "http://localhost:5173",
                encryptionKey);
        return new BankDataEncryptionService(properties);
    }
}
