package com.gestionfinanzas.backend.goal;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public final class GoalContributionDtos {
    private GoalContributionDtos() {
    }

    public record CreateRequest(
            @NotNull @DecimalMin("0.01") @Digits(integer = 17, fraction = 2) BigDecimal amount,
            @Size(max = 255) String note) {
    }

    public record Response(UUID id, BigDecimal amount, String note, Instant contributedAt) {
        static Response from(GoalContribution contribution) {
            return new Response(contribution.getId(), contribution.getAmount(),
                    contribution.getNote(), contribution.getContributedAt());
        }
    }

    public record AddResponse(GoalDtos.Response goal, Response contribution) {
        static AddResponse from(Goal goal, GoalContribution contribution) {
            return new AddResponse(GoalDtos.Response.from(goal), Response.from(contribution));
        }
    }
}
