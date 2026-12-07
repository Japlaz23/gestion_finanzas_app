package com.gestionfinanzas.backend.summary;

import com.gestionfinanzas.backend.config.CurrentUser;
import com.gestionfinanzas.backend.transaction.TransactionSource;
import java.time.Instant;
import java.util.UUID;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/summary")
public class SummaryController {

    private final SummaryService service;

    public SummaryController(SummaryService service) {
        this.service = service;
    }

    @GetMapping
    public SummaryDtos.Response summarize(@AuthenticationPrincipal Jwt jwt,
                                          @RequestParam Instant from,
                                          @RequestParam Instant to,
                                          @RequestParam(required = false) TransactionSource source) {
        if (!from.isBefore(to)) {
            throw new IllegalArgumentException("from debe ser anterior a to");
        }
        return service.summarize(CurrentUser.id(jwt), from, to, source);
    }
}
