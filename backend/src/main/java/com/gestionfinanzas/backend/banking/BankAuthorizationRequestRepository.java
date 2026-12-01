package com.gestionfinanzas.backend.banking;

import java.time.Instant;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

public interface BankAuthorizationRequestRepository
        extends JpaRepository<BankAuthorizationRequest, String> {

    @Modifying
    @Transactional
    @Query("delete from BankAuthorizationRequest request where request.state = :state "
            + "and request.expiresAt > :now")
    int consumeActive(@Param("state") String state, @Param("now") Instant now);

    void deleteByExpiresAtBefore(Instant now);
}
