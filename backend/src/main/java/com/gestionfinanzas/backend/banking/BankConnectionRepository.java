package com.gestionfinanzas.backend.banking;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface BankConnectionRepository extends JpaRepository<BankConnection, UUID> {

    List<BankConnection> findByUserIdOrderByCreatedAtDesc(UUID userId);

    Optional<BankConnection> findByIdAndUserId(UUID id, UUID userId);

    List<BankConnection> findByUserId(UUID userId);
}
