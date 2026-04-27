package com.noads.service;

import com.noads.config.StorageConfig.StoragePaths;
import com.noads.entity.Artifact;
import com.noads.entity.Session;
import com.noads.exception.NotFoundException;
import com.noads.repository.ArtifactRepository;
import com.noads.repository.SessionRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;

/**
 * Index of files Python wrote during a Session run.
 *
 * `recordWrite` is called from the SSE proxy when a `file_write` event is
 * forwarded — that's the cheapest place to capture artifacts without polling
 * the filesystem. Logical paths are stored relative to session.output_root
 * for portability across machines.
 */
@Service
public class ArtifactService {

    private static final Logger log = LoggerFactory.getLogger(ArtifactService.class);

    private final ArtifactRepository repo;
    private final SessionRepository sessionRepo;
    private final StoragePaths paths;

    public ArtifactService(ArtifactRepository repo, SessionRepository sessionRepo, StoragePaths paths) {
        this.repo = repo;
        this.sessionRepo = sessionRepo;
        this.paths = paths;
    }

    public List<Artifact> listForSession(Long sessionId) {
        return repo.findBySessionIdOrderByCreatedAtAsc(sessionId);
    }

    public List<Artifact> listForProject(Long projectId) {
        return repo.findByProjectId(projectId);
    }

    public Artifact get(Long artifactId) {
        return repo.findById(artifactId).orElseThrow(
                () -> new NotFoundException("artifact " + artifactId + " not found")
        );
    }

    /** Resolve to an absolute readable path, or throw 404 if missing on disk. */
    public Path resolveAbsolute(Artifact a) {
        Session s = sessionRepo.findById(a.getSessionId()).orElseThrow(
                () -> new NotFoundException("parent session missing for artifact " + a.getId())
        );
        Path root = s.getOutputRoot() == null
                ? paths.sessions().resolve(String.valueOf(s.getId()))
                : Paths.get(s.getOutputRoot());
        Path p = root.resolve(a.getLogicalPath()).toAbsolutePath().normalize();
        if (!Files.isRegularFile(p)) {
            throw new NotFoundException("artifact file missing: " + a.getLogicalPath());
        }
        return p;
    }

    /**
     * Idempotent registration of a written file.
     *
     * @param sessionId  owning session
     * @param absolutePath path Python reported in the file_write event
     */
    @Transactional
    public Artifact recordWrite(Long sessionId, String absolutePath) {
        Session s = sessionRepo.findById(sessionId).orElse(null);
        if (s == null || s.getOutputRoot() == null) {
            // Session was deleted between run and event — drop silently.
            return null;
        }
        Path root = Paths.get(s.getOutputRoot()).toAbsolutePath().normalize();
        Path file = Paths.get(absolutePath).toAbsolutePath().normalize();
        String logical = relativizeOrAbsolute(root, file);
        return repo.findBySessionIdAndLogicalPath(sessionId, logical).orElseGet(() -> {
            Artifact a = new Artifact();
            a.setSessionId(sessionId);
            a.setLogicalPath(logical);
            a.setKind(Artifact.kindFromPath(logical));
            try {
                if (Files.isRegularFile(file)) a.setSizeBytes(Files.size(file));
            } catch (IOException e) {
                log.debug("[artifact] could not stat {}: {}", file, e.getMessage());
            }
            log.info("[artifact] session={} +{} ({})", sessionId, logical, a.getKind());
            return repo.save(a);
        });
    }

    private static String relativizeOrAbsolute(Path root, Path file) {
        try {
            return root.relativize(file).toString().replace('\\', '/');
        } catch (IllegalArgumentException e) {
            // Different drives on Windows or path outside output root —
            // record the absolute path as-is so we don't lose the event.
            return file.toString().replace('\\', '/');
        }
    }
}
