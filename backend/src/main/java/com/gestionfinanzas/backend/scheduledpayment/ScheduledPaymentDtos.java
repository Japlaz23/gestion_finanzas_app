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
            @NotBlank @Size(max = 120) String name,
            @NotNull @DecimalMin(value = "0.01") BigDecimal amount,
            @NotBlank @Size(max = 80) String category,
            @NotNull LocalDate nextDueDate,
            @NotNull PaymentFrequency frequency) {
    }

    /**
     * {@code nextDueDate} es la fecha guardada (primer pago); {@code nextOccurrence}, la del siguiente
     * pago a partir de hoy; {@code overdue}, si es un pago único cuya fecha ya pasó.
     */
    public record Response(UUID id, String name, BigDecimal amount, String category,
                           LocalDate nextDueDate, PaymentFrequency frequency,
                           LocalDate nextOccurrence, boolean overdue) {
        static Response from(ScheduledPayment payment, LocalDate today) {
            return new Response(payment.getId(), payment.getName(), payment.getAmount(),
                    payment.getCategory(), payment.getNextDueDate(), payment.getFrequency(),
                    PaymentSchedule.nextOccurrence(payment.getNextDueDate(), payment.getFrequency(), today),
                    PaymentSchedule.isOverdue(payment.getNextDueDate(), payment.getFrequency(), today));
        }
    }
}
