package com.gestionfinanzas.backend.goal;

import jakarta.validation.Valid;
import java.net.URI;
import java.util.List;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/goals")
public class GoalController {
    private final GoalService service;

    public GoalController(GoalService service) {
        this.service = service;
    }

    @GetMapping
    public List<GoalDtos.Response> findAll(@RequestParam UUID userId) {
        return service.findAll(userId);
    }

    @PostMapping
    public ResponseEntity<GoalDtos.Response> create(@Valid @RequestBody GoalDtos.CreateRequest request) {
        GoalDtos.Response response = service.create(request);
        return ResponseEntity.created(URI.create("/api/v1/goals/" + response.id())).body(response);
    }

    @GetMapping("/{id}/contributions")
    public List<GoalContributionDtos.Response> findContributions(
            @PathVariable UUID id, @RequestParam UUID userId) {
        return service.findContributions(userId, id);
    }

    @PostMapping("/{id}/contributions")
    public ResponseEntity<GoalContributionDtos.AddResponse> addContribution(
            @PathVariable UUID id, @RequestParam UUID userId,
            @Valid @RequestBody GoalContributionDtos.CreateRequest request) {
        GoalContributionDtos.AddResponse response = service.addContribution(userId, id, request);
        return ResponseEntity.created(URI.create(
                "/api/v1/goals/" + id + "/contributions/" + response.contribution().id())).body(response);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable UUID id, @RequestParam UUID userId) {
        service.delete(userId, id);
        return ResponseEntity.noContent().build();
    }

    @PutMapping("/{id}")
    public GoalDtos.Response update(@PathVariable UUID id, @RequestParam UUID userId,
                                    @Valid @RequestBody GoalDtos.UpdateRequest request) {
        return service.update(userId, id, request);
    }
}
