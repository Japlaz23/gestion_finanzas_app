package com.gestionfinanzas.backend.user;

public class InvalidPasswordResetTokenException extends RuntimeException {

    public InvalidPasswordResetTokenException() {
        super("El enlace no es válido o ha caducado. Solicita uno nuevo.");
    }
}
