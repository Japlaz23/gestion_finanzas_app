package com.gestionfinanzas.backend.scheduledpayment;

import com.gestionfinanzas.backend.config.AppTime;

import com.gestionfinanzas.backend.transaction.UserNotFoundException;
import com.gestionfinanzas.backend.user.UserRepository;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ScheduledPaymentService {
    private final ScheduledPaymentRepository repository;
    private final UserRepository userRepository;
    private final AppTime appTime;

    public ScheduledPaymentService(ScheduledPaymentRepository repository, UserRepository userRepository,
                                   AppTime appTime) {
        this.repository = repository;
        this.userRepository = userRepository;
        this.appTime = appTime;
    }

    @Transactional(readOnly = true)
    public List<ScheduledPaymentDtos.Response> findAll(UUID userId) {
        LocalDate today = appTime.today();
        return repository.findByUserIdOrderByNextDueDateAsc(userId).stream()
                .map(payment -> ScheduledPaymentDtos.Response.from(payment, today))
                .sorted(Comparator.comparing(ScheduledPaymentDtos.Response::nextOccurrence))
                .toList();
    }

    @Transactional
    public ScheduledPaymentDtos.Response create(UUID userId, ScheduledPaymentDtos.CreateRequest request) {
        if (!userRepository.existsById(userId)) {
            throw new UserNotFoundException(userId);
        }
        ScheduledPayment payment = new ScheduledPayment(userId, request.name().trim(),
                request.amount(), request.category().trim(), request.nextDueDate(), request.frequency());
        return ScheduledPaymentDtos.Response.from(repository.save(payment), appTime.today());
    }

    @Transactional
    public void delete(UUID userId, UUID id) {
        repository.findById(id).filter(item -> item.getUserId().equals(userId))
                .ifPresent(repository::delete);
    }
}
