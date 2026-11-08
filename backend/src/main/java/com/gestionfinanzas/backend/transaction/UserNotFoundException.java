package com.gestionfinanzas.backend.transaction;

import java.util.UUID;

public class UserNotFoundException extends RuntimeException {

    public UserNotFoundException(UUID userId) {
        super("No existe el usuario " + userId);
    }
}
