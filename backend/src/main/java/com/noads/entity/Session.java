package com.noads.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;

import java.time.Instant;

/**
 * One execution of a skill. business-layer §3.4.
 *
 * Session is the immutable record of a run — once it transitions out of
 * RUNNING/WAITING_HIL nothing rewrites its skill_args or dataset binding.
 * Re-running with different parameters produces a new Session linked back
 * via parent_session_id.
 */
@Entity
@Table(
        name = "sessions",
        indexes = {
                @Index(name = "idx_session_project_created", columnList = "project_id, created_at DESC"),
                @Index(name = "idx_session_status", columnList = "status")
        }
)
public class Session {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "project_id", nullable = false)
    private Long projectId;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Column(nullable = false, length = 128)
    private String name;

    @Column(name = "skill_name", nullable = false, length = 64)
    private String skillName;

    /** JSON-encoded args object (e.g. {"analysis_type":"exploratory"}). SQLite has no JSON type; TEXT it is. */
    @Column(name = "skill_args", columnDefinition = "TEXT")
    private String skillArgs;

    @Column(name = "dataset_id", nullable = false)
    private Long datasetId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private SessionStatus status = SessionStatus.CREATED;

    @Column(name = "started_at")
    private Instant startedAt;

    @Column(name = "completed_at")
    private Instant completedAt;

    @Column(name = "error_message", columnDefinition = "TEXT")
    private String errorMessage;

    /** Python's UUID for the running task; lets SSE reconnect target the same run. */
    @Column(name = "python_run_id", length = 64)
    private String pythonRunId;

    @Column(name = "parent_session_id")
    private Long parentSessionId;

    /** Free-form user labels; serialized JSON array. Reserved for post-MVP. */
    @Column(columnDefinition = "TEXT")
    private String tags;

    /** Cached final summary string from Python (truncated). */
    @Column(name = "last_summary", columnDefinition = "TEXT")
    private String lastSummary;

    /** Output directory absolute path Python writes into for this session. */
    @Column(name = "output_root", length = 512)
    private String outputRoot;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt = Instant.now();

    @Column(name = "deleted_at")
    private Instant deletedAt;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Long getProjectId() { return projectId; }
    public void setProjectId(Long projectId) { this.projectId = projectId; }
    public Long getUserId() { return userId; }
    public void setUserId(Long userId) { this.userId = userId; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getSkillName() { return skillName; }
    public void setSkillName(String skillName) { this.skillName = skillName; }
    public String getSkillArgs() { return skillArgs; }
    public void setSkillArgs(String skillArgs) { this.skillArgs = skillArgs; }
    public Long getDatasetId() { return datasetId; }
    public void setDatasetId(Long datasetId) { this.datasetId = datasetId; }
    public SessionStatus getStatus() { return status; }
    public void setStatus(SessionStatus status) { this.status = status; }
    public Instant getStartedAt() { return startedAt; }
    public void setStartedAt(Instant startedAt) { this.startedAt = startedAt; }
    public Instant getCompletedAt() { return completedAt; }
    public void setCompletedAt(Instant completedAt) { this.completedAt = completedAt; }
    public String getErrorMessage() { return errorMessage; }
    public void setErrorMessage(String errorMessage) { this.errorMessage = errorMessage; }
    public String getPythonRunId() { return pythonRunId; }
    public void setPythonRunId(String pythonRunId) { this.pythonRunId = pythonRunId; }
    public Long getParentSessionId() { return parentSessionId; }
    public void setParentSessionId(Long parentSessionId) { this.parentSessionId = parentSessionId; }
    public String getTags() { return tags; }
    public void setTags(String tags) { this.tags = tags; }
    public String getLastSummary() { return lastSummary; }
    public void setLastSummary(String lastSummary) { this.lastSummary = lastSummary; }
    public String getOutputRoot() { return outputRoot; }
    public void setOutputRoot(String outputRoot) { this.outputRoot = outputRoot; }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
    public Instant getDeletedAt() { return deletedAt; }
    public void setDeletedAt(Instant deletedAt) { this.deletedAt = deletedAt; }
}
