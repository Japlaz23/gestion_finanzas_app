package com.gestionfinanzas.backend.goal;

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
    public List<GoalDtos.Response> findAll(@AuthenticationPrincipal Jwt jwt) {
        return service.findAll(CurrentUser.id(jwt));
    }

    @PostMapping
    public ResponseEntity<GoalDtos.Response> create(
            @AuthenticationPrincipal Jwt jwt, @Valid @RequestBody GoalDtos.CreateRequest request) {
        GoalDtos.Response response = service.create(CurrentUser.id(jwt), request);
        return ResponseEntity.created(URI.create("/api/v1/goals/" + response.id())).body(response);
    }

    @GetMapping("/{id}/contributions")
    public List<GoalContributionDtos.Response> findContributions(
            @PathVariable UUID id, @AuthenticationPrincipal Jwt jwt) {
        return service.findContributions(CurrentUser.id(jwt), id);
    }

    @PostMapping("/{id}/contributions")
    public ResponseEntity<GoalContributionDtos.AddResponse> addContribution(
            @PathVariable UUID id, @AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody GoalContributionDtos.CreateRequest request) {
        GoalContributionDtos.AddResponse response = service.addContribution(CurrentUser.id(jwt), id, request);
        return ResponseEntity.created(URI.create(
                "/api/v1/goals/" + id + "/contributions/" + response.contribution().id())).body(response);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable UUID id, @AuthenticationPrincipal Jwt jwt) {
        service.delete(CurrentUser.id(jwt), id);
        return ResponseEntity.noContent().build();
    }

    @PutMapping("/{id}")
    public GoalDtos.Response update(@PathVariable UUID id, @AuthenticationPrincipal Jwt jwt,
                                    @Valid @RequestBody GoalDtos.UpdateRequest request) {
        return service.update(CurrentUser.id(jwt), id, request);
    }
}
