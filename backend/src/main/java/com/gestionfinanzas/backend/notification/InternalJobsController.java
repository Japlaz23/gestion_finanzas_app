package com.gestionfinanzas.backend.notification;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Tareas que lanza un cron externo (GitHub Actions): Render gratuito duerme el servicio, así que
 * no sirve una tarea programada interna. Protegido con la cabecera {@code X-Jobs-Secret}.
 */
@RestController
@RequestMapping("/api/v1/internal/jobs")
public class InternalJobsController {

    private final NotificationJobService jobService;
    private final byte[] secret;

    public InternalJobsController(NotificationJobService jobService,
                                  @Value("${app.jobs.secret:}") String secret) {
        this.jobService = jobService;
        this.secret = secret.trim().getBytes(StandardCharsets.UTF_8);
    }

    @PostMapping("/daily-notifications")
    public ResponseEntity<NotificationJobService.Report> dailyNotifications(
            @RequestHeader(name = "X-Jobs-Secret", required = false) String providedSecret,
            @RequestParam(defaultValue = "false") boolean force) {
        if (secret.length == 0) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).build();
        }
        byte[] provided = providedSecret == null ? new byte[0] : providedSecret.getBytes(StandardCharsets.UTF_8);
        if (!MessageDigest.isEqual(secret, provided)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
        }
        return ResponseEntity.ok(jobService.runDaily(force));
    }
}
