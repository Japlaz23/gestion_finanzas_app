package com.gestionfinanzas.backend.api;

import com.gestionfinanzas.backend.banking.BankAuthorizationException;
import com.gestionfinanzas.backend.banking.BankConnectionNotFoundException;
import com.gestionfinanzas.backend.banking.BankingConfigurationException;
import com.gestionfinanzas.backend.banking.BankingProviderException;
import com.gestionfinanzas.backend.category.DuplicateCategoryException;
import com.gestionfinanzas.backend.notification.InvalidUnsubscribeTokenException;
import com.gestionfinanzas.backend.transaction.TransactionNotFoundException;
import com.gestionfinanzas.backend.transaction.UserNotFoundException;
import com.gestionfinanzas.backend.user.EmailAlreadyRegisteredException;
import com.gestionfinanzas.backend.user.InvalidCredentialsException;
import com.gestionfinanzas.backend.user.InvalidPasswordResetTokenException;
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

    @ExceptionHandler({InvalidPasswordResetTokenException.class, InvalidUnsubscribeTokenException.class})
    public ResponseEntity<Map<String, String>> handleInvalidLinkToken(RuntimeException exception) {
        return ResponseEntity.badRequest().body(Map.of("error", exception.getMessage()));
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<Map<String, String>> handleBadRequest(IllegalArgumentException exception) {
        return ResponseEntity.badRequest().body(Map.of("error", exception.getMessage()));
    }

    @ExceptionHandler(BankConnectionNotFoundException.class)
    public ResponseEntity<Map<String, String>> handleBankConnectionNotFound(
            BankConnectionNotFoundException exception) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of("error", exception.getMessage()));
    }

    @ExceptionHandler(BankAuthorizationException.class)
    public ResponseEntity<Map<String, String>> handleBankAuthorization(BankAuthorizationException exception) {
        return ResponseEntity.badRequest().body(Map.of("error", exception.getMessage()));
    }

    @ExceptionHandler(BankingConfigurationException.class)
    public ResponseEntity<Map<String, String>> handleBankingConfiguration(
            BankingConfigurationException exception) {
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                .body(Map.of("error", exception.getMessage()));
    }

    @ExceptionHandler(BankingProviderException.class)
    public ResponseEntity<Map<String, String>> handleBankingProvider(BankingProviderException exception) {
        // Los mensajes los construye el backend; el detalle del proveedor ya viene saneado.
        return ResponseEntity.status(HttpStatus.BAD_GATEWAY)
                .body(Map.of("error", exception.getMessage()));
    }
}
