package com.gestionfinanzas.backend.transaction;

import java.time.Instant;
import com.gestionfinanzas.backend.user.UserRepository;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class TransactionService {

    private final TransactionRepository repository;
    private final UserRepository userRepository;

    public TransactionService(TransactionRepository repository, UserRepository userRepository) {
        this.repository = repository;
        this.userRepository = userRepository;
    }

    @Transactional(readOnly = true)
    public List<TransactionDtos.Response> findAll(UUID userId, Instant from, Instant to) {
        List<FinancialTransaction> transactions = from == null && to == null
                ? repository.findByUserIdOrderByOccurredAtDesc(userId)
                : repository.findByUserIdAndOccurredAtGreaterThanEqualAndOccurredAtLessThanOrderByOccurredAtDesc(
                        userId, from, to);
        return transactions.stream().map(TransactionDtos.Response::from).toList();
    }

    @Transactional
    public TransactionDtos.Response create(TransactionDtos.CreateRequest request) {
        if (!userRepository.existsById(request.userId())) {
            throw new UserNotFoundException(request.userId());
        }
        FinancialTransaction transaction = new FinancialTransaction(request.userId(), request.type(),
                request.amount(), request.category().trim(), request.description(), request.occurredAt());
        return TransactionDtos.Response.from(repository.save(transaction));
    }

    @Transactional
    public void delete(UUID userId, UUID id) {
        FinancialTransaction transaction = repository.findById(id)
                .filter(item -> item.getUserId().equals(userId))
                .orElseThrow(() -> new TransactionNotFoundException(id));
        repository.delete(transaction);
    }
}
