package com.gestionfinanzas.backend.summary;

import com.gestionfinanzas.backend.transaction.TransactionRepository;
import com.gestionfinanzas.backend.transaction.TransactionType;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class SummaryService {

    private final TransactionRepository repository;

    public SummaryService(TransactionRepository repository) {
        this.repository = repository;
    }

    @Transactional(readOnly = true)
    public SummaryDtos.Response summarize(UUID userId, Instant from, Instant to) {
        List<TransactionRepository.CategoryTotal> totals = repository.summarizeByCategory(userId, from, to);
        BigDecimal income = totals.stream().filter(item -> item.getType() == TransactionType.INCOME)
                .map(TransactionRepository.CategoryTotal::getTotal).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal expenses = totals.stream().filter(item -> item.getType() == TransactionType.EXPENSE)
                .map(TransactionRepository.CategoryTotal::getTotal).reduce(BigDecimal.ZERO, BigDecimal::add);
        List<SummaryDtos.CategoryTotal> byCategory = totals.stream()
                .map(item -> new SummaryDtos.CategoryTotal(item.getCategory(), item.getType().name(), item.getTotal()))
                .toList();
        return new SummaryDtos.Response(from, to, income, expenses, income.subtract(expenses), byCategory);
    }
}
