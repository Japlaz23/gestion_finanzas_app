package com.gestionfinanzas.backend.transaction;

import static org.assertj.core.api.Assertions.assertThat;

import com.gestionfinanzas.backend.user.User;
import com.gestionfinanzas.backend.user.UserRepository;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest(properties = "app.security.jwt-secret=MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=")
@Transactional
class TransactionSourcePersistenceTest {

    @Autowired
    private TransactionRepository repository;

    @Autowired
    private UserRepository userRepository;

    @Test
    void manualTransactionsDefaultToCash() {
        UUID userId = newUser();
        FinancialTransaction saved = repository.saveAndFlush(new FinancialTransaction(
                userId, TransactionType.EXPENSE, new BigDecimal("12.50"), "Ocio", "Cine", Instant.now()));

        FinancialTransaction reloaded = repository.findById(saved.getId()).orElseThrow();
        assertThat(reloaded.getSource()).isEqualTo(TransactionSource.CASH);
        assertThat(reloaded.getExternalId()).isNull();
        assertThat(TransactionDtos.Response.from(reloaded).source()).isEqualTo(TransactionSource.CASH);
    }

    @Test
    void bankTransactionsKeepTheirOriginAndExternalId() {
        UUID userId = newUser();
        FinancialTransaction saved = repository.saveAndFlush(FinancialTransaction.fromBank(
                userId, TransactionType.INCOME, new BigDecimal("1500.00"), "Otros", "Nómina",
                Instant.parse("2026-11-30T00:00:00Z"), null, "account-1", "tx-123"));

        FinancialTransaction reloaded = repository.findById(saved.getId()).orElseThrow();
        assertThat(reloaded.getSource()).isEqualTo(TransactionSource.BANK);
        assertThat(reloaded.getBankAccountUid()).isEqualTo("account-1");
        assertThat(reloaded.getExternalId()).isEqualTo("tx-123");
    }

    private UUID newUser() {
        return userRepository.saveAndFlush(new User(
                "Test", "source-" + UUID.randomUUID() + "@example.com", "hash")).getId();
    }
}
