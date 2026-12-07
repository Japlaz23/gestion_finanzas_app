package com.gestionfinanzas.backend.notification;

import com.gestionfinanzas.backend.summary.SummaryDtos;
import com.gestionfinanzas.backend.transaction.TransactionSource;
import com.gestionfinanzas.backend.transaction.TransactionType;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/** Datos del correo diario de un usuario. */
public record DailyDigest(
        String userName,
        LocalDate today,
        Day yesterday,
        Period month,
        SummaryDtos.Balances balances,
        List<PaymentItem> overduePayments,
        List<PaymentItem> upcomingPayments,
        List<PaymentAlert> alerts) {

    public record Day(LocalDate date, BigDecimal income, BigDecimal expenses, List<Movement> topMovements,
                      int movementCount) {
    }

    public record Movement(String description, String category, TransactionType type, BigDecimal amount,
                           TransactionSource source) {
    }

    /** {@code closing}: true si es el cierre del mes anterior (el resumen del día 1). */
    public record Period(LocalDate from, boolean closing, BigDecimal income, BigDecimal expenses,
                         BigDecimal balance, List<SummaryDtos.CategoryTotal> topExpenseCategories) {
    }

    public record PaymentItem(String name, String category, BigDecimal amount, LocalDate date) {
    }

    public enum AlertKind {
        DUE_SOON,
        DUE_TODAY,
        OVERDUE
    }

    public record PaymentAlert(AlertKind kind, PaymentItem payment, long daysUntil) {
    }

    public BigDecimal total(List<PaymentItem> items) {
        return items.stream().map(PaymentItem::amount).reduce(BigDecimal.ZERO, BigDecimal::add);
    }
}
