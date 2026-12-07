package com.gestionfinanzas.backend.notification;

import com.gestionfinanzas.backend.config.AppTime;
import com.gestionfinanzas.backend.mail.EmailSender;
import com.gestionfinanzas.backend.transaction.UserNotFoundException;
import com.gestionfinanzas.backend.user.User;
import com.gestionfinanzas.backend.user.UserRepository;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class NotificationSettingsService {

    private final NotificationSettingsRepository repository;
    private final UserRepository users;
    private final EmailSender emailSender;
    private final AppTime appTime;
    private final SecureRandom secureRandom = new SecureRandom();

    public NotificationSettingsService(NotificationSettingsRepository repository, UserRepository users,
                                       EmailSender emailSender, AppTime appTime) {
        this.repository = repository;
        this.users = users;
        this.emailSender = emailSender;
        this.appTime = appTime;
    }

    @Transactional(readOnly = true)
    public NotificationDtos.SettingsResponse get(UUID userId) {
        User user = users.findById(userId).orElseThrow(() -> new UserNotFoundException(userId));
        return repository.findById(userId)
                .map(settings -> toResponse(settings, user))
                .orElseGet(() -> new NotificationDtos.SettingsResponse(false, false,
                        NotificationSettings.DEFAULT_ALERT_DAYS_BEFORE, user.getEmail(), emailSender.isConfigured()));
    }

    @Transactional
    public NotificationDtos.SettingsResponse update(UUID userId, NotificationDtos.SettingsRequest request) {
        User user = users.findById(userId).orElseThrow(() -> new UserNotFoundException(userId));
        NotificationSettings settings = findOrCreate(userId);
        settings.update(request.dailySummary(), request.paymentAlerts(), request.alertDaysBefore(), appTime.now());
        return toResponse(repository.save(settings), user);
    }

    /** Ajustes existentes o nuevos (todo desactivado) con su enlace de baja. */
    @Transactional
    public NotificationSettings findOrCreate(UUID userId) {
        return repository.findById(userId)
                .orElseGet(() -> repository.save(new NotificationSettings(userId, newToken(), appTime.now())));
    }

    @Transactional
    public void unsubscribe(String token, NotificationDtos.UnsubscribeType type) {
        NotificationSettings settings = repository.findByUnsubscribeToken(token.trim())
                .orElseThrow(InvalidUnsubscribeTokenException::new);
        boolean summary = settings.isDailySummary() && type == NotificationDtos.UnsubscribeType.ALERTS;
        boolean alerts = settings.isPaymentAlerts() && type == NotificationDtos.UnsubscribeType.SUMMARY;
        settings.update(summary, alerts, settings.getAlertDaysBefore(), appTime.now());
        repository.save(settings);
    }

    private NotificationDtos.SettingsResponse toResponse(NotificationSettings settings, User user) {
        return new NotificationDtos.SettingsResponse(settings.isDailySummary(), settings.isPaymentAlerts(),
                settings.getAlertDaysBefore(), user.getEmail(), emailSender.isConfigured());
    }

    private String newToken() {
        byte[] bytes = new byte[32];
        secureRandom.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }
}
