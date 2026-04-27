package com.noads.service;

import com.noads.config.StorageConfig.StoragePaths;
import com.noads.dto.SessionDtos.ArtifactSummary;
import com.noads.dto.SessionDtos.CloneSessionRequest;
import com.noads.dto.SessionDtos.CreateSessionRequest;
import com.noads.dto.SessionDtos.HilSummary;
import com.noads.dto.SessionDtos.SessionResponse;
import com.noads.dto.SessionDtos.UpdateSessionRequest;
import com.noads.entity.Dataset;
import com.noads.entity.Session;
import com.noads.entity.SessionStatus;
import com.noads.exception.BadRequestException;
import com.noads.exception.ConflictException;
import com.noads.exception.NotFoundException;
import com.noads.repository.HilRequestRepository;
import com.noads.repository.SessionRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;

import static com.noads.dto.SessionDtos.encodeJson;

/**
 * Session CRUD + Clone + state transitions.
 *
 * State changes flow through this service so the rules in business-layer §6.1
 * stay enforced in one place. ExecutionService (M9) drives RUNNING/COMPLETED
 * via setStatus(...) — that's deliberate so the runner doesn't have to know
 * persistence details.
 */
@Service
public class SessionService {

    private static final Logger log = LoggerFactory.getLogger(SessionService.class);
    private static final DateTimeFormatter NAME_TS =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm").withZone(ZoneId.systemDefault());

    private final SessionRepository repo;
    private final HilRequestRepository hilRepo;
    private final ArtifactService artifacts;
    private final ProjectService projects;
    private final DatasetService datasets;
    private final StoragePaths paths;

    public SessionService(
            SessionRepository repo,
            HilRequestRepository hilRepo,
            ArtifactService artifacts,
            ProjectService projects,
            DatasetService datasets,
            StoragePaths paths
    ) {
        this.repo = repo;
        this.hilRepo = hilRepo;
        this.artifacts = artifacts;
        this.projects = projects;
        this.datasets = datasets;
        this.paths = paths;
    }

    // ---- read paths --------------------------------------------------------

    public List<SessionResponse> listForProject(Long projectId, Long userId) {
        projects.requireOwned(projectId, userId);
        return repo.findByProjectIdAndDeletedAtIsNullOrderByCreatedAtDesc(projectId)
                .stream().map(SessionResponse::of).toList();
    }

    public Session requireOwned(Long sessionId, Long userId) {
        Session s = repo.findByIdAndDeletedAtIsNull(sessionId).orElseThrow(
                () -> new NotFoundException("session " + sessionId + " not found")
        );
        projects.requireOwned(s.getProjectId(), userId);
        return s;
    }

    public SessionResponse detail(Long sessionId, Long userId) {
        Session s = requireOwned(sessionId, userId);
        List<ArtifactSummary> arts = artifacts.listForSession(s.getId())
                .stream().map(ArtifactSummary::of).toList();
        List<HilSummary> hils = hilRepo.findBySessionIdOrderByCheckpointNoAsc(s.getId())
                .stream().map(HilSummary::of).toList();
        return SessionResponse.of(s).withDetail(arts, hils);
    }

    // ---- write paths -------------------------------------------------------

    @Transactional
    public SessionResponse create(Long projectId, Long userId, CreateSessionRequest req) {
        projects.requireOwned(projectId, userId);
        Dataset dataset = datasets.requireOwned(req.datasetId(), userId);
        if (!dataset.getProjectId().equals(projectId)) {
            // Datasets are project-scoped; cross-project bind makes no sense.
            throw new BadRequestException("dataset " + req.datasetId()
                    + " does not belong to project " + projectId);
        }

        Session s = new Session();
        s.setProjectId(projectId);
        s.setUserId(userId);
        s.setSkillName(req.skillName());
        s.setSkillArgs(encodeJson(req.args() == null ? Map.of() : req.args()));
        s.setDatasetId(req.datasetId());
        s.setStatus(SessionStatus.CREATED);
        s.setCreatedAt(Instant.now());
        s.setName(resolveName(req.name(), req.skillName(), dataset.getLogicalName(),
                dataset.getVersion(), s.getCreatedAt()));

        Session saved = repo.save(s);
        ensureOutputRoot(saved);
        projects.touch(projectId);
        log.info("[session] user={} project={} created id={} skill={} dataset={}",
                userId, projectId, saved.getId(), saved.getSkillName(), saved.getDatasetId());
        return SessionResponse.of(saved);
    }

    @Transactional
    public SessionResponse update(Long sessionId, Long userId, UpdateSessionRequest req) {
        Session s = requireOwned(sessionId, userId);
        if (req.name() != null && !req.name().isBlank()) s.setName(req.name().trim());
        if (req.tags() != null) s.setTags(encodeJson(req.tags()));
        return SessionResponse.of(repo.save(s));
    }

