package com.noads.repository;

import com.noads.entity.Session;
import com.noads.entity.SessionStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface SessionRepository extends JpaRepository<Session, Long> {

    List<Session> findByProjectIdAndDeletedAtIsNullOrderByCreatedAtDesc(Long projectId);

    Optional<Session> findByIdAndDeletedAtIsNull(Long id);

    long countByProjectIdAndDeletedAtIsNull(Long projectId);

    long countByDatasetIdAndDeletedAtIsNull(Long datasetId);

    /** Crash-recovery / janitor: anything left in an active state at startup. */
    List<Session> findByStatusIn(List<SessionStatus> statuses);
}
