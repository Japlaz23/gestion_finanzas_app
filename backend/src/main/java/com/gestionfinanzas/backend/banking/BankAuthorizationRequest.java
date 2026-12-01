package com.gestionfinanzas.backend.banking;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "bank_authorization_requests")
public class BankAuthorizationRequest {

    @Id
    @Column(length = 64)
    private String state;

    @Column(name = "user_id", nullable = false)
    private UUID userId;

    @Column(name = "aspsp_name", nullable = false, length = 160)
    private String aspspName;

    @Column(nullable = false, length = 2)
    private String country;

    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    protected BankAuthorizationRequest() {
    }

    public BankAuthorizationRequest(
            String state, UUID userId, String aspspName, String country, Instant expiresAt) {
        this.state = state;
        this.userId = userId;
        this.aspspName = aspspName;
        this.country = country;
        this.expiresAt = expiresAt;
    }

    public String getState() {
        return state;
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

    public Instant getExpiresAt() {
        return expiresAt;
    }
}