    @Transactional
    public void softDelete(Long sessionId, Long userId) {
        Session s = requireOwned(sessionId, userId);
        if (s.getStatus().isActive()) {
            // Active runs need to be cancelled first; otherwise we'd orphan a
            // Python worker. Frontend should call /cancel before /delete.
            throw new ConflictException("cannot delete an active session; cancel it first");
        }
        s.setDeletedAt(Instant.now());
        repo.save(s);
        log.info("[session] user={} soft-deleted id={}", userId, sessionId);
    }

    /**
     * Clone a finished/cancelled/created session into a new CREATED session.
     * Args + dataset can be overridden; lineage is recorded via parent_session_id.
     */
    @Transactional
    public SessionResponse clone(Long sessionId, Long userId, CloneSessionRequest req) {
        Session src = requireOwned(sessionId, userId);
        if (!src.getStatus().isClonable()) {
            throw new ConflictException("session " + sessionId + " is " + src.getStatus()
                    + " — cancel or wait before cloning");
        }
        Long newDatasetId = req.datasetId() != null ? req.datasetId() : src.getDatasetId();
        Dataset dataset = datasets.requireOwned(newDatasetId, userId);
        if (!dataset.getProjectId().equals(src.getProjectId())) {
            throw new BadRequestException("clone dataset must belong to same project");
        }
        String args = req.args() != null ? encodeJson(req.args()) : src.getSkillArgs();

        Session clone = new Session();
        clone.setProjectId(src.getProjectId());
        clone.setUserId(userId);
        clone.setSkillName(src.getSkillName());
        clone.setSkillArgs(args);
        clone.setDatasetId(newDatasetId);
        clone.setStatus(SessionStatus.CREATED);
        clone.setParentSessionId(src.getId());
        clone.setCreatedAt(Instant.now());
        clone.setName(src.getName() + " · Clone");

        Session saved = repo.save(clone);
        ensureOutputRoot(saved);
        projects.touch(src.getProjectId());
        log.info("[session] user={} cloned src={} -> new={}", userId, src.getId(), saved.getId());
        return SessionResponse.of(saved);
    }

    // ---- state transitions used by ExecutionService -----------------------

    @Transactional
    public Session markQueued(Long sessionId, String pythonRunId) {
        Session s = repo.findByIdAndDeletedAtIsNull(sessionId).orElseThrow(
                () -> new NotFoundException("session " + sessionId + " not found")
        );
        if (s.getStatus().isActive()) {
            throw new ConflictException("session is already " + s.getStatus());
        }
        if (s.getStatus().isTerminal() && s.getStatus() != SessionStatus.CANCELLED) {
            // COMPLETED/FAILED can't restart in place — caller should clone.
            throw new ConflictException("session terminal as " + s.getStatus()
                    + "; clone to rerun");
        }
        s.setStatus(SessionStatus.QUEUED);
        s.setPythonRunId(pythonRunId);
        s.setStartedAt(Instant.now());
        s.setErrorMessage(null);
        return repo.save(s);
    }

    @Transactional
    public void setStatus(Long sessionId, SessionStatus status) {
        Session s = repo.findById(sessionId).orElseThrow(
                () -> new NotFoundException("session " + sessionId + " not found")
        );
        s.setStatus(status);
        if (status.isTerminal()) s.setCompletedAt(Instant.now());
        repo.save(s);
    }

    @Transactional
    public void recordError(Long sessionId, String message) {
        Session s = repo.findById(sessionId).orElse(null);
        if (s == null) return;
        s.setStatus(SessionStatus.FAILED);
        s.setErrorMessage(truncate(message, 4000));
        s.setCompletedAt(Instant.now());
        repo.save(s);
    }

    @Transactional
    public void recordSummary(Long sessionId, String summary) {
        Session s = repo.findById(sessionId).orElse(null);
        if (s == null) return;
        s.setLastSummary(truncate(summary, 4000));
        s.setStatus(SessionStatus.COMPLETED);
        s.setCompletedAt(Instant.now());
        repo.save(s);
    }

    @Transactional
    public void recordCancelled(Long sessionId) {
        setStatus(sessionId, SessionStatus.CANCELLED);
    }

    // ---- helpers -----------------------------------------------------------

    public Path outputRoot(Session s) {
        return paths.sessions().resolve(String.valueOf(s.getId())).toAbsolutePath().normalize();
    }

    private void ensureOutputRoot(Session s) {
        Path root = outputRoot(s);
        try {
            Files.createDirectories(root);
        } catch (IOException e) {
            throw new RuntimeException("cannot create session output dir: " + e.getMessage(), e);
        }
        s.setOutputRoot(root.toString());
        repo.save(s);
    }

    private String resolveName(String requested, String skill, String dataset,
                                Integer version, Instant when) {
        if (requested != null && !requested.isBlank()) return requested.trim();
        String ts = NAME_TS.format(LocalDateTime.now(ZoneId.systemDefault()).atZone(ZoneId.systemDefault()));
        return String.format("%s · %s v%s · %s", skill, dataset, version, ts);
    }

    private static String truncate(String s, int max) {
        if (s == null) return null;
        return s.length() <= max ? s : s.substring(0, max) + "…";
    }
}
