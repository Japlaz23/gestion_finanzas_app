package com.gestionfinanzas.backend.scheduledpayment;

import com.gestionfinanzas.backend.transaction.UserNotFoundException;
import com.gestionfinanzas.backend.user.UserRepository;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ScheduledPaymentService {
    private final ScheduledPaymentRepository repository;
    private final UserRepository userRepository;

    public ScheduledPaymentService(ScheduledPaymentRepository repository, UserRepository userRepository) {
        this.repository = repository;
        this.userRepository = userRepository;
    }

    @Transactional(readOnly = true)
    public List<ScheduledPaymentDtos.Response> findAll(UUID userId) {
        return repository.findByUserIdOrderByNextDueDateAsc(userId).stream()
                .map(ScheduledPaymentDtos.Response::from).toList();
    }

    @Transactional
    public ScheduledPaymentDtos.Response create(ScheduledPaymentDtos.CreateRequest request) {
        if (!userRepository.existsById(request.userId())) {
            throw new UserNotFoundException(request.userId());
        }
        ScheduledPayment payment = new ScheduledPayment(request.userId(), request.name().trim(),
                request.amount(), request.category().trim(), request.nextDueDate(), request.frequency());
        return ScheduledPaymentDtos.Response.from(repository.save(payment));
    }

    @Transactional
    public void delete(UUID userId, UUID id) {
        repository.findById(id).filter(item -> item.getUserId().equals(userId))
                .ifPresent(repository::delete);
    }
}
