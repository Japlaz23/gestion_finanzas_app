package com.gestionfinanzas.backend.scheduledpayment;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import org.junit.jupiter.api.Test;

class PaymentScheduleTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 12, 7);

    @Test
    void futureDatesAreKept() {
        LocalDate date = LocalDate.of(2026, 12, 20);
        for (PaymentFrequency frequency : PaymentFrequency.values()) {
            assertThat(PaymentSchedule.nextOccurrence(date, frequency, TODAY)).isEqualTo(date);
            assertThat(PaymentSchedule.isOverdue(date, frequency, TODAY)).isFalse();
        }
        assertThat(PaymentSchedule.nextOccurrence(TODAY, PaymentFrequency.MONTHLY, TODAY)).isEqualTo(TODAY);
    }

    @Test
    void pastOneOffPaymentsAreOverdue() {
        LocalDate past = LocalDate.of(2026, 12, 1);
        assertThat(PaymentSchedule.nextOccurrence(past, PaymentFrequency.ONCE, TODAY)).isEqualTo(past);
        assertThat(PaymentSchedule.isOverdue(past, PaymentFrequency.ONCE, TODAY)).isTrue();
        assertThat(PaymentSchedule.isOverdue(past, PaymentFrequency.MONTHLY, TODAY)).isFalse();
    }

    @Test
    void weeklyPaymentsRollForward() {
        // Lunes 2026-11-02: siguientes lunes 9, 16, 23, 30 de noviembre y 7 de diciembre.
        assertThat(PaymentSchedule.nextOccurrence(LocalDate.of(2026, 11, 2), PaymentFrequency.WEEKLY, TODAY))
                .isEqualTo(LocalDate.of(2026, 12, 7));
        assertThat(PaymentSchedule.nextOccurrence(LocalDate.of(2026, 11, 3), PaymentFrequency.WEEKLY, TODAY))
                .isEqualTo(LocalDate.of(2026, 12, 8));
    }

    @Test
    void monthlyPaymentsKeepTheirDayOfMonth() {
        assertThat(PaymentSchedule.nextOccurrence(LocalDate.of(2026, 1, 5), PaymentFrequency.MONTHLY, TODAY))
                .isEqualTo(LocalDate.of(2027, 1, 5));
        assertThat(PaymentSchedule.nextOccurrence(LocalDate.of(2026, 1, 10), PaymentFrequency.MONTHLY, TODAY))
                .isEqualTo(LocalDate.of(2026, 12, 10));
        // 31 de enero -> en febrero cae el 28, pero en marzo vuelve al 31.
        assertThat(PaymentSchedule.nextOccurrence(LocalDate.of(2026, 1, 31), PaymentFrequency.MONTHLY,
                LocalDate.of(2026, 2, 10))).isEqualTo(LocalDate.of(2026, 2, 28));
        assertThat(PaymentSchedule.nextOccurrence(LocalDate.of(2026, 1, 31), PaymentFrequency.MONTHLY,
                LocalDate.of(2026, 3, 1))).isEqualTo(LocalDate.of(2026, 3, 31));
    }
}
