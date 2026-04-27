package com.noads.service;

import com.noads.dto.ProjectDtos.CreateProjectRequest;
import com.noads.dto.ProjectDtos.ProjectResponse;
import com.noads.dto.ProjectDtos.UpdateProjectRequest;
import com.noads.entity.Project;
import com.noads.exception.NotFoundException;
import com.noads.repository.ProjectRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;

/**
 * Project CRUD. Soft-delete sets `deleted_at`; hard delete is left for a
 * future janitor job (business-layer §6.3, §9.1). Delete cascading to
 * Dataset / Session is the responsibility of those services — they read from
 * the same `deleted_at IS NULL` filter to behave consistently.
 */
@Service
public class ProjectService {

    private static final Logger log = LoggerFactory.getLogger(ProjectService.class);

    private final ProjectRepository repo;

    public ProjectService(ProjectRepository repo) {
        this.repo = repo;
    }

    @Transactional
    public ProjectResponse create(Long userId, CreateProjectRequest req) {
        Project p = new Project();
        p.setUserId(userId);
        p.setName(req.name().trim());
        p.setDescription(req.description());
        p.setDomainHint(req.domainHint());
        Instant now = Instant.now();
        p.setCreatedAt(now);
        p.setUpdatedAt(now);
        Project saved = repo.save(p);
        log.info("[project] user={} created id={} name='{}'", userId, saved.getId(), saved.getName());
        return ProjectResponse.of(saved);
    }

    public List<ProjectResponse> list(Long userId) {
        return repo.findByUserIdAndDeletedAtIsNullOrderByUpdatedAtDesc(userId)
                .stream().map(ProjectResponse::of).toList();
    }

    public Project requireOwned(Long projectId, Long userId) {
        Project p = repo.findByIdAndDeletedAtIsNull(projectId).orElseThrow(
                () -> new NotFoundException("project " + projectId + " not found")
        );
        if (!p.getUserId().equals(userId)) {
            // Treat cross-user access as 404 instead of 403 — leaks less.
            throw new NotFoundException("project " + projectId + " not found");
        }
        return p;
    }

    public ProjectResponse get(Long projectId, Long userId) {
        return ProjectResponse.of(requireOwned(projectId, userId));
    }

    @Transactional
    public ProjectResponse update(Long projectId, Long userId, UpdateProjectRequest req) {
        Project p = requireOwned(projectId, userId);
        if (req.name() != null && !req.name().isBlank()) p.setName(req.name().trim());
        if (req.description() != null) p.setDescription(req.description());
        if (req.domainHint() != null) p.setDomainHint(req.domainHint());
        p.setUpdatedAt(Instant.now());
        return ProjectResponse.of(repo.save(p));
    }

    @Transactional
    public void softDelete(Long projectId, Long userId) {
        Project p = requireOwned(projectId, userId);
        p.setDeletedAt(Instant.now());
        repo.save(p);
        log.info("[project] user={} soft-deleted id={}", userId, projectId);
    }

    /** Used by Dataset / Session services to bump activity time on writes. */
    @Transactional
    public void touch(Long projectId) {
        repo.findByIdAndDeletedAtIsNull(projectId).ifPresent(p -> {
            p.setUpdatedAt(Instant.now());
            repo.save(p);
        });
    }
}
