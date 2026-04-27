package com.noads.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.noads.config.NoadsProperties;
import com.noads.config.StorageConfig.StoragePaths;
import com.noads.dto.DatasetDtos.DatasetResponse;
import com.noads.entity.Dataset;
import com.noads.entity.Project;
import com.noads.exception.BadRequestException;
import com.noads.exception.NotFoundException;
import com.noads.repository.DatasetRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.security.DigestInputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * Dataset upload + version assignment + schema probe.
 *
 * Storage layout (business-layer §7.3):
 *   {storage.root}/datasets/{project_id}/{dataset_id}/{logical_name}
 * dataset_id is the row PK assigned post-INSERT, so we do a two-phase write:
 *   1. Save the row with a placeholder storage_path.
 *   2. Stream the upload to disk under the now-known dataset_id.
 *   3. Update storage_path + size + content_hash, then call probe.
 * That keeps storage and DB in sync — if either step fails we roll back.
 */
@Service
public class DatasetService {

    private static final Logger log = LoggerFactory.getLogger(DatasetService.class);
    private static final ObjectMapper JSON = new ObjectMapper();
    private static final Pattern SAFE_NAME = Pattern.compile("[^A-Za-z0-9._\\-\\u4e00-\\u9fa5]+");

    private final DatasetRepository repo;
    private final ProjectService projects;
    private final PythonClient python;
    private final StoragePaths paths;
    private final NoadsProperties props;

    public DatasetService(
            DatasetRepository repo,
            ProjectService projects,
            PythonClient python,
            StoragePaths paths,
            NoadsProperties props
    ) {
        this.repo = repo;
        this.projects = projects;
        this.python = python;
        this.paths = paths;
        this.props = props;
    }

    public List<DatasetResponse> listForProject(Long projectId, Long userId) {
        projects.requireOwned(projectId, userId);
        return repo.findByProjectIdOrderByUploadedAtDesc(projectId)
                .stream()
                .map(d -> DatasetResponse.of(d, null))
                .toList();
    }

    public Dataset requireOwned(Long datasetId, Long userId) {
        Dataset d = repo.findById(datasetId).orElseThrow(
                () -> new NotFoundException("dataset " + datasetId + " not found")
        );
        // Ownership flows through the project; the requireOwned() call also
        // soft-delete-checks the parent project.
        projects.requireOwned(d.getProjectId(), userId);
        return d;
    }

    public DatasetResponse get(Long datasetId, Long userId) {
        return DatasetResponse.of(requireOwned(datasetId, userId), null);
    }

    /** Resolve the dataset's absolute path on disk (used by ExecutionService). */
    public Path absolutePath(Dataset d) {
        return paths.root().resolve(d.getStoragePath()).toAbsolutePath().normalize();
    }

    @Transactional
    public DatasetResponse upload(Long projectId, Long userId, MultipartFile file) {
        Project project = projects.requireOwned(projectId, userId);

        String original = file.getOriginalFilename();
        if (original == null || original.isBlank()) {
            throw new BadRequestException("upload missing filename");
        }
        String safeName = sanitize(original);
        if (safeName.isBlank()) safeName = "uploaded.csv";

        // Determine the next version. Concurrent uploads of the same name
        // would race here — we accept that risk for the MVP's single-user mode.
        // Multi-user mode should add a unique-key retry loop on save().
        int version = repo.findMaxVersion(projectId, safeName).orElse(0) + 1;

        // Phase 1: insert the row with a placeholder so we can get an id.
        Dataset d = new Dataset();
        d.setProjectId(projectId);
        d.setLogicalName(safeName);
        d.setVersion(version);
        d.setStoragePath("__pending__");  // overwritten in phase 2
        d.setSizeBytes(0L);
        d.setUploadedAt(Instant.now());
        d.setUploadedBy(userId);
        d = repo.save(d);

        // Phase 2: stream-write to {datasets}/{projectId}/{datasetId}/{name}.
        Path dir = paths.datasets().resolve(String.valueOf(projectId)).resolve(String.valueOf(d.getId()));
        Path target = dir.resolve(safeName);
        long size;
        String hash;
        try {
            Files.createDirectories(dir);
            MessageDigest sha = MessageDigest.getInstance("SHA-256");
            try (InputStream in = file.getInputStream();
                 DigestInputStream dis = new DigestInputStream(in, sha)) {
                size = Files.copy(dis, target);
            }
            hash = HexFormat.of().formatHex(sha.digest());
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 missing", e);
        } catch (IOException e) {
            // Roll back the row before re-throwing — JPA @Transactional handles
            // the DB side, but the orphan dir we may have created has to be
            // cleaned manually.
            try { Files.deleteIfExists(target); } catch (IOException ignored) {}
            throw new BadRequestException("upload write failed: " + e.getMessage());
        }

        // Storage path is stored relative-to-root, forward slashes for portability.
        String rel = paths.root().relativize(target).toString().replace('\\', '/');
        d.setStoragePath(rel);
        d.setSizeBytes(size);
        d.setContentHash(hash);

        // Phase 3: ask Python for schema. probe failures shouldn't void the
        // upload — the file exists, we just lack a preview. Log + continue.
        try {
            Map<String, Object> probe = python.probe(target.toAbsolutePath().toString());
            applyProbe(d, probe);
        } catch (Exception e) {
            log.warn("[dataset] probe failed for id={} path={}: {}", d.getId(), rel, e.getMessage());
        }

        d = repo.save(d);
        projects.touch(projectId);
        log.info("[dataset] user={} project={} uploaded id={} {} v{} ({} bytes)",
                userId, projectId, d.getId(), safeName, version, size);
        return DatasetResponse.of(d, null);
    }

    /** Read the dataset back as bytes (download / preview). Caller streams the result. */
    public Path resolveExistingFile(Long datasetId, Long userId) {
        Dataset d = requireOwned(datasetId, userId);
        Path p = absolutePath(d);
        if (!Files.isRegularFile(p)) {
            throw new NotFoundException("dataset file missing on disk: " + d.getStoragePath());
        }
        return p;
    }

    @SuppressWarnings("unchecked")
    private void applyProbe(Dataset d, Map<String, Object> probe) {
        if (probe == null) return;
        Object rc = probe.get("row_count");
        Object cc = probe.get("column_count");
        if (rc instanceof Number n) d.setRowCount(n.intValue());
        if (cc instanceof Number n) d.setColumnCount(n.intValue());
        Object cols = probe.get("columns");
        if (cols instanceof List) {
            try {
                d.setColumnsPreview(JSON.writeValueAsString(cols));
            } catch (Exception e) {
                log.warn("[dataset] failed to serialize columns_preview", e);
            }
        }
    }

    private static String sanitize(String name) {
        // Drop any path component the client sent; we control the directory.
        String base = Paths.get(name).getFileName().toString().trim();
        return SAFE_NAME.matcher(base).replaceAll("_");
    }
}
