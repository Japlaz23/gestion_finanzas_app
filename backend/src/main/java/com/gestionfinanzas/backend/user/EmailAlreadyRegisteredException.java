package com.gestionfinanzas.backend.user;

public class EmailAlreadyRegisteredException extends RuntimeException {

    public EmailAlreadyRegisteredException() {
        super("El correo electrónico ya está registrado");
    }
}
