package com.gestionfinanzas.backend.banking;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.when;

import com.gestionfinanzas.backend.transaction.FinancialTransaction;
import com.gestionfinanzas.backend.transaction.TransactionRepository;
import com.gestionfinanzas.backend.transaction.TransactionSource;
import com.gestionfinanzas.backend.transaction.TransactionType;
import com.gestionfinanzas.backend.user.User;
import com.gestionfinanzas.backend.user.UserRepository;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import tools.jackson.databind.json.JsonMapper;

@SpringBootTest(properties = {
        "app.security.jwt-secret=MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=",
        "app.security.bank-data-encryption-key=AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA="
})
class BankingSyncIntegrationTest {

    private static final JsonMapper JSON = JsonMapper.builder().build();

    @MockitoBean
    private EnableBankingClient client;

    @Autowired
    private BankingService service;

    @Autowired
    private BankDataEncryptionService encryptionService;

    @Autowired
    private BankConnectionRepository connectionRepository;

    @Autowired
    private TransactionRepository transactionRepository;

    @Autowired
    private UserRepository userRepository;

    @Test
    void importsBookedMovementsOnceAndRecordsTheSync() {
        UUID userId = userRepository.save(new User(
                "Sync", "sync-" + UUID.randomUUID() + "@example.com", "hash")).getId();
        UUID connectionId = UUID.randomUUID();
        connectionRepository.save(new BankConnection(connectionId, userId, "Banco Test", "ES",
                encryptionService.encrypt("session-1", userId + ":" + connectionId),
                Instant.now().plusSeconds(3600)));

        when(client.getSession("session-1")).thenReturn(JSON.readTree("""
                {"accounts":["acc-1"]}
                """));
        when(client.getAccountTransactions(eq("acc-1"), any(LocalDate.class), any(LocalDate.class), isNull()))
                .thenReturn(JSON.readTree("""
                        {"transactions":[
                          {"transaction_id":"t1","status":"BOOK","credit_debit_indicator":"CRDT",
                           "booking_date":"2026-11-30","transaction_amount":{"amount":"1500.00","currency":"EUR"},
                           "remittance_information":["NOMINA"]},
                          {"transaction_id":"t2","status":"BOOK","credit_debit_indicator":"DBIT",
                           "booking_date":"2026-12-01","transaction_amount":{"amount":"23.45","currency":"EUR"},
                           "creditor":{"name":"MERCADONA"}},
                          {"transaction_id":"t3","status":"PDNG","credit_debit_indicator":"DBIT",
                           "booking_date":"2026-12-02","transaction_amount":{"amount":"9.99","currency":"EUR"}}
                        ]}
                        """));

        when(client.getAccountBalances("acc-1")).thenReturn(JSON.readTree("""
                {"balances":[
                  {"balance_type":"ITAV","balance_amount":{"amount":"999.00","currency":"EUR"}},
                  {"balance_type":"CLBD","balance_amount":{"amount":"2450.30","currency":"EUR"}}
                ]}
                """));

        BankingDtos.SyncResponse first = service.sync(userId, connectionId);
        BankingDtos.SyncResponse second = service.sync(userId, connectionId);

        assertThat(first.imported()).isEqualTo(2);
        assertThat(first.ignored()).isEqualTo(1);
        assertThat(first.accounts()).isEqualTo(1);
        assertThat(second.imported()).isZero();
        assertThat(second.alreadyImported()).isEqualTo(2);

        List<FinancialTransaction> stored = transactionRepository.findByUserIdOrderByOccurredAtDesc(userId);
        assertThat(stored).hasSize(2);
        assertThat(stored).allSatisfy(transaction -> {
            assertThat(transaction.getSource()).isEqualTo(TransactionSource.BANK);
            assertThat(transaction.getCategory()).isEqualTo(BankingService.IMPORTED_CATEGORY);
            assertThat(transaction.getBankConnectionId()).isEqualTo(connectionId);
        });
        assertThat(stored.get(0).getType()).isEqualTo(TransactionType.EXPENSE);
        assertThat(stored.get(1).getType()).isEqualTo(TransactionType.INCOME);
        BankConnection synced = connectionRepository.findById(connectionId).orElseThrow();
        assertThat(synced.getLastSyncedAt()).isNotNull();
        assertThat(synced.getLastBalance()).isEqualByComparingTo("2450.30");
    }

    @Test
    void cannotSyncAnotherUsersConnection() {
        UUID ownerId = userRepository.save(new User(
                "Owner", "owner-" + UUID.randomUUID() + "@example.com", "hash")).getId();
        UUID connectionId = UUID.randomUUID();
        connectionRepository.save(new BankConnection(connectionId, ownerId, "Banco Test", "ES",
                encryptionService.encrypt("session-2", ownerId + ":" + connectionId),
                Instant.now().plusSeconds(3600)));

        org.junit.jupiter.api.Assertions.assertThrows(BankConnectionNotFoundException.class,
                () -> service.sync(UUID.randomUUID(), connectionId));
    }
}
