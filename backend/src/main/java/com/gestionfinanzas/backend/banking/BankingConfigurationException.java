package com.gestionfinanzas.backend.banking;

public class BankingConfigurationException extends BankingException {

    public BankingConfigurationException(String message) {
        super(message);
    }

    public BankingConfigurationException(String message, Throwable cause) {
        super(message, cause);
    }
}
