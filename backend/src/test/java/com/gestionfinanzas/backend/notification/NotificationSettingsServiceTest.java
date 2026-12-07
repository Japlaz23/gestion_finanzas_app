package com.gestionfinanzas.backend.notification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.gestionfinanzas.backend.user.User;
import com.gestionfinanzas.backend.user.UserRepository;
import jakarta.validation.Validator;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest(properties = "app.security.jwt-secret=MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=")
class NotificationSettingsServiceTest {

    @Autowired
    private NotificationSettingsService service;

    @Autowired
    private NotificationSettingsRepository repository;

    @Autowired
    private UserRepository users;

    @Autowired
    private Validator validator;

    private UUID userId;

    @BeforeEach
    void setUp() {
        userId = users.save(new User("Luis", "notif-" + UUID.randomUUID() + "@example.com", "hash")).getId();
    }

    @Test
    void everythingIsOffByDefault() {
        NotificationDtos.SettingsResponse settings = service.get(userId);

        assertThat(settings.dailySummary()).isFalse();
        assertThat(settings.paymentAlerts()).isFalse();
        assertThat(settings.alertDaysBefore()).isEqualTo(3);
        assertThat(repository.findById(userId)).isEmpty();
    }

    @Test
    void updatesArePersisted() {
        service.update(userId, new NotificationDtos.SettingsRequest(true, true, 5));

        NotificationDtos.SettingsResponse settings = service.get(userId);
        assertThat(settings.dailySummary()).isTrue();
        assertThat(settings.paymentAlerts()).isTrue();
        assertThat(settings.alertDaysBefore()).isEqualTo(5);
        assertThat(repository.findAllWithSomethingEnabled())
                .extracting(NotificationSettings::getUserId).contains(userId);
    }

    @Test
    void unsubscribeTurnsOffOnlyTheRequestedEmails() {
        service.update(userId, new NotificationDtos.SettingsRequest(true, true, 3));
        String token = repository.findById(userId).orElseThrow().getUnsubscribeToken();

        service.unsubscribe(token, NotificationDtos.UnsubscribeType.SUMMARY);
        assertThat(service.get(userId).dailySummary()).isFalse();
        assertThat(service.get(userId).paymentAlerts()).isTrue();

        service.unsubscribe(token, NotificationDtos.UnsubscribeType.ALL);
        assertThat(service.get(userId).paymentAlerts()).isFalse();
    }

    @Test
    void unknownUnsubscribeTokenIsRejected() {
        assertThatThrownBy(() -> service.unsubscribe("made-up", NotificationDtos.UnsubscribeType.ALL))
                .isInstanceOf(InvalidUnsubscribeTokenException.class);
    }

    @Test
    void alertDaysMustBeBetweenOneAndFourteen() {
        assertThat(validator.validate(new NotificationDtos.SettingsRequest(true, true, 0))).isNotEmpty();
        assertThat(validator.validate(new NotificationDtos.SettingsRequest(true, true, 15))).isNotEmpty();
        assertThat(validator.validate(new NotificationDtos.SettingsRequest(true, true, 14))).isEmpty();
    }
}
