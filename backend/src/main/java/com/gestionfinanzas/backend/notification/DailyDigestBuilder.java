package com.gestionfinanzas.backend.notification;

import com.gestionfinanzas.backend.config.AppTime;
import com.gestionfinanzas.backend.scheduledpayment.PaymentSchedule;
import com.gestionfinanzas.backend.scheduledpayment.ScheduledPayment;
import com.gestionfinanzas.backend.scheduledpayment.ScheduledPaymentRepository;
import com.gestionfinanzas.backend.summary.SummaryDtos;
import com.gestionfinanzas.backend.summary.SummaryService;
import com.gestionfinanzas.backend.transaction.FinancialTransaction;
import com.gestionfinanzas.backend.transaction.TransactionRepository;
import com.gestionfinanzas.backend.transaction.TransactionType;
import com.gestionfinanzas.backend.user.User;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
public class DailyDigestBuilder {

    static final int UPCOMING_DAYS = 7;
    private static final int TOP_MOVEMENTS = 5;
    private static final int TOP_CATEGORIES = 3;

    private final TransactionRepository transactions;
    private final ScheduledPaymentRepository payments;
    private final SummaryService summaryService;
    private final AppTime appTime;

    public DailyDigestBuilder(TransactionRepository transactions, ScheduledPaymentRepository payments,
                              SummaryService summaryService, AppTime appTime) {
        this.transactions = transactions;
        this.payments = payments;
        this.summaryService = summaryService;
        this.appTime = appTime;
    }

    @Transactional(readOnly = true)
    public DailyDigest build(User user, LocalDate today, boolean includeAlerts, int alertDaysBefore) {
        return new DailyDigest(
                user.getName(),
                today,
                yesterday(user, today),
                month(user, today),
                summaryService.summarize(user.getId(), appTime.startOf(today.withDayOfMonth(1)),
                        appTime.startOf(today.plusDays(1)), null).balances(),
                overdue(user, today),
                upcoming(user, today),
                includeAlerts ? alerts(user, today, alertDaysBefore) : List.of());
    }

    /**
     * Pagos que merecen aviso hoy: los que vencen dentro de {@code daysBefore} días, los que vencen
     * hoy y los pagos únicos que vencieron ayer.
     */
    @Transactional(readOnly = true)
    public List<DailyDigest.PaymentAlert> alerts(User user, LocalDate today, int daysBefore) {
        List<DailyDigest.PaymentAlert> alerts = new ArrayList<>();
        for (ScheduledPayment payment : payments.findByUserIdOrderByNextDueDateAsc(user.getId())) {
            LocalDate next = PaymentSchedule.nextOccurrence(payment.getNextDueDate(), payment.getFrequency(), today);
            long days = ChronoUnit.DAYS.between(today, next);
            DailyDigest.AlertKind kind = null;
            if (PaymentSchedule.isOverdue(payment.getNextDueDate(), payment.getFrequency(), today)) {
                kind = days == -1 ? DailyDigest.AlertKind.OVERDUE : null;
            } else if (days == 0) {
                kind = DailyDigest.AlertKind.DUE_TODAY;
            } else if (days == daysBefore) {
                kind = DailyDigest.AlertKind.DUE_SOON;
            }
            if (kind != null) {
                alerts.add(new DailyDigest.PaymentAlert(kind, item(payment, next), days));
            }
        }
        return alerts;
    }

    private DailyDigest.Day yesterday(User user, LocalDate today) {
        LocalDate date = today.minusDays(1);
        List<FinancialTransaction> items = transactions
                .findByUserIdAndOccurredAtGreaterThanEqualAndOccurredAtLessThanOrderByOccurredAtDesc(
                        user.getId(), appTime.startOf(date), appTime.startOf(today));
        BigDecimal income = sum(items, TransactionType.INCOME);
        BigDecimal expenses = sum(items, TransactionType.EXPENSE);
        List<DailyDigest.Movement> top = items.stream()
                .sorted(Comparator.comparing(FinancialTransaction::getAmount).reversed())
                .limit(TOP_MOVEMENTS)
                .map(item -> new DailyDigest.Movement(
                        item.getDescription() == null || item.getDescription().isBlank()
                                ? item.getCategory() : item.getDescription(),
                        item.getCategory(), item.getType(), item.getAmount(), item.getSource()))
                .toList();
        return new DailyDigest.Day(date, income, expenses, top, items.size());
    }

    /** Mes en curso hasta hoy; el día 1 se envía el cierre del mes anterior. */
    private DailyDigest.Period month(User user, LocalDate today) {
        boolean closing = today.getDayOfMonth() == 1;
        LocalDate from = closing ? today.minusMonths(1) : today.withDayOfMonth(1);
        LocalDate toExclusive = closing ? today : today.plusDays(1);
        SummaryDtos.Response summary = summaryService.summarize(
                user.getId(), appTime.startOf(from), appTime.startOf(toExclusive), null);
        List<SummaryDtos.CategoryTotal> categories = summary.byCategory().stream()
                .filter(item -> TransactionType.EXPENSE.name().equals(item.type()))
                .limit(TOP_CATEGORIES)
                .toList();
        return new DailyDigest.Period(from, closing, summary.totalIncome(), summary.totalExpenses(),
                summary.balance(), categories);
    }

    private List<DailyDigest.PaymentItem> overdue(User user, LocalDate today) {
        return payments.findByUserIdOrderByNextDueDateAsc(user.getId()).stream()
                .filter(payment -> PaymentSchedule.isOverdue(payment.getNextDueDate(), payment.getFrequency(), today))
                .map(payment -> item(payment, payment.getNextDueDate()))
                .toList();
    }

    private List<DailyDigest.PaymentItem> upcoming(User user, LocalDate today) {
        LocalDate limit = today.plusDays(UPCOMING_DAYS);
        return payments.findByUserIdOrderByNextDueDateAsc(user.getId()).stream()
                .filter(payment -> !PaymentSchedule.isOverdue(payment.getNextDueDate(), payment.getFrequency(), today))
                .map(payment -> item(payment,
                        PaymentSchedule.nextOccurrence(payment.getNextDueDate(), payment.getFrequency(), today)))
                .filter(item -> !item.date().isAfter(limit))
                .sorted(Comparator.comparing(DailyDigest.PaymentItem::date))
                .toList();
    }

    private static DailyDigest.PaymentItem item(ScheduledPayment payment, LocalDate date) {
        return new DailyDigest.PaymentItem(payment.getName(), payment.getCategory(), payment.getAmount(), date);
    }

    private static BigDecimal sum(List<FinancialTransaction> items, TransactionType type) {
        return items.stream().filter(item -> item.getType() == type)
                .map(FinancialTransaction::getAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
    }
}
