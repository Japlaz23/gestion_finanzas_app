package com.gestionfinanzas.backend.banking;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "bank_connections")
public class BankConnection {

    @Id
    private UUID id;

    @Column(name = "user_id", nullable = false)
    private UUID userId;

    @Column(name = "aspsp_name", nullable = false, length = 160)
    private String aspspName;

    @Column(nullable = false, length = 2)
    private String country;

    @Column(name = "session_ciphertext", nullable = false, columnDefinition = "text")
    private String sessionCiphertext;

    @Column(name = "access_valid_until")
    private Instant accessValidUntil;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "last_synced_at")
    private Instant lastSyncedAt;

    protected BankConnection() {
    }

    public BankConnection(
            UUID id,
            UUID userId,
            String aspspName,
            String country,
            String sessionCiphertext,
            Instant accessValidUntil) {
        this.id = id;
        this.userId = userId;
        this.aspspName = aspspName;
        this.country = country;
        this.sessionCiphertext = sessionCiphertext;
        this.accessValidUntil = accessValidUntil;
        this.createdAt = Instant.now();
    }

    public UUID getId() {
        return id;
    }

    public UUID getUserId() {
        return userId;
    }

    public String getAspspName() {
        return aspspName;
    }

    public String getCountry() {
        return country;
    }

    public String getSessionCiphertext() {
        return sessionCiphertext;
    }

    public Instant getAccessValidUntil() {
        return accessValidUntil;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getLastSyncedAt() {
        return lastSyncedAt;
    }

    public void markSynced(Instant syncedAt) {
        this.lastSyncedAt = syncedAt;
    }
}
