package com.gestionfinanzas.backend.goal;

import com.gestionfinanzas.backend.transaction.UserNotFoundException;
import com.gestionfinanzas.backend.user.UserRepository;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class GoalService {
    private final GoalRepository repository;
    private final GoalContributionRepository contributionRepository;
    private final UserRepository userRepository;

    public GoalService(GoalRepository repository, GoalContributionRepository contributionRepository,
                       UserRepository userRepository) {
        this.repository = repository;
        this.contributionRepository = contributionRepository;
        this.userRepository = userRepository;
    }

    @Transactional(readOnly = true)
    public List<GoalDtos.Response> findAll(UUID userId) {
        return repository.findByUserIdOrderByDeadlineAsc(userId).stream().map(GoalDtos.Response::from).toList();
    }

    @Transactional
    public GoalDtos.Response create(GoalDtos.CreateRequest request) {
        if (!userRepository.existsById(request.userId())) {
            throw new UserNotFoundException(request.userId());
        }
        if (request.savedAmount().compareTo(request.targetAmount()) > 0) {
            throw new IllegalArgumentException("El progreso no puede superar el importe objetivo");
        }
        Goal goal = new Goal(request.userId(), request.name().trim(), request.targetAmount(),
                request.savedAmount(), request.deadline());
        Goal savedGoal = repository.save(goal);
        if (request.savedAmount().compareTo(BigDecimal.ZERO) > 0) {
            contributionRepository.save(new GoalContribution(savedGoal.getId(), request.savedAmount(),
                    "Ahorro inicial", Instant.now()));
        }
        return GoalDtos.Response.from(savedGoal);
    }

    @Transactional(readOnly = true)
    public List<GoalContributionDtos.Response> findContributions(UUID userId, UUID goalId) {
        Goal goal = repository.findByIdAndUserId(goalId, userId)
                .orElseThrow(() -> new IllegalArgumentException("Objetivo no encontrado"));
        return contributionRepository.findByGoalIdOrderByContributedAtDescIdDesc(goal.getId())
                .stream().map(GoalContributionDtos.Response::from).toList();
    }

    @Transactional
    public GoalContributionDtos.AddResponse addContribution(
            UUID userId, UUID goalId, GoalContributionDtos.CreateRequest request) {
        Goal goal = repository.findForUpdateByIdAndUserId(goalId, userId)
                .orElseThrow(() -> new IllegalArgumentException("Objetivo no encontrado"));
        BigDecimal updatedAmount = goal.getSavedAmount().add(request.amount());
        if (updatedAmount.compareTo(goal.getTargetAmount()) > 0) {
            throw new IllegalArgumentException("La aportación supera el importe que falta para completar el objetivo");
        }

        goal.addSavings(request.amount());
        Goal savedGoal = repository.save(goal);
        String note = request.note() == null || request.note().isBlank() ? null : request.note().trim();
        GoalContribution contribution = contributionRepository.save(
                new GoalContribution(goal.getId(), request.amount(), note, Instant.now()));
        return GoalContributionDtos.AddResponse.from(savedGoal, contribution);
    }

    @Transactional
    public void delete(UUID userId, UUID id) {
        repository.findById(id).filter(item -> item.getUserId().equals(userId)).ifPresent(repository::delete);
    }

    @Transactional
    public GoalDtos.Response update(UUID userId, UUID id, GoalDtos.UpdateRequest request) {
        Goal goal = repository.findForUpdateByIdAndUserId(id, userId)
                .orElseThrow(() -> new IllegalArgumentException("Objetivo no encontrado"));
        if (request.savedAmount().compareTo(request.targetAmount()) > 0) {
            throw new IllegalArgumentException("La cantidad disponible no puede superar el importe objetivo");
        }
        if (request.savedAmount().compareTo(goal.getSavedAmount()) != 0) {
            throw new IllegalArgumentException("Añade o modifica el ahorro mediante una aportación para conservar el historial");
        }
        goal.update(request.name().trim(), request.targetAmount(), request.savedAmount(), request.deadline());
        return GoalDtos.Response.from(repository.save(goal));
    }
}
