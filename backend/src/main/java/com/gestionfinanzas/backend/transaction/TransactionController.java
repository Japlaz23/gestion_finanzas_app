package com.gestionfinanzas.backend.transaction;

import jakarta.validation.Valid;
import java.net.URI;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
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
    public List<TransactionDtos.Response> findAll(@RequestParam UUID userId,
                                                  @RequestParam(required = false) Instant from,
                                                  @RequestParam(required = false) Instant to) {
        if ((from == null) != (to == null)) {
            throw new IllegalArgumentException("from y to deben enviarse juntos");
        }
        return service.findAll(userId, from, to);
    }

    @PostMapping
    public ResponseEntity<TransactionDtos.Response> create(
            @Valid @RequestBody TransactionDtos.CreateRequest request) {
        TransactionDtos.Response response = service.create(request);
        return ResponseEntity.created(URI.create("/api/v1/transactions/" + response.id())).body(response);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable UUID id, @RequestParam UUID userId) {
        service.delete(userId, id);
        return ResponseEntity.noContent().build();
    }
}
