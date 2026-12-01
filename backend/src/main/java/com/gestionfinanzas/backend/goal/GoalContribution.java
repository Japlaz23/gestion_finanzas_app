package com.gestionfinanzas.backend.goal;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "goal_contributions")
public class GoalContribution {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "goal_id", nullable = false)
    private UUID goalId;

    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal amount;

    @Column(length = 255)
    private String note;

    @Column(name = "contributed_at", nullable = false)
    private Instant contributedAt;

    protected GoalContribution() {
    }

    public GoalContribution(UUID goalId, BigDecimal amount, String note, Instant contributedAt) {
        this.goalId = goalId;
        this.amount = amount;
        this.note = note;
        this.contributedAt = contributedAt;
    }

    public UUID getId() { return id; }
    public UUID getGoalId() { return goalId; }
    public BigDecimal getAmount() { return amount; }
    public String getNote() { return note; }
    public Instant getContributedAt() { return contributedAt; }
}
