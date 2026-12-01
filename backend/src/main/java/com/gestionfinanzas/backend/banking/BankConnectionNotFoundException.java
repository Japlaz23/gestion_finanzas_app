package com.gestionfinanzas.backend.banking;

public class BankConnectionNotFoundException extends BankingException {

    public BankConnectionNotFoundException() {
        super("Conexión bancaria no encontrada");
    }
}
