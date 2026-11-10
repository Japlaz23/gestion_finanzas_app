package com.gestionfinanzas.backend.summary;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.when;

import com.gestionfinanzas.backend.transaction.TransactionRepository;
import com.gestionfinanzas.backend.transaction.TransactionType;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class SummaryServiceTest {

    @Mock
    private TransactionRepository repository;

    @Mock
    private TransactionRepository.CategoryTotal income;

    @Mock
    private TransactionRepository.CategoryTotal expense;

    @Test
    void summarizeAggregatesTotalsAndMapsCategories() {
        UUID userId = UUID.randomUUID();
        Instant from = Instant.parse("2026-01-01T00:00:00Z");
        Instant to = Instant.parse("2026-02-01T00:00:00Z");
        when(repository.summarizeByCategory(userId, from, to)).thenReturn(List.of(income, expense));
        when(income.getType()).thenReturn(TransactionType.INCOME);
        when(income.getCategory()).thenReturn("Salario");
        when(income.getTotal()).thenReturn(new BigDecimal("100.00"));
        when(expense.getType()).thenReturn(TransactionType.EXPENSE);
        when(expense.getCategory()).thenReturn("Comida");
        when(expense.getTotal()).thenReturn(new BigDecimal("25.50"));

        SummaryDtos.Response result = new SummaryService(repository).summarize(userId, from, to);

        assertEquals(from, result.from());
        assertEquals(new BigDecimal("100.00"), result.totalIncome());
        assertEquals(new BigDecimal("25.50"), result.totalExpenses());
        assertEquals(new BigDecimal("74.50"), result.balance());
        assertEquals(List.of(
                new SummaryDtos.CategoryTotal("Salario", "INCOME", new BigDecimal("100.00")),
                new SummaryDtos.CategoryTotal("Comida", "EXPENSE", new BigDecimal("25.50"))), result.byCategory());
    }

    @Test
    void summarizeReturnsZeroTotalsWhenRepositoryHasNoRows() {
        UUID userId = UUID.randomUUID();
        Instant from = Instant.parse("2026-01-01T00:00:00Z");
        Instant to = Instant.parse("2026-02-01T00:00:00Z");
        when(repository.summarizeByCategory(userId, from, to)).thenReturn(List.of());

        SummaryDtos.Response result = new SummaryService(repository).summarize(userId, from, to);

        assertEquals(BigDecimal.ZERO, result.totalIncome());
        assertEquals(BigDecimal.ZERO, result.totalExpenses());
        assertEquals(BigDecimal.ZERO, result.balance());
        assertEquals(List.of(), result.byCategory());
    }
}