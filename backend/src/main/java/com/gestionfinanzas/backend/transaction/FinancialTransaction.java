package com.gestionfinanzas.backend.transaction;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "transactions")
public class FinancialTransaction {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "user_id", nullable = false)
    private UUID userId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private TransactionType type;

    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal amount;

    @Column(nullable = false, length = 80)
    private String category;

    @Column(length = 255)
    private String description;

    @Column(name = "occurred_at", nullable = false)
    private Instant occurredAt;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private TransactionSource source = TransactionSource.CASH;

    @Column(name = "bank_connection_id")
    private UUID bankConnectionId;

    @Column(name = "bank_account_uid", length = 255)
    private String bankAccountUid;

    @Column(name = "external_id", length = 255)
    private String externalId;

    protected FinancialTransaction() {
    }

    public FinancialTransaction(UUID userId, TransactionType type, BigDecimal amount,
                                String category, String description, Instant occurredAt) {
        this.userId = userId;
        this.type = type;
        this.amount = amount;
        this.category = category;
        this.description = description;
        this.occurredAt = occurredAt;
    }

    /** Crea un movimiento importado de una cuenta bancaria. */
    public static FinancialTransaction fromBank(UUID userId, TransactionType type, BigDecimal amount,
                                                String category, String description, Instant occurredAt,
                                                UUID bankConnectionId, String bankAccountUid,
                                                String externalId) {
        FinancialTransaction transaction = new FinancialTransaction(
                userId, type, amount, category, description, occurredAt);
        transaction.source = TransactionSource.BANK;
        transaction.bankConnectionId = bankConnectionId;
        transaction.bankAccountUid = bankAccountUid;
        transaction.externalId = externalId;
        return transaction;
    }

    public UUID getId() {
        return id;
    }

    public UUID getUserId() {
        return userId;
    }

    public TransactionType getType() {
        return type;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public String getCategory() {
        return category;
    }

    public String getDescription() {
        return description;
    }

    public Instant getOccurredAt() {
        return occurredAt;
    }

    public TransactionSource getSource() {
        return source;
    }

    public UUID getBankConnectionId() {
        return bankConnectionId;
    }

    public String getBankAccountUid() {
        return bankAccountUid;
    }

    public String getExternalId() {
        return externalId;
    }
}
