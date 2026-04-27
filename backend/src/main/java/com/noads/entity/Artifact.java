package com.noads.entity;

import jakarta.persistence.*;

import java.time.Instant;

/**
 * One file produced by a Session. business-layer §3.5.
 *
 * Kind is derived from path on insert: REPORT for .md under reports/ or
 * containing 'report' in the filename, CHART for image files, CODE for .py,
 * DATA for .csv/.json, LOG otherwise.
 */
@Entity
@Table(
        name = "artifacts",
        indexes = {
                @Index(name = "idx_artifact_session_kind", columnList = "session_id, kind")
        }
)
public class Artifact {

    public enum Kind { REPORT, CHART, CODE, DATA, LOG }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "session_id", nullable = false)
    private Long sessionId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private Kind kind;

    /** Path relative to session.output_root, forward-slash separated. */
    @Column(name = "logical_path", nullable = false, length = 512)
    private String logicalPath;

    @Column(name = "mime_type", length = 64)
    private String mimeType;

    @Column(name = "size_bytes")
    private Long sizeBytes;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt = Instant.now();

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Long getSessionId() { return sessionId; }
    public void setSessionId(Long sessionId) { this.sessionId = sessionId; }
    public Kind getKind() { return kind; }
    public void setKind(Kind kind) { this.kind = kind; }
    public String getLogicalPath() { return logicalPath; }
    public void setLogicalPath(String logicalPath) { this.logicalPath = logicalPath; }
    public String getMimeType() { return mimeType; }
    public void setMimeType(String mimeType) { this.mimeType = mimeType; }
    public Long getSizeBytes() { return sizeBytes; }
    public void setSizeBytes(Long sizeBytes) { this.sizeBytes = sizeBytes; }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }

    /** Heuristic kind from a relative path. Used during file_write event handling. */
    public static Kind kindFromPath(String path) {
        String lower = path == null ? "" : path.toLowerCase();
        if (lower.endsWith(".png") || lower.endsWith(".jpg") || lower.endsWith(".jpeg")
                || lower.endsWith(".svg") || lower.endsWith(".gif")) return Kind.CHART;
        if (lower.endsWith(".py") || lower.endsWith(".ipynb")
                || lower.endsWith(".js") || lower.endsWith(".sh")) return Kind.CODE;
        if (lower.endsWith(".md") || lower.endsWith(".txt") || lower.endsWith(".html")) {
            return lower.endsWith(".txt") || lower.contains("/log") ? Kind.LOG : Kind.REPORT;
        }
        if (lower.endsWith(".csv") || lower.endsWith(".json") || lower.endsWith(".parquet"))
            return Kind.DATA;
        return Kind.LOG;
    }
}
