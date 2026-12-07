package com.gestionfinanzas.backend.scheduledpayment;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;

/**
 * Fechas de los pagos programados. La fecha guardada es la del primer pago; los recurrentes se
 * repiten desde ella. La app no sabe si un pago recurrente se ha pagado, así que solo los pagos
 * únicos con fecha pasada cuentan como vencidos.
 */
public final class PaymentSchedule {

    private PaymentSchedule() {
    }

    /** Primera fecha de pago en {@code today} o después; para pagos únicos, su fecha aunque haya pasado. */
    public static LocalDate nextOccurrence(LocalDate start, PaymentFrequency frequency, LocalDate today) {
        if (frequency == PaymentFrequency.ONCE || !start.isBefore(today)) {
            return start;
        }
        if (frequency == PaymentFrequency.WEEKLY) {
            long days = ChronoUnit.DAYS.between(start, today);
            return start.plusWeeks((days + 6) / 7);
        }
        // Se suma desde la fecha original para conservar el día (31 de enero -> 28 de febrero -> 31 de marzo).
        long months = ChronoUnit.MONTHS.between(start, today);
        LocalDate candidate = start.plusMonths(months);
        return candidate.isBefore(today) ? start.plusMonths(months + 1) : candidate;
    }

    public static boolean isOverdue(LocalDate start, PaymentFrequency frequency, LocalDate today) {
        return frequency == PaymentFrequency.ONCE && start.isBefore(today);
    }
}
