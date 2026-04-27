package com.noads.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

import java.time.Instant;

/**
 * Uploaded data file. business-layer §3.3.
 *
 * Versioned per `(project_id, logical_name)` so a re-uploaded "sales.csv"
 * becomes v2 instead of overwriting v1. Old sessions retain their reference
 * to the original version. content_hash is recorded but not yet used for
 * dedup (MVP simplification per §9.1).
 */
@Entity
@Table(
        name = "datasets",
        uniqueConstraints = {
                @UniqueConstraint(
                        name = "uk_dataset_project_name_version",
                        columnNames = {"project_id", "logical_name", "version"}
                )
        },
        indexes = {
                @Index(name = "idx_dataset_project_uploaded", columnList = "project_id, uploaded_at DESC")
        }
)
public class Dataset {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "project_id", nullable = false)
    private Long projectId;

    @Column(name = "logical_name", nullable = false, length = 255)
    private String logicalName;

    @Column(nullable = false)
    private Integer version;

    /** Storage path relative to noads.storage.root, forward-slash separated. */
    @Column(name = "storage_path", nullable = false, length = 512)
    private String storagePath;

    @Column(name = "size_bytes", nullable = false)
    private Long sizeBytes;

    @Column(name = "row_count")
    private Integer rowCount;

    @Column(name = "column_count")
    private Integer columnCount;

    /** Serialized JSON: [{name, dtype, sample}, ...]. SQLite has no JSON type so plain TEXT. */
    @Column(name = "columns_preview", columnDefinition = "TEXT")
    private String columnsPreview;

    @Column(name = "content_hash", length = 64)
    private String contentHash;

    @Column(name = "uploaded_at", nullable = false)
    private Instant uploadedAt = Instant.now();

    @Column(name = "uploaded_by", nullable = false)
    private Long uploadedBy;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Long getProjectId() { return projectId; }
    public void setProjectId(Long projectId) { this.projectId = projectId; }
    public String getLogicalName() { return logicalName; }
    public void setLogicalName(String logicalName) { this.logicalName = logicalName; }
    public Integer getVersion() { return version; }
    public void setVersion(Integer version) { this.version = version; }
    public String getStoragePath() { return storagePath; }
    public void setStoragePath(String storagePath) { this.storagePath = storagePath; }
    public Long getSizeBytes() { return sizeBytes; }
    public void setSizeBytes(Long sizeBytes) { this.sizeBytes = sizeBytes; }
    public Integer getRowCount() { return rowCount; }
    public void setRowCount(Integer rowCount) { this.rowCount = rowCount; }
    public Integer getColumnCount() { return columnCount; }
    public void setColumnCount(Integer columnCount) { this.columnCount = columnCount; }
    public String getColumnsPreview() { return columnsPreview; }
    public void setColumnsPreview(String columnsPreview) { this.columnsPreview = columnsPreview; }
    public String getContentHash() { return contentHash; }
    public void setContentHash(String contentHash) { this.contentHash = contentHash; }
    public Instant getUploadedAt() { return uploadedAt; }
    public void setUploadedAt(Instant uploadedAt) { this.uploadedAt = uploadedAt; }
    public Long getUploadedBy() { return uploadedBy; }
    public void setUploadedBy(Long uploadedBy) { this.uploadedBy = uploadedBy; }
}
