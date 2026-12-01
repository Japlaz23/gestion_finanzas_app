package com.gestionfinanzas.backend.goal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.gestionfinanzas.backend.user.UserRepository;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class GoalServiceTest {
    @Mock
    private GoalRepository repository;

    @Mock
    private GoalContributionRepository contributionRepository;

    @Mock
    private UserRepository userRepository;

    @InjectMocks
    private GoalService service;

    @Test
    void addContributionUpdatesBalanceAndRecordsTrimmedNote() {
        UUID userId = UUID.randomUUID();
        UUID goalId = UUID.randomUUID();
        Goal goal = new Goal(userId, "Viaje", new BigDecimal("100.00"),
                new BigDecimal("25.00"), LocalDate.of(2027, 1, 1));
        when(repository.findForUpdateByIdAndUserId(goalId, userId)).thenReturn(Optional.of(goal));
        when(repository.save(goal)).thenReturn(goal);
        when(contributionRepository.save(any(GoalContribution.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        GoalContributionDtos.AddResponse response = service.addContribution(userId, goalId,
                new GoalContributionDtos.CreateRequest(new BigDecimal("15.00"), "  Ahorro mensual  "));

        assertEquals(new BigDecimal("40.00"), response.goal().savedAmount());
        assertEquals(new BigDecimal("15.00"), response.contribution().amount());
        assertEquals("Ahorro mensual", response.contribution().note());
    }

    @Test
    void addContributionRejectsAmountAboveRemainingBalance() {
        UUID userId = UUID.randomUUID();
        UUID goalId = UUID.randomUUID();
        Goal goal = new Goal(userId, "Viaje", new BigDecimal("100.00"),
                new BigDecimal("95.00"), null);
        when(repository.findForUpdateByIdAndUserId(goalId, userId)).thenReturn(Optional.of(goal));

        assertThrows(IllegalArgumentException.class, () -> service.addContribution(userId, goalId,
                new GoalContributionDtos.CreateRequest(new BigDecimal("5.01"), null)));

        verify(repository, never()).save(any(Goal.class));
        verify(contributionRepository, never()).save(any(GoalContribution.class));
    }

    @Test
    void createGoalRecordsNonZeroInitialSavings() {
        UUID userId = UUID.randomUUID();
        when(userRepository.existsById(userId)).thenReturn(true);
        when(repository.save(any(Goal.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(contributionRepository.save(any(GoalContribution.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        service.create(new GoalDtos.CreateRequest(userId, "Viaje", new BigDecimal("100.00"),
                new BigDecimal("20.00"), null));

        ArgumentCaptor<GoalContribution> contributionCaptor = ArgumentCaptor.forClass(GoalContribution.class);
        verify(contributionRepository).save(contributionCaptor.capture());
        assertEquals(new BigDecimal("20.00"), contributionCaptor.getValue().getAmount());
        assertEquals("Ahorro inicial", contributionCaptor.getValue().getNote());
    }

    @Test
    void updateRejectsManualChangesToSavedAmount() {
        UUID userId = UUID.randomUUID();
        UUID goalId = UUID.randomUUID();
        Goal goal = new Goal(userId, "Viaje", new BigDecimal("100.00"),
                new BigDecimal("20.00"), null);
        when(repository.findForUpdateByIdAndUserId(goalId, userId)).thenReturn(Optional.of(goal));

        assertThrows(IllegalArgumentException.class, () -> service.update(userId, goalId,
                new GoalDtos.UpdateRequest("Viaje", new BigDecimal("100.00"),
                        new BigDecimal("25.00"), null)));

        verify(repository, never()).save(any(Goal.class));
    }
}
