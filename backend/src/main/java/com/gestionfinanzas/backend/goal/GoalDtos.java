package com.gestionfinanzas.backend.goal;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

public final class GoalDtos {
    private GoalDtos() {
    }

    public record CreateRequest(
            @NotNull UUID userId,
            @NotBlank @Size(max = 120) String name,
            @NotNull @DecimalMin("0.01") BigDecimal targetAmount,
            @NotNull @DecimalMin("0.00") BigDecimal savedAmount,
            LocalDate deadline) {
    }

    public record UpdateRequest(
            @NotBlank @Size(max = 120) String name,
            @NotNull @DecimalMin("0.01") BigDecimal targetAmount,
            @NotNull @DecimalMin("0.00") BigDecimal savedAmount,
            LocalDate deadline) {
    }

    public record Response(UUID id, String name, BigDecimal targetAmount, BigDecimal savedAmount,
                           LocalDate deadline) {
        static Response from(Goal goal) {
            return new Response(goal.getId(), goal.getName(), goal.getTargetAmount(),
                    goal.getSavedAmount(), goal.getDeadline());
        }
    }
}
