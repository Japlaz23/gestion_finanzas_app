package com.gestionfinanzas.backend.notification;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public final class NotificationDtos {

    private NotificationDtos() {
    }

    /** {@code emailConfigured}: false si el servidor no tiene proveedor de correo y no enviará nada. */
    public record SettingsResponse(
            boolean dailySummary,
            boolean paymentAlerts,
            int alertDaysBefore,
            String email,
            boolean emailConfigured) {
    }

    public record SettingsRequest(
            boolean dailySummary,
            boolean paymentAlerts,
            @Min(1) @Max(14) int alertDaysBefore) {
    }

    public enum UnsubscribeType {
        SUMMARY,
        ALERTS,
        ALL
    }

    public record UnsubscribeRequest(
            @NotBlank @Size(max = 64) String token,
            @NotNull UnsubscribeType type) {
    }
}
