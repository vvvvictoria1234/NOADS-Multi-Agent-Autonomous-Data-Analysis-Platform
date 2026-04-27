package com.noads.repository;

import com.noads.entity.Artifact;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;

public interface ArtifactRepository extends JpaRepository<Artifact, Long> {

    List<Artifact> findBySessionIdOrderByCreatedAtAsc(Long sessionId);

    Optional<Artifact> findBySessionIdAndLogicalPath(Long sessionId, String logicalPath);

    long countBySessionId(Long sessionId);

    /** Project-scope artifact listing for ProjectArtifactsPanel (frontend §6.7). */
    @Query("""
        select a from Artifact a, Session s
         where a.sessionId = s.id
           and s.projectId = ?1
           and s.deletedAt is null
         order by a.createdAt desc
        """)
    List<Artifact> findByProjectId(Long projectId);
}
