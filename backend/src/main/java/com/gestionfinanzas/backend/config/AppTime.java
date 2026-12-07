package com.gestionfinanzas.backend.config;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.Optional;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Hora de la aplicación: decide qué es "hoy" para avisos y resúmenes (por defecto, España).
 * En los tests se puede sustituir el {@link Clock}.
 */
@Component
public class AppTime {

    private final Clock clock;
    private final ZoneId zone;

    public AppTime(Optional<Clock> clock, @Value("${app.notifications.zone:Europe/Madrid}") String zone) {
        this.clock = clock.orElse(Clock.systemUTC());
        this.zone = ZoneId.of(zone);
    }

    public ZoneId zone() {
        return zone;
    }

    public Instant now() {
        return clock.instant();
    }

    public LocalDate today() {
        return LocalDate.now(clock.withZone(zone));
    }

    public ZonedDateTime localNow() {
        return ZonedDateTime.now(clock.withZone(zone));
    }

    /** Instante en que empieza ese día en la zona de la aplicación. */
    public Instant startOf(LocalDate date) {
        return date.atStartOfDay(zone).toInstant();
    }
}
