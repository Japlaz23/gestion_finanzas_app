package com.gestionfinanzas.backend.scheduledpayment;

import com.gestionfinanzas.backend.config.CurrentUser;
import jakarta.validation.Valid;
import java.net.URI;
import java.util.List;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/scheduled-payments")
public class ScheduledPaymentController {
    private final ScheduledPaymentService service;

    public ScheduledPaymentController(ScheduledPaymentService service) {
        this.service = service;
    }

    @GetMapping
    public List<ScheduledPaymentDtos.Response> findAll(@AuthenticationPrincipal Jwt jwt) {
        return service.findAll(CurrentUser.id(jwt));
    }

    @PostMapping
    public ResponseEntity<ScheduledPaymentDtos.Response> create(
            @AuthenticationPrincipal Jwt jwt, @Valid @RequestBody ScheduledPaymentDtos.CreateRequest request) {
        ScheduledPaymentDtos.Response response = service.create(CurrentUser.id(jwt), request);
        return ResponseEntity.created(URI.create("/api/v1/scheduled-payments/" + response.id())).body(response);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable UUID id, @AuthenticationPrincipal Jwt jwt) {
        service.delete(CurrentUser.id(jwt), id);
        return ResponseEntity.noContent().build();
    }
}
