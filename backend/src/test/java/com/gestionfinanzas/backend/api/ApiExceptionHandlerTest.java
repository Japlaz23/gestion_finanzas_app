package com.gestionfinanzas.backend.api;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.gestionfinanzas.backend.category.DuplicateCategoryException;
import com.gestionfinanzas.backend.transaction.TransactionNotFoundException;
import com.gestionfinanzas.backend.user.InvalidCredentialsException;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

class ApiExceptionHandlerTest {

    private final ApiExceptionHandler handler = new ApiExceptionHandler();

    @Test
    void mapsTransactionNotFoundToNotFound() {
        ResponseEntity<java.util.Map<String, String>> response = handler
                .handleNotFoundOrConflict(new TransactionNotFoundException(UUID.randomUUID()));

        assertEquals(HttpStatus.NOT_FOUND, response.getStatusCode());
        assertEquals(1, response.getBody().size());
    }

    @Test
    void mapsConflictAndAuthenticationErrors() {
        ResponseEntity<java.util.Map<String, String>> conflict = handler
                .handleNotFoundOrConflict(new DuplicateCategoryException("Ocio"));
        ResponseEntity<java.util.Map<String, String>> unauthorized = handler
                .handleInvalidCredentials(new InvalidCredentialsException());

        assertEquals(HttpStatus.CONFLICT, conflict.getStatusCode());
        assertEquals(HttpStatus.UNAUTHORIZED, unauthorized.getStatusCode());
    }

    @Test
    void mapsIllegalArgumentToBadRequest() {
        ResponseEntity<java.util.Map<String, String>> response = handler
                .handleBadRequest(new IllegalArgumentException("bad request"));

        assertEquals(HttpStatus.BAD_REQUEST, response.getStatusCode());
        assertEquals("bad request", response.getBody().get("error"));
    }
}