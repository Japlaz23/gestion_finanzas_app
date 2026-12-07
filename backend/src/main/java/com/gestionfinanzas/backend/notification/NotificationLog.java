package com.gestionfinanzas.backend.notification;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/** Correo de avisos ya enviado (o en envío) a un usuario para un día: evita duplicados. */
@Entity
@Table(name = "notification_log",
        uniqueConstraints = @UniqueConstraint(columnNames = {"user_id", "kind", "sent_for"}))
public class NotificationLog {

    public enum Kind {
        DAILY_SUMMARY,
        PAYMENT_ALERTS
    }

    @Id
    private UUID id;

    @Column(name = "user_id", nullable = false)
    private UUID userId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Kind kind;

    @Column(name = "sent_for", nullable = false)
    private LocalDate sentFor;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected NotificationLog() {
    }

    public NotificationLog(UUID userId, Kind kind, LocalDate sentFor, Instant createdAt) {
        this.id = UUID.randomUUID();
        this.userId = userId;
        this.kind = kind;
        this.sentFor = sentFor;
        this.createdAt = createdAt;
    }

    public UUID getId() {
        return id;
    }
}
