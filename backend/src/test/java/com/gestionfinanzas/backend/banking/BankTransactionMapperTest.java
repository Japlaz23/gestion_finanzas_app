package com.gestionfinanzas.backend.banking;

import static org.assertj.core.api.Assertions.assertThat;

import com.gestionfinanzas.backend.transaction.TransactionType;
import java.math.BigDecimal;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

class BankTransactionMapperTest {

    private static final JsonMapper JSON = JsonMapper.builder().build();

    @Test
    void creditIsIncomeAndDebitIsExpenseWithPositiveAmounts() {
        BankTransactionMapper mapper = new BankTransactionMapper();

        var income = mapper.toMovement(json("""
                {"transaction_id":"t1","status":"BOOK","credit_debit_indicator":"CRDT",
                 "booking_date":"2026-11-30","transaction_amount":{"amount":"1500.00","currency":"EUR"},
                 "remittance_information":["NOMINA","NOVIEMBRE"]}
                """)).orElseThrow();
        var expense = mapper.toMovement(json("""
                {"transaction_id":"t2","status":"BOOK","credit_debit_indicator":"DBIT",
                 "booking_date":"2026-12-01","transaction_amount":{"amount":"-23.45","currency":"EUR"},
                 "creditor":{"name":"MERCADONA"}}
                """)).orElseThrow();

        assertThat(income.type()).isEqualTo(TransactionType.INCOME);
        assertThat(income.amount()).isEqualByComparingTo("1500.00");
        assertThat(income.description()).isEqualTo("NOMINA · NOVIEMBRE");
        assertThat(income.occurredAt()).isEqualTo(Instant.parse("2026-11-30T12:00:00Z"));
        assertThat(expense.type()).isEqualTo(TransactionType.EXPENSE);
        assertThat(expense.amount()).isEqualByComparingTo(new BigDecimal("23.45"));
        assertThat(expense.description()).isEqualTo("MERCADONA");
    }

    @Test
    void ignoresPendingZeroAndUndatedMovements() {
        BankTransactionMapper mapper = new BankTransactionMapper();

        assertThat(mapper.toMovement(json("""
                {"transaction_id":"p","status":"PDNG","credit_debit_indicator":"DBIT",
                 "booking_date":"2026-12-01","transaction_amount":{"amount":"5"}}
                """))).isEmpty();
        assertThat(mapper.toMovement(json("""
                {"transaction_id":"z","status":"BOOK","booking_date":"2026-12-01",
                 "transaction_amount":{"amount":"0.00"}}
                """))).isEmpty();
        assertThat(mapper.toMovement(json("""
                {"transaction_id":"d","status":"BOOK","transaction_amount":{"amount":"3"}}
                """))).isEmpty();
    }

    @Test
    void movementsWithoutBankIdGetStableDistinctIds() {
        String coffee = """
                {"status":"BOOK","credit_debit_indicator":"DBIT","booking_date":"2026-12-02",
                 "transaction_amount":{"amount":"1.80","currency":"EUR"},"remittance_information":["CAFE"]}
                """;
        BankTransactionMapper firstSync = new BankTransactionMapper();
        String first = firstSync.toMovement(json(coffee)).orElseThrow().externalId();
        String second = firstSync.toMovement(json(coffee)).orElseThrow().externalId();

        BankTransactionMapper laterSync = new BankTransactionMapper();
        String firstAgain = laterSync.toMovement(json(coffee)).orElseThrow().externalId();

        assertThat(first).isNotEqualTo(second);
        assertThat(firstAgain).isEqualTo(first);
    }

    private static JsonNode json(String value) {
        return JSON.readTree(value);
    }
}
