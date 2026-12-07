package com.gestionfinanzas.backend.notification;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface NotificationSettingsRepository extends JpaRepository<NotificationSettings, UUID> {

    Optional<NotificationSettings> findByUnsubscribeToken(String unsubscribeToken);

    @Query("select s from NotificationSettings s where s.dailySummary = true or s.paymentAlerts = true")
    List<NotificationSettings> findAllWithSomethingEnabled();
}
