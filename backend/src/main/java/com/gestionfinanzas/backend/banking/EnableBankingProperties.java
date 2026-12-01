package com.gestionfinanzas.backend.banking;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class EnableBankingProperties {

    private final String applicationId;
    private final String privateKeyPem;
    private final String privateKeyPath;
    private final String redirectUrl;
    private final String frontendReturnUrl;
    private final String dataEncryptionKey;

    public EnableBankingProperties(
            @Value("${app.enable-banking.application-id:}") String applicationId,
            @Value("${app.enable-banking.private-key-pem:}") String privateKeyPem,
            @Value("${app.enable-banking.private-key-path:}") String privateKeyPath,
            @Value("${app.enable-banking.redirect-url:}") String redirectUrl,
            @Value("${app.enable-banking.frontend-return-url:http://localhost:5173}") String frontendReturnUrl,
            @Value("${app.security.bank-data-encryption-key:}") String dataEncryptionKey) {
        this.applicationId = applicationId;
        this.privateKeyPem = privateKeyPem;
        this.privateKeyPath = privateKeyPath;
        this.redirectUrl = redirectUrl;
        this.frontendReturnUrl = frontendReturnUrl;
        this.dataEncryptionKey = dataEncryptionKey;
    }

    public String applicationId() {
        return applicationId;
    }

    public String privateKeyPem() {
        return privateKeyPem;
    }

    public String privateKeyPath() {
        return privateKeyPath;
    }

    public String redirectUrl() {
        return redirectUrl;
    }

    public String frontendReturnUrl() {
        return frontendReturnUrl;
    }

    public String dataEncryptionKey() {
        return dataEncryptionKey;
    }
}
