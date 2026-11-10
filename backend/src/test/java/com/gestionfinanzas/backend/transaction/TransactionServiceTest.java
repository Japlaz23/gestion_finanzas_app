package com.gestionfinanzas.backend.transaction;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.gestionfinanzas.backend.user.UserRepository;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class TransactionServiceTest {

    @Mock
    private TransactionRepository repository;

    @Mock
    private UserRepository userRepository;

    @Test
    void findAllWithoutDatesUsesUnfilteredQuery() {
        UUID userId = UUID.randomUUID();
        FinancialTransaction transaction = transaction(userId);
        when(repository.findByUserIdOrderByOccurredAtDesc(userId)).thenReturn(List.of(transaction));

        List<TransactionDtos.Response> result = service().findAll(userId, null, null);

        assertEquals(1, result.size());
        assertEquals("Comida", result.getFirst().category());
        verify(repository).findByUserIdOrderByOccurredAtDesc(userId);
    }

    @Test
    void findAllWithDatesUsesDateRangeQuery() {
        UUID userId = UUID.randomUUID();
        Instant from = Instant.parse("2026-01-01T00:00:00Z");
        Instant to = Instant.parse("2026-02-01T00:00:00Z");
        when(repository.findByUserIdAndOccurredAtGreaterThanEqualAndOccurredAtLessThanOrderByOccurredAtDesc(
                userId, from, to)).thenReturn(List.of());

        assertEquals(0, service().findAll(userId, from, to).size());
        verify(repository).findByUserIdAndOccurredAtGreaterThanEqualAndOccurredAtLessThanOrderByOccurredAtDesc(
                userId, from, to);
    }

    @Test
    void createRejectsUnknownUser() {
        UUID userId = UUID.randomUUID();
        when(userRepository.existsById(userId)).thenReturn(false);

        assertThrows(UserNotFoundException.class, () -> service().create(request(userId)));
        verify(repository, never()).save(any(FinancialTransaction.class));
    }

    @Test
    void createTrimsCategoryAndMapsSavedTransaction() {
        UUID userId = UUID.randomUUID();
        when(userRepository.existsById(userId)).thenReturn(true);
        when(repository.save(any(FinancialTransaction.class))).thenAnswer(invocation -> invocation.getArgument(0));

        TransactionDtos.Response result = service().create(request(userId));

        assertEquals("Comida", result.category());
        assertEquals(TransactionType.EXPENSE, result.type());
        assertEquals(new BigDecimal("12.50"), result.amount());
    }

    @Test
    void deleteRejectsTransactionOwnedByAnotherUser() {
        UUID ownerId = UUID.randomUUID();
        UUID otherUserId = UUID.randomUUID();
        UUID transactionId = UUID.randomUUID();
        when(repository.findById(transactionId)).thenReturn(Optional.of(transaction(ownerId)));

        assertThrows(TransactionNotFoundException.class, () -> service().delete(otherUserId, transactionId));
        verify(repository, never()).delete(any(FinancialTransaction.class));
    }

    @Test
    void deleteRemovesTransactionOwnedByUser() {
        UUID userId = UUID.randomUUID();
        FinancialTransaction transaction = transaction(userId);
        when(repository.findById(any(UUID.class))).thenReturn(Optional.of(transaction));

        service().delete(userId, UUID.randomUUID());

        verify(repository).delete(transaction);
    }

    private TransactionService service() {
        return new TransactionService(repository, userRepository);
    }

    private TransactionDtos.CreateRequest request(UUID userId) {
        return new TransactionDtos.CreateRequest(userId, TransactionType.EXPENSE,
                new BigDecimal("12.50"), " Comida ", "Cena", Instant.parse("2026-01-01T12:00:00Z"));
    }

    private FinancialTransaction transaction(UUID userId) {
        return new FinancialTransaction(userId, TransactionType.EXPENSE, new BigDecimal("12.50"),
                "Comida", "Cena", Instant.parse("2026-01-01T12:00:00Z"));
    }
}