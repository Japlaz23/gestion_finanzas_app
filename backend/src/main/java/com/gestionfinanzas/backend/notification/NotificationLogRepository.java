package com.gestionfinanzas.backend.notification;

import java.time.LocalDate;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

public interface NotificationLogRepository extends JpaRepository<NotificationLog, UUID> {

    boolean existsByUserIdAndKindAndSentFor(UUID userId, NotificationLog.Kind kind, LocalDate sentFor);

    @Transactional
    @Modifying
    @Query("delete from NotificationLog l where l.sentFor < :before")
    int deleteOlderThan(@Param("before") LocalDate before);
}
