package com.gestionfinanzas.backend.notification;

import com.gestionfinanzas.backend.banking.BankConnection;
import com.gestionfinanzas.backend.banking.BankConnectionRepository;
import com.gestionfinanzas.backend.banking.BankingService;
import com.gestionfinanzas.backend.config.AppTime;
import com.gestionfinanzas.backend.mail.EmailSender;
import com.gestionfinanzas.backend.user.User;
import com.gestionfinanzas.backend.user.UserRepository;
import java.time.LocalDate;
import java.time.ZonedDateTime;
import java.util.List;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;

/**
 * Envío diario de resúmenes y alertas. Se puede lanzar varias veces al día sin duplicar correos:
 * cada envío se registra en {@link NotificationLog} antes de mandarlo.
 */
@Service
public class NotificationJobService {

    /** Hora local (España) a partir de la cual se envían los correos del día. */
    static final int SEND_HOUR = 8;
    private static final int LOG_RETENTION_DAYS = 60;
    private static final Logger log = LoggerFactory.getLogger(NotificationJobService.class);

    private final NotificationSettingsRepository settingsRepository;
    private final NotificationLogRepository logRepository;
    private final UserRepository users;
    private final DailyDigestBuilder digestBuilder;
    private final DigestEmailRenderer renderer;
    private final EmailSender emailSender;
    private final BankConnectionRepository bankConnections;
    private final BankingService bankingService;
    private final AppTime appTime;

    public NotificationJobService(NotificationSettingsRepository settingsRepository,
                                  NotificationLogRepository logRepository, UserRepository users,
                                  DailyDigestBuilder digestBuilder, DigestEmailRenderer renderer,
                                  EmailSender emailSender, BankConnectionRepository bankConnections,
                                  BankingService bankingService, AppTime appTime) {
        this.settingsRepository = settingsRepository;
        this.logRepository = logRepository;
        this.users = users;
        this.digestBuilder = digestBuilder;
        this.renderer = renderer;
        this.emailSender = emailSender;
        this.bankConnections = bankConnections;
        this.bankingService = bankingService;
        this.appTime = appTime;
    }

    public record Report(LocalDate date, boolean skippedBeforeSendHour, int users, int summariesSent,
                         int alertEmailsSent, int failures) {
    }

    /** Envía los correos de hoy. Sin {@code force}, no hace nada antes de las {@value #SEND_HOUR}:00. */
    public Report runDaily(boolean force) {
        ZonedDateTime now = appTime.localNow();
        LocalDate today = now.toLocalDate();
        if (!force && now.getHour() < SEND_HOUR) {
            return new Report(today, true, 0, 0, 0, 0);
        }
        if (!emailSender.isConfigured()) {
            log.warn("Avisos diarios: el correo no está configurado; no se envía nada");
        }
        logRepository.deleteOlderThan(today.minusDays(LOG_RETENTION_DAYS));
        List<NotificationSettings> enabled = settingsRepository.findAllWithSomethingEnabled();
        int summaries = 0;
        int alertEmails = 0;
        int failures = 0;
        for (NotificationSettings settings : enabled) {
            Optional<User> user = users.findById(settings.getUserId());
            if (user.isEmpty()) {
                continue;
            }
            try {
                if (settings.isDailySummary()) {
                    summaries += sendSummary(user.get(), settings, today) ? 1 : 0;
                } else if (settings.isPaymentAlerts()) {
                    alertEmails += sendAlerts(user.get(), settings, today) ? 1 : 0;
                }
            } catch (RuntimeException exception) {
                failures++;
                log.warn("Avisos diarios: falló el envío a un usuario: {}", exception.getMessage());
            }
        }
        Report report = new Report(today, false, enabled.size(), summaries, alertEmails, failures);
        log.info("Avisos diarios {}: {}", today, report);
        return report;
    }

    private boolean sendSummary(User user, NotificationSettings settings, LocalDate today) {
        if (logRepository.existsByUserIdAndKindAndSentFor(user.getId(), NotificationLog.Kind.DAILY_SUMMARY, today)) {
            return false;
        }
        syncBanks(user);
        DailyDigest digest = digestBuilder.build(user, today, settings.isPaymentAlerts(), settings.getAlertDaysBefore());
        DigestEmailRenderer.Email email = renderer.summary(digest, settings.getUnsubscribeToken());
        return claimAndSend(user, NotificationLog.Kind.DAILY_SUMMARY, today, email);
    }

    private boolean sendAlerts(User user, NotificationSettings settings, LocalDate today) {
        if (logRepository.existsByUserIdAndKindAndSentFor(user.getId(), NotificationLog.Kind.PAYMENT_ALERTS, today)) {
            return false;
        }
        List<DailyDigest.PaymentAlert> alerts = digestBuilder.alerts(user, today, settings.getAlertDaysBefore());
        if (alerts.isEmpty()) {
            return false;
        }
        DigestEmailRenderer.Email email = renderer.alerts(user.getName(), alerts, settings.getUnsubscribeToken());
        return claimAndSend(user, NotificationLog.Kind.PAYMENT_ALERTS, today, email);
    }

    /** Registra el envío (si otra ejecución ya lo hizo, no envía) y manda el correo. */
    private boolean claimAndSend(User user, NotificationLog.Kind kind, LocalDate today, DigestEmailRenderer.Email email) {
        NotificationLog claim;
        try {
            claim = logRepository.saveAndFlush(new NotificationLog(user.getId(), kind, today, appTime.now()));
        } catch (DataIntegrityViolationException alreadyClaimed) {
            return false;
        }
        boolean sent;
        try {
            sent = emailSender.send(user.getEmail(), user.getName(), email.subject(), email.text(), email.html());
        } catch (RuntimeException exception) {
            logRepository.deleteById(claim.getId());
            throw exception;
        }
        if (!sent) {
            // Sin proveedor configurado: se libera para enviarlo cuando se configure.
            logRepository.deleteById(claim.getId());
        }
        return sent;
    }

    /** Trae los movimientos del banco de ayer antes del resumen; si falla, el resumen se envía igual. */
    private void syncBanks(User user) {
        for (BankConnection connection : bankConnections.findByUserId(user.getId())) {
            try {
                bankingService.sync(user.getId(), connection.getId());
            } catch (RuntimeException exception) {
                log.warn("Avisos diarios: no se pudo sincronizar una conexión bancaria: {}", exception.getMessage());
            }
        }
    }
}
