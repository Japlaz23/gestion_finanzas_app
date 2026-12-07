package com.gestionfinanzas.backend.transaction;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface TransactionRepository extends JpaRepository<FinancialTransaction, UUID> {

    List<FinancialTransaction> findByUserIdOrderByOccurredAtDesc(UUID userId);

    List<FinancialTransaction> findByUserIdAndOccurredAtGreaterThanEqualAndOccurredAtLessThanOrderByOccurredAtDesc(
            UUID userId, Instant from, Instant to);

    @Query("""
            select t.category as category, t.type as type, sum(t.amount) as total
            from FinancialTransaction t
            where t.userId = :userId and t.occurredAt >= :from and t.occurredAt < :to
            group by t.category, t.type
            order by sum(t.amount) desc
            """)
    List<CategoryTotal> summarizeByCategory(@Param("userId") UUID userId,
                                             @Param("from") Instant from,
                                             @Param("to") Instant to);

    @Query("""
            select t.externalId from FinancialTransaction t
            where t.userId = :userId and t.bankAccountUid = :accountUid and t.externalId in :externalIds
            """)
    java.util.Set<String> findExistingExternalIds(@Param("userId") UUID userId,
                                                  @Param("accountUid") String accountUid,
                                                  @Param("externalIds") java.util.Collection<String> externalIds);

    interface CategoryTotal {
        String getCategory();
        TransactionType getType();
        java.math.BigDecimal getTotal();
    }
}
