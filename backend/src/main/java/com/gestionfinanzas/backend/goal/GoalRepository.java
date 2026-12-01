package com.gestionfinanzas.backend.goal;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface GoalRepository extends JpaRepository<Goal, UUID> {
    List<Goal> findByUserIdOrderByDeadlineAsc(UUID userId);

    Optional<Goal> findByIdAndUserId(UUID id, UUID userId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select goal from Goal goal where goal.id = :id and goal.userId = :userId")
    Optional<Goal> findForUpdateByIdAndUserId(@Param("id") UUID id, @Param("userId") UUID userId);
}
