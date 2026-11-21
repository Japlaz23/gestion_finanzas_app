package com.gestionfinanzas.backend.goal;

import com.gestionfinanzas.backend.transaction.UserNotFoundException;
import com.gestionfinanzas.backend.user.UserRepository;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class GoalService {
    private final GoalRepository repository;
    private final UserRepository userRepository;

    public GoalService(GoalRepository repository, UserRepository userRepository) {
        this.repository = repository;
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
        return GoalDtos.Response.from(repository.save(goal));
    }

    @Transactional
    public void delete(UUID userId, UUID id) {
        repository.findById(id).filter(item -> item.getUserId().equals(userId)).ifPresent(repository::delete);
    }

    @Transactional
    public GoalDtos.Response update(UUID userId, UUID id, GoalDtos.UpdateRequest request) {
        Goal goal = repository.findById(id)
                .filter(item -> item.getUserId().equals(userId))
                .orElseThrow(() -> new IllegalArgumentException("Objetivo no encontrado"));
        if (request.savedAmount().compareTo(request.targetAmount()) > 0) {
            throw new IllegalArgumentException("La cantidad disponible no puede superar el importe objetivo");
        }
        goal.update(request.name().trim(), request.targetAmount(), request.savedAmount(), request.deadline());
        return GoalDtos.Response.from(repository.save(goal));
    }
}
