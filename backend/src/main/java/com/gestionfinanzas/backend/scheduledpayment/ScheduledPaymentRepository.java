package com.gestionfinanzas.backend.scheduledpayment;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ScheduledPaymentRepository extends JpaRepository<ScheduledPayment, UUID> {
    List<ScheduledPayment> findByUserIdOrderByNextDueDateAsc(UUID userId);
}
