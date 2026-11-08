package com.gestionfinanzas.backend.transaction;

import java.util.UUID;

public class TransactionNotFoundException extends RuntimeException {

    public TransactionNotFoundException(UUID id) {
        super("No se encontró el movimiento: " + id);
    }
}
