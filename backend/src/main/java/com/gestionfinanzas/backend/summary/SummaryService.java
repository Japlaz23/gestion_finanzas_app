package com.gestionfinanzas.backend.summary;

import com.gestionfinanzas.backend.banking.BankConnection;
import com.gestionfinanzas.backend.banking.BankConnectionRepository;
import com.gestionfinanzas.backend.transaction.TransactionRepository;
import com.gestionfinanzas.backend.transaction.TransactionSource;
import com.gestionfinanzas.backend.transaction.TransactionType;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class SummaryService {

    private final TransactionRepository repository;
    private final BankConnectionRepository connectionRepository;

    public SummaryService(TransactionRepository repository, BankConnectionRepository connectionRepository) {
        this.repository = repository;
        this.connectionRepository = connectionRepository;
    }

    @Transactional(readOnly = true)
    public SummaryDtos.Response summarize(UUID userId, Instant from, Instant to, TransactionSource source) {
        Set<TransactionSource> sources = source == null
                ? EnumSet.allOf(TransactionSource.class) : EnumSet.of(source);
        List<TransactionRepository.CategoryTotal> totals =
                repository.summarizeByCategory(userId, from, to, sources);
        BigDecimal income = totals.stream().filter(item -> item.getType() == TransactionType.INCOME)
                .map(TransactionRepository.CategoryTotal::getTotal).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal expenses = totals.stream().filter(item -> item.getType() == TransactionType.EXPENSE)
                .map(TransactionRepository.CategoryTotal::getTotal).reduce(BigDecimal.ZERO, BigDecimal::add);
        List<SummaryDtos.CategoryTotal> byCategory = totals.stream()
                .map(item -> new SummaryDtos.CategoryTotal(item.getCategory(), item.getType().name(), item.getTotal()))
                .toList();
        return new SummaryDtos.Response(from, to, source, income, expenses, income.subtract(expenses),
                byCategory, bySource(userId, from, to), balances(userId));
    }

    private List<SummaryDtos.SourceTotal> bySource(UUID userId, Instant from, Instant to) {
        List<TransactionRepository.SourceTotal> totals = repository.summarizeBySource(userId, from, to);
        return EnumSet.allOf(TransactionSource.class).stream().map(source -> {
            BigDecimal income = sum(totals, source, TransactionType.INCOME);
            BigDecimal expenses = sum(totals, source, TransactionType.EXPENSE);
            return new SummaryDtos.SourceTotal(source, income, expenses, income.subtract(expenses));
        }).toList();
    }

    private static BigDecimal sum(List<TransactionRepository.SourceTotal> totals,
                                  TransactionSource source, TransactionType type) {
        return totals.stream()
                .filter(item -> item.getSource() == source && item.getType() == type)
                .map(TransactionRepository.SourceTotal::getTotal)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private SummaryDtos.Balances balances(UUID userId) {
        BigDecimal cash = repository.netBalance(userId, TransactionSource.CASH, Instant.now());
        BigDecimal bank = null;
        Instant bankUpdatedAt = null;
        for (BankConnection connection : connectionRepository.findByUserId(userId)) {
            if (connection.getLastBalance() == null) {
                continue;
            }
            bank = (bank == null ? BigDecimal.ZERO : bank).add(connection.getLastBalance());
            Instant syncedAt = connection.getLastSyncedAt();
            if (syncedAt != null && (bankUpdatedAt == null || syncedAt.isBefore(bankUpdatedAt))) {
                bankUpdatedAt = syncedAt;
            }
        }
        BigDecimal total = bank == null ? cash : cash.add(bank);
        return new SummaryDtos.Balances(cash, bank, total, bankUpdatedAt);
    }
}
