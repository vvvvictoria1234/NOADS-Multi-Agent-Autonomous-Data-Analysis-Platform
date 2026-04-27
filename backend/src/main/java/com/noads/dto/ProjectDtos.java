package com.noads.dto;

import com.noads.entity.Project;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.time.Instant;

/**
 * Project HTTP shapes. Records keep the wire format declarative and avoid
 * accidental Hibernate-detached-entity leaks through controllers.
 */
public final class ProjectDtos {

    private ProjectDtos() {}

    public record ProjectResponse(
            Long id,
            String name,
            String description,
            String domainHint,
            Instant createdAt,
            Instant updatedAt,
            // Counts populated by ProjectService when the consumer needs them
            // (Dashboard / ProjectView header). null elsewhere.
            Integer datasetCount,
            Integer sessionCount,
            Integer artifactCount
    ) {
        public static ProjectResponse of(Project p) {
            return new ProjectResponse(
                    p.getId(), p.getName(), p.getDescription(), p.getDomainHint(),
                    p.getCreatedAt(), p.getUpdatedAt(),
                    null, null, null
            );
        }

        public ProjectResponse withCounts(int datasets, int sessions, int artifacts) {
            return new ProjectResponse(
                    id, name, description, domainHint, createdAt, updatedAt,
                    datasets, sessions, artifacts
            );
        }
    }

    public record CreateProjectRequest(
            @NotBlank @Size(max = 128) String name,
            @Size(max = 2000) String description,
            @Size(max = 64) String domainHint
    ) {}

    public record UpdateProjectRequest(
            @Size(max = 128) String name,
            @Size(max = 2000) String description,
            @Size(max = 64) String domainHint
    ) {}
}
