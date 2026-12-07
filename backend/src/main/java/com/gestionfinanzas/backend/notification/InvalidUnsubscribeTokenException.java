package com.gestionfinanzas.backend.notification;

public class InvalidUnsubscribeTokenException extends RuntimeException {

    public InvalidUnsubscribeTokenException() {
        super("El enlace para darse de baja no es válido.");
    }
}
