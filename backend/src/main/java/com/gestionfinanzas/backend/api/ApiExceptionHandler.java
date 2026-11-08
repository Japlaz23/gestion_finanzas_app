package com.gestionfinanzas.backend.api;

import com.gestionfinanzas.backend.category.DuplicateCategoryException;
import com.gestionfinanzas.backend.transaction.TransactionNotFoundException;
import com.gestionfinanzas.backend.transaction.UserNotFoundException;
import com.gestionfinanzas.backend.user.EmailAlreadyRegisteredException;
import com.gestionfinanzas.backend.user.InvalidCredentialsException;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
public class ApiExceptionHandler {

    @ExceptionHandler({TransactionNotFoundException.class, UserNotFoundException.class,
            DuplicateCategoryException.class, EmailAlreadyRegisteredException.class})
    public ResponseEntity<Map<String, String>> handleNotFoundOrConflict(RuntimeException exception) {
        HttpStatus status = exception instanceof TransactionNotFoundException
                ? HttpStatus.NOT_FOUND : HttpStatus.CONFLICT;
        return ResponseEntity.status(status).body(Map.of("error", exception.getMessage()));
    }

    @ExceptionHandler(InvalidCredentialsException.class)
    public ResponseEntity<Map<String, String>> handleInvalidCredentials(InvalidCredentialsException exception) {
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Map.of("error", exception.getMessage()));
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<Map<String, String>> handleBadRequest(IllegalArgumentException exception) {
        return ResponseEntity.badRequest().body(Map.of("error", exception.getMessage()));
    }
}
