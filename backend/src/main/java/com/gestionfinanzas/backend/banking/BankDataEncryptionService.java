package com.gestionfinanzas.backend.banking;

import java.nio.ByteBuffer;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Base64;
import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.stereotype.Service;

@Service
public class BankDataEncryptionService {

    private static final int IV_LENGTH = 12;
    private static final int TAG_LENGTH_BITS = 128;
    private static final String TRANSFORMATION = "AES/GCM/NoPadding";
    private final EnableBankingProperties properties;
    private final SecureRandom secureRandom = new SecureRandom();

    public BankDataEncryptionService(EnableBankingProperties properties) {
        this.properties = properties;
    }

    public void verifyKeyConfigured() {
        encryptionKey();
    }

    public String encrypt(String plaintext, String context) {
        byte[] iv = new byte[IV_LENGTH];
        secureRandom.nextBytes(iv);
        try {
            Cipher cipher = Cipher.getInstance(TRANSFORMATION);
            cipher.init(Cipher.ENCRYPT_MODE, encryptionKey(), new GCMParameterSpec(TAG_LENGTH_BITS, iv));
            cipher.updateAAD(context.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            byte[] ciphertext = cipher.doFinal(plaintext.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            byte[] combined = ByteBuffer.allocate(iv.length + ciphertext.length)
                    .put(iv)
                    .put(ciphertext)
                    .array();
            return Base64.getEncoder().encodeToString(combined);
        } catch (GeneralSecurityException exception) {
            throw new BankingConfigurationException("No se pudieron cifrar los datos bancarios", exception);
        }
    }

    public String decrypt(String encryptedValue, String context) {
        byte[] combined;
        try {
            combined = Base64.getDecoder().decode(encryptedValue);
        } catch (IllegalArgumentException exception) {
            throw new BankingConfigurationException("El dato bancario cifrado no es válido", exception);
        }
        if (combined.length <= IV_LENGTH) {
            throw new BankingConfigurationException("El dato bancario cifrado no es válido");
        }

        ByteBuffer buffer = ByteBuffer.wrap(combined);
        byte[] iv = new byte[IV_LENGTH];
        buffer.get(iv);
        byte[] ciphertext = new byte[buffer.remaining()];
        buffer.get(ciphertext);
        try {
            Cipher cipher = Cipher.getInstance(TRANSFORMATION);
            cipher.init(Cipher.DECRYPT_MODE, encryptionKey(), new GCMParameterSpec(TAG_LENGTH_BITS, iv));
            cipher.updateAAD(context.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            return new String(cipher.doFinal(ciphertext), java.nio.charset.StandardCharsets.UTF_8);
        } catch (GeneralSecurityException exception) {
            throw new BankingConfigurationException(
                    "No se pudieron descifrar los datos bancarios; comprueba la clave y la conexión",
                    exception);
        }
    }

    private SecretKeySpec encryptionKey() {
        String encodedKey = properties.dataEncryptionKey();
        if (encodedKey == null || encodedKey.isBlank()) {
            throw new BankingConfigurationException(
                    "Configura BANK_DATA_ENCRYPTION_KEY para almacenar sesiones bancarias cifradas");
        }
        byte[] key;
        try {
            key = Base64.getDecoder().decode(encodedKey);
        } catch (IllegalArgumentException exception) {
            throw new BankingConfigurationException("BANK_DATA_ENCRYPTION_KEY debe estar codificada en Base64",
                    exception);
        }
        if (key.length != 32) {
            throw new BankingConfigurationException("BANK_DATA_ENCRYPTION_KEY debe contener 32 bytes");
        }
        return new SecretKeySpec(key, "AES");
    }
}
