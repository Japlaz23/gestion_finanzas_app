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
              and t.source in :sources
            group by t.category, t.type
            order by sum(t.amount) desc
            """)
    List<CategoryTotal> summarizeByCategory(@Param("userId") UUID userId,
                                             @Param("from") Instant from,
                                             @Param("to") Instant to,
                                             @Param("sources") java.util.Collection<TransactionSource> sources);

    @Query("""
            select t.source as source, t.type as type, sum(t.amount) as total
            from FinancialTransaction t
            where t.userId = :userId and t.occurredAt >= :from and t.occurredAt < :to
            group by t.source, t.type
            """)
    List<SourceTotal> summarizeBySource(@Param("userId") UUID userId,
                                        @Param("from") Instant from,
                                        @Param("to") Instant to);

    /**
     * Ingresos menos gastos de un origen, de todos sus movimientos. No se corta en "ahora": los
     * movimientos de hoy se guardan a mediodía y deben contar aunque sea por la mañana.
     */
    @Query("""
            select coalesce(sum(case when t.type = com.gestionfinanzas.backend.transaction.TransactionType.INCOME
                                     then t.amount else -t.amount end), 0)
            from FinancialTransaction t
            where t.userId = :userId and t.source = :source
            """)
    java.math.BigDecimal netBalance(@Param("userId") UUID userId,
                                    @Param("source") TransactionSource source);

    interface SourceTotal {
        TransactionSource getSource();
        TransactionType getType();
        java.math.BigDecimal getTotal();
    }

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
