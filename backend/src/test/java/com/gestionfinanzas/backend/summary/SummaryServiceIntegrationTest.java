package com.gestionfinanzas.backend.summary;

import static org.assertj.core.api.Assertions.assertThat;

import com.gestionfinanzas.backend.banking.BankConnection;
import com.gestionfinanzas.backend.banking.BankConnectionRepository;
import com.gestionfinanzas.backend.transaction.FinancialTransaction;
import com.gestionfinanzas.backend.transaction.TransactionRepository;
import com.gestionfinanzas.backend.transaction.TransactionSource;
import com.gestionfinanzas.backend.transaction.TransactionType;
import com.gestionfinanzas.backend.user.User;
import com.gestionfinanzas.backend.user.UserRepository;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest(properties = "app.security.jwt-secret=MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=")
@Transactional
class SummaryServiceIntegrationTest {

    private static final Instant FROM = Instant.parse("2026-11-01T00:00:00Z");
    private static final Instant TO = Instant.parse("2026-12-01T00:00:00Z");
    private static final Instant IN_PERIOD = Instant.parse("2026-11-15T12:00:00Z");

    @Autowired
    private SummaryService service;

    @Autowired
    private TransactionRepository transactions;

    @Autowired
    private BankConnectionRepository connections;

    @Autowired
    private UserRepository users;

    private UUID userId;

    @BeforeEach
    void setUp() {
        userId = users.save(new User("Resumen", "summary-" + UUID.randomUUID() + "@example.com", "hash")).getId();
        // Efectivo: +200 ingreso, -50 gasto en el periodo; -30 antes del periodo.
        cash(TransactionType.INCOME, "200.00", "Otros", IN_PERIOD);
        cash(TransactionType.EXPENSE, "50.00", "Ocio", IN_PERIOD);
        cash(TransactionType.EXPENSE, "30.00", "Ocio", Instant.parse("2026-10-10T12:00:00Z"));
        // Banco: +1500 nómina, -100 supermercado en el periodo.
        bank(TransactionType.INCOME, "1500.00", "Otros", "n1");
        bank(TransactionType.EXPENSE, "100.00", "Alimentación", "s1");
        BankConnection connection = new BankConnection(UUID.randomUUID(), userId, "Banco", "ES", "cipher",
                Instant.now().plusSeconds(3600));
        connection.markSynced(Instant.parse("2026-12-01T08:00:00Z"), new BigDecimal("3000.00"));
        connections.save(connection);
    }

    @Test
    void combinesCashAndBankByDefault() {
        SummaryDtos.Response summary = service.summarize(userId, FROM, TO, null);

        assertThat(summary.totalIncome()).isEqualByComparingTo("1700.00");
        assertThat(summary.totalExpenses()).isEqualByComparingTo("150.00");
        assertThat(summary.balance()).isEqualByComparingTo("1550.00");
        assertThat(summary.bySource()).extracting(SummaryDtos.SourceTotal::source)
                .containsExactly(TransactionSource.CASH, TransactionSource.BANK);
        SummaryDtos.SourceTotal cash = summary.bySource().get(0);
        SummaryDtos.SourceTotal bank = summary.bySource().get(1);
        assertThat(cash.income()).isEqualByComparingTo("200.00");
        assertThat(cash.expenses()).isEqualByComparingTo("50.00");
        assertThat(bank.income()).isEqualByComparingTo("1500.00");
        assertThat(bank.expenses()).isEqualByComparingTo("100.00");
    }

    @Test
    void filtersTotalsAndCategoriesBySource() {
        SummaryDtos.Response cashOnly = service.summarize(userId, FROM, TO, TransactionSource.CASH);
        SummaryDtos.Response bankOnly = service.summarize(userId, FROM, TO, TransactionSource.BANK);

        assertThat(cashOnly.totalIncome()).isEqualByComparingTo("200.00");
        assertThat(cashOnly.totalExpenses()).isEqualByComparingTo("50.00");
        assertThat(cashOnly.byCategory()).extracting(SummaryDtos.CategoryTotal::category)
                .doesNotContain("Alimentación");
        assertThat(bankOnly.totalIncome()).isEqualByComparingTo("1500.00");
        assertThat(bankOnly.byCategory()).extracting(SummaryDtos.CategoryTotal::category)
                .contains("Alimentación").doesNotContain("Ocio");
        // El reparto por origen no depende del filtro.
        assertThat(bankOnly.bySource()).hasSize(2);
    }

    @Test
    void balancesAddAllTimeCashToLastBankBalance() {
        SummaryDtos.Balances balances = service.summarize(userId, FROM, TO, null).balances();

        assertThat(balances.cash()).isEqualByComparingTo("120.00");
        assertThat(balances.bank()).isEqualByComparingTo("3000.00");
        assertThat(balances.total()).isEqualByComparingTo("3120.00");
        assertThat(balances.bankUpdatedAt()).isEqualTo(Instant.parse("2026-12-01T08:00:00Z"));
    }

    @Test
    void cashBalanceIncludesMovementsLaterToday() {
        // La app guarda los movimientos del día a mediodía; deben contar aunque aún no sea esa hora.
        cash(TransactionType.INCOME, "40.00", "Otros", Instant.now().plusSeconds(6 * 3600));

        assertThat(service.summarize(userId, FROM, TO, null).balances().cash()).isEqualByComparingTo("160.00");
    }

    @Test
    void bankBalanceIsNullWithoutSyncedConnections() {
        UUID otherUser = users.save(new User("Sin banco", "nobank-" + UUID.randomUUID() + "@example.com",
                "hash")).getId();
        transactions.save(new FinancialTransaction(otherUser, TransactionType.INCOME,
                new BigDecimal("10.00"), "Otros", null, IN_PERIOD));

        SummaryDtos.Balances balances = service.summarize(otherUser, FROM, TO, null).balances();

        assertThat(balances.bank()).isNull();
        assertThat(balances.total()).isEqualByComparingTo("10.00");
    }

    private void cash(TransactionType type, String amount, String category, Instant at) {
        transactions.save(new FinancialTransaction(userId, type, new BigDecimal(amount), category, null, at));
    }

    private void bank(TransactionType type, String amount, String category, String externalId) {
        transactions.save(FinancialTransaction.fromBank(userId, type, new BigDecimal(amount), category, null,
                IN_PERIOD, null, "acc", externalId));
    }
}
