package com.gestionfinanzas.backend.transaction;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public final class TransactionDtos {

    private TransactionDtos() {
    }

    public record CreateRequest(
            @NotNull TransactionType type,
            @NotNull @DecimalMin(value = "0.01") BigDecimal amount,
            @NotBlank @Size(max = 80) String category,
            @Size(max = 255) String description,
            @NotNull Instant occurredAt) {
    }

    public record Response(
            UUID id,
            TransactionType type,
            BigDecimal amount,
            String category,
            String description,
            Instant occurredAt,
            TransactionSource source) {

        static Response from(FinancialTransaction transaction) {
            return new Response(transaction.getId(), transaction.getType(), transaction.getAmount(),
                    transaction.getCategory(), transaction.getDescription(), transaction.getOccurredAt(),
                    transaction.getSource());
        }
    }
}
