package com.gestionfinanzas.backend.transaction;

import com.gestionfinanzas.backend.config.CurrentUser;
import jakarta.validation.Valid;
import java.net.URI;
import java.time.Instant;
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
@RequestMapping("/api/v1/transactions")
public class TransactionController {

    private final TransactionService service;

    public TransactionController(TransactionService service) {
        this.service = service;
    }

    @GetMapping
    public List<TransactionDtos.Response> findAll(@AuthenticationPrincipal Jwt jwt,
                                                  @RequestParam(required = false) Instant from,
                                                  @RequestParam(required = false) Instant to) {
        if ((from == null) != (to == null)) {
            throw new IllegalArgumentException("from y to deben enviarse juntos");
        }
        return service.findAll(CurrentUser.id(jwt), from, to);
    }

    @PostMapping
    public ResponseEntity<TransactionDtos.Response> create(
            @AuthenticationPrincipal Jwt jwt, @Valid @RequestBody TransactionDtos.CreateRequest request) {
        TransactionDtos.Response response = service.create(CurrentUser.id(jwt), request);
        return ResponseEntity.created(URI.create("/api/v1/transactions/" + response.id())).body(response);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable UUID id, @AuthenticationPrincipal Jwt jwt) {
        service.delete(CurrentUser.id(jwt), id);
        return ResponseEntity.noContent().build();
    }
}
