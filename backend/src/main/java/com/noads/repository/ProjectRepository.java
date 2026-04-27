package com.noads.repository;

import com.noads.entity.Project;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface ProjectRepository extends JpaRepository<Project, Long> {

    /** Active (non-deleted) projects for a user, newest activity first. */
    List<Project> findByUserIdAndDeletedAtIsNullOrderByUpdatedAtDesc(Long userId);

    Optional<Project> findByIdAndDeletedAtIsNull(Long id);
}
