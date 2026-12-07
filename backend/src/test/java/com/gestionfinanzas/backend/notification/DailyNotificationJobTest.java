package com.gestionfinanzas.backend.notification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.gestionfinanzas.backend.mail.EmailSender;
import com.gestionfinanzas.backend.scheduledpayment.PaymentFrequency;
import com.gestionfinanzas.backend.scheduledpayment.ScheduledPayment;
import com.gestionfinanzas.backend.scheduledpayment.ScheduledPaymentRepository;
import com.gestionfinanzas.backend.transaction.FinancialTransaction;
import com.gestionfinanzas.backend.transaction.TransactionRepository;
import com.gestionfinanzas.backend.transaction.TransactionType;
import com.gestionfinanzas.backend.user.User;
import com.gestionfinanzas.backend.user.UserRepository;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest(properties = {
        "app.security.jwt-secret=MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=",
        "app.jobs.secret=test-jobs-secret",
        "app.frontend-url=https://app.example.com"
})
@AutoConfigureMockMvc
@Import(DailyNotificationJobTest.FixedClock.class)
class DailyNotificationJobTest {

    /** Lunes 7 de diciembre de 2026, 8:30 en Madrid (7:30 UTC). */
    static final LocalDate TODAY = LocalDate.of(2026, 12, 7);

    @TestConfiguration
    static class FixedClock {
        @Bean
        Clock clock() {
            return Clock.fixed(Instant.parse("2026-12-07T07:30:00Z"), ZoneOffset.UTC);
        }
    }

    @MockitoBean
    private EmailSender emailSender;

    @Autowired
    private NotificationJobService jobService;

    @Autowired
    private NotificationSettingsService settingsService;

    @Autowired
    private DailyDigestBuilder digestBuilder;

    @Autowired
    private UserRepository users;

    @Autowired
    private TransactionRepository transactions;

    @Autowired
    private ScheduledPaymentRepository payments;

    @Autowired
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        reset(emailSender);
        when(emailSender.isConfigured()).thenReturn(true);
        when(emailSender.send(anyString(), anyString(), anyString(), anyString(), anyString())).thenReturn(true);
    }

    @Test
    void summaryIncludesYesterdayAlertsAndUnsubscribeLinkAndIsSentOnce() {
        User user = newUser("Marta");
        settingsService.update(user.getId(), new NotificationDtos.SettingsRequest(true, true, 3));
        transactions.save(new FinancialTransaction(user.getId(), TransactionType.EXPENSE, new BigDecimal("42.50"),
                "Alimentación", "Compra <semanal>", Instant.parse("2026-12-06T12:00:00Z")));
        transactions.save(new FinancialTransaction(user.getId(), TransactionType.EXPENSE, new BigDecimal("9.99"),
                "Ocio", "Hoy no cuenta en ayer", Instant.parse("2026-12-07T12:00:00Z")));
        payments.save(new ScheduledPayment(user.getId(), "Alquiler", new BigDecimal("650.00"), "Facturas",
                LocalDate.of(2026, 11, 10), PaymentFrequency.MONTHLY));

        jobService.runDaily(false);
        jobService.runDaily(false);

        ArgumentCaptor<String> subject = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<String> html = ArgumentCaptor.forClass(String.class);
        verify(emailSender, times(1)).send(eq(user.getEmail()), eq("Marta"), subject.capture(), anyString(),
                html.capture());
        assertThat(subject.getValue()).startsWith("Tu resumen del").contains("1 pago requiere tu atención");
        assertThat(html.getValue())
                .contains("Compra &lt;semanal&gt;")
                .doesNotContain("Compra <semanal>")
                .doesNotContain("Hoy no cuenta en ayer")
                .contains("Alquiler").contains("Vence en 3 días")
                .contains("https://app.example.com/#unsubscribe=")
                .contains("type=SUMMARY");
    }

    @Test
    void alertsOnlyUsersGetAnEmailOnlyWhenSomethingIsDue() {
        User quiet = newUser("Sin pagos");
        settingsService.update(quiet.getId(), new NotificationDtos.SettingsRequest(false, true, 3));
        payments.save(new ScheduledPayment(quiet.getId(), "Gimnasio", new BigDecimal("30.00"), "Ocio",
                LocalDate.of(2026, 12, 20), PaymentFrequency.MONTHLY));
        User due = newUser("Con pago hoy");
        settingsService.update(due.getId(), new NotificationDtos.SettingsRequest(false, true, 3));
        payments.save(new ScheduledPayment(due.getId(), "Luz", new BigDecimal("55.00"), "Facturas",
                TODAY, PaymentFrequency.ONCE));

        jobService.runDaily(false);

        verify(emailSender, never()).send(eq(quiet.getEmail()), anyString(), anyString(), anyString(), anyString());
        verify(emailSender).send(eq(due.getEmail()), anyString(), eq("Vence hoy: Luz"), anyString(), anyString());
    }

    @Test
    void alertKindsFollowTheChosenDays() {
        User user = newUser("Alertas");
        payments.save(new ScheduledPayment(user.getId(), "Seguro", new BigDecimal("80.00"), "Coche",
                LocalDate.of(2026, 12, 12), PaymentFrequency.ONCE));
        payments.save(new ScheduledPayment(user.getId(), "Multa", new BigDecimal("100.00"), "Coche",
                LocalDate.of(2026, 12, 6), PaymentFrequency.ONCE));
        payments.save(new ScheduledPayment(user.getId(), "Antigua", new BigDecimal("10.00"), "Otros",
                LocalDate.of(2026, 11, 1), PaymentFrequency.ONCE));

        assertThat(digestBuilder.alerts(user, TODAY, 5))
                .extracting(alert -> alert.payment().name() + ":" + alert.kind())
                .containsExactlyInAnyOrder("Seguro:DUE_SOON", "Multa:OVERDUE");
        assertThat(digestBuilder.alerts(user, TODAY, 3))
                .extracting(alert -> alert.payment().name()).containsExactly("Multa");
    }

    @Test
    void nothingIsMarkedAsSentWhenEmailIsNotConfigured() {
        User user = newUser("Sin correo");
        settingsService.update(user.getId(), new NotificationDtos.SettingsRequest(true, false, 3));
        when(emailSender.send(eq(user.getEmail()), anyString(), anyString(), anyString(), anyString()))
                .thenReturn(false);

        jobService.runDaily(false);
        when(emailSender.send(eq(user.getEmail()), anyString(), anyString(), anyString(), anyString()))
                .thenReturn(true);
        jobService.runDaily(false);

        verify(emailSender, times(2)).send(eq(user.getEmail()), anyString(), anyString(), anyString(), anyString());
    }

    @Test
    void endpointRequiresTheSecret() throws Exception {
        mockMvc.perform(post("/api/v1/internal/jobs/daily-notifications"))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/v1/internal/jobs/daily-notifications").header("X-Jobs-Secret", "wrong"))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/v1/internal/jobs/daily-notifications").header("X-Jobs-Secret", "test-jobs-secret"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.date").value("2026-12-07"))
                .andExpect(jsonPath("$.skippedBeforeSendHour").value(false));
    }

    private User newUser(String name) {
        return users.save(new User(name, "job-" + UUID.randomUUID() + "@example.com", "hash"));
    }
}
