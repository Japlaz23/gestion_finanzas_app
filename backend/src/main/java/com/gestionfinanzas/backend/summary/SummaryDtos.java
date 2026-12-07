package com.gestionfinanzas.backend.summary;

import com.gestionfinanzas.backend.transaction.TransactionSource;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public final class SummaryDtos {

    private SummaryDtos() {
    }

    /**
     * Resumen del periodo. Los totales y {@code byCategory} respetan el filtro {@code source}
     * (null = todo); {@code bySource} y {@code balances} siempre muestran efectivo y banco.
     */
    public record Response(
            Instant from,
            Instant to,
            TransactionSource source,
            BigDecimal totalIncome,
            BigDecimal totalExpenses,
            BigDecimal balance,
            List<CategoryTotal> byCategory,
            List<SourceTotal> bySource,
            Balances balances) {
    }

    public record CategoryTotal(String category, String type, BigDecimal total) {
    }

    public record SourceTotal(TransactionSource source, BigDecimal income, BigDecimal expenses, BigDecimal balance) {
    }

    /**
     * Saldos actuales. {@code cash}: ingresos menos gastos en efectivo registrados desde siempre.
     * {@code bank}: suma de los saldos leídos del banco en la última sincronización (null si no hay
     * ninguno). {@code total}: la suma de ambos.
     */
    public record Balances(BigDecimal cash, BigDecimal bank, BigDecimal total, Instant bankUpdatedAt) {
    }
}
