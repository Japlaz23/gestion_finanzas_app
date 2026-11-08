package com.gestionfinanzas.backend.summary;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public final class SummaryDtos {

    private SummaryDtos() {
    }

    public record Response(
            Instant from,
            Instant to,
            BigDecimal totalIncome,
            BigDecimal totalExpenses,
            BigDecimal balance,
            List<CategoryTotal> byCategory) {
    }

    public record CategoryTotal(String category, String type, BigDecimal total) {
    }
}
