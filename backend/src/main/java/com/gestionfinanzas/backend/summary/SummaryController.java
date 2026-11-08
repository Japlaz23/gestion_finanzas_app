package com.gestionfinanzas.backend.summary;

import java.time.Instant;
import java.util.UUID;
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
    public SummaryDtos.Response summarize(@RequestParam UUID userId,
                                          @RequestParam Instant from,
                                          @RequestParam Instant to) {
        if (!from.isBefore(to)) {
            throw new IllegalArgumentException("from debe ser anterior a to");
        }
        return service.summarize(userId, from, to);
    }
}
