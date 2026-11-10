package com.gestionfinanzas.backend.scheduledpayment;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

public final class ScheduledPaymentDtos {

    private ScheduledPaymentDtos() {
    }

    public record CreateRequest(
            @NotNull UUID userId,
            @NotBlank @Size(max = 120) String name,
            @NotNull @DecimalMin(value = "0.01") BigDecimal amount,
            @NotBlank @Size(max = 80) String category,
            @NotNull LocalDate nextDueDate,
            @NotNull PaymentFrequency frequency) {
    }

    public record Response(UUID id, String name, BigDecimal amount, String category,
                           LocalDate nextDueDate, PaymentFrequency frequency) {
        static Response from(ScheduledPayment payment) {
            return new Response(payment.getId(), payment.getName(), payment.getAmount(),
                    payment.getCategory(), payment.getNextDueDate(), payment.getFrequency());
        }
    }
}
