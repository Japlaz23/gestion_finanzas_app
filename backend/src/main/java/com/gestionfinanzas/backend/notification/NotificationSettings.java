package com.gestionfinanzas.backend.notification;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

/** Correos que quiere recibir cada usuario. Sin fila, no recibe ninguno. */
@Entity
@Table(name = "notification_settings")
public class NotificationSettings {

    public static final int DEFAULT_ALERT_DAYS_BEFORE = 3;

    @Id
    @Column(name = "user_id")
    private UUID userId;

    @Column(name = "daily_summary", nullable = false)
    private boolean dailySummary;

    @Column(name = "payment_alerts", nullable = false)
    private boolean paymentAlerts;

    @Column(name = "alert_days_before", nullable = false)
    private int alertDaysBefore = DEFAULT_ALERT_DAYS_BEFORE;

    /** Permite darse de baja desde el enlace del correo sin iniciar sesión. */
    @Column(name = "unsubscribe_token", nullable = false, unique = true, length = 64)
    private String unsubscribeToken;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected NotificationSettings() {
    }

    public NotificationSettings(UUID userId, String unsubscribeToken, Instant now) {
        this.userId = userId;
        this.unsubscribeToken = unsubscribeToken;
        this.updatedAt = now;
    }

    public void update(boolean dailySummary, boolean paymentAlerts, int alertDaysBefore, Instant now) {
        this.dailySummary = dailySummary;
        this.paymentAlerts = paymentAlerts;
        this.alertDaysBefore = alertDaysBefore;
        this.updatedAt = now;
    }

    public UUID getUserId() {
        return userId;
    }

    public boolean isDailySummary() {
        return dailySummary;
    }

    public boolean isPaymentAlerts() {
        return paymentAlerts;
    }

    public int getAlertDaysBefore() {
        return alertDaysBefore;
    }

    public String getUnsubscribeToken() {
        return unsubscribeToken;
    }
}
