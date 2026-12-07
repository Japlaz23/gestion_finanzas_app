package com.gestionfinanzas.backend.notification;

import com.gestionfinanzas.backend.config.CurrentUser;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/notifications")
public class NotificationController {

    private final NotificationSettingsService service;

    public NotificationController(NotificationSettingsService service) {
        this.service = service;
    }

    @GetMapping("/settings")
    public NotificationDtos.SettingsResponse settings(@AuthenticationPrincipal Jwt jwt) {
        return service.get(CurrentUser.id(jwt));
    }

    @PutMapping("/settings")
    public NotificationDtos.SettingsResponse update(@AuthenticationPrincipal Jwt jwt,
                                                    @Valid @RequestBody NotificationDtos.SettingsRequest request) {
        return service.update(CurrentUser.id(jwt), request);
    }

    /** Público: lo usa el enlace de baja de los correos (con confirmación en la web). */
    @PostMapping("/unsubscribe")
    public ResponseEntity<Void> unsubscribe(@Valid @RequestBody NotificationDtos.UnsubscribeRequest request) {
        service.unsubscribe(request.token(), request.type());
        return ResponseEntity.noContent().build();
    }
}
