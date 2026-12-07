package com.gestionfinanzas.backend.user;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PasswordResetTokenRepository extends JpaRepository<PasswordResetToken, UUID> {

    Optional<PasswordResetToken> findByTokenHash(String tokenHash);

    boolean existsByUserIdAndCreatedAtAfter(UUID userId, Instant createdAfter);

    /** Marca el token como usado solo si nadie lo ha usado antes; devuelve 1 si lo ha conseguido. */
    @Modifying
    @Query("""
            update PasswordResetToken t set t.usedAt = :usedAt
            where t.id = :id and t.usedAt is null and t.expiresAt > :usedAt
            """)
    int consume(@Param("id") UUID id, @Param("usedAt") Instant usedAt);

    @Modifying
    @Query("delete from PasswordResetToken t where t.userId = :userId and t.id <> :keepId")
    void deleteOthersForUser(@Param("userId") UUID userId, @Param("keepId") UUID keepId);

    @Modifying
    @Query("delete from PasswordResetToken t where t.expiresAt < :now")
    void deleteExpired(@Param("now") Instant now);
}
