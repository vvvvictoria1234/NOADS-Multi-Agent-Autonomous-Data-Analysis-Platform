package com.noads.controller;

import com.noads.dto.SessionDtos.ArtifactSummary;
import com.noads.entity.Artifact;
import com.noads.entity.Session;
import com.noads.exception.NotFoundException;
import com.noads.security.SecurityUtils;
import com.noads.service.ArtifactService;
import com.noads.service.ProjectService;
import com.noads.service.SessionService;
import org.springframework.core.io.PathResource;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.io.IOException;
import java.io.OutputStream;
import java.net.URLConnection;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * Artifact list / download endpoints + Session bundle ZIP.
 *
 *   GET  /api/v1/sessions/{sid}/artifacts             list
 *   GET  /api/v1/artifacts/{aid}                       metadata
 *   GET  /api/v1/artifacts/{aid}/content               file stream (preview/download)
 *   GET  /api/v1/sessions/{sid}/bundle                 ZIP all session artifacts
 *   GET  /api/v1/projects/{pid}/artifacts              project-level cross-session list
 */
@RestController
public class ArtifactController {

    private final ArtifactService artifacts;
    private final SessionService sessions;
    private final ProjectService projects;

    public ArtifactController(
            ArtifactService artifacts,
            SessionService sessions,
            ProjectService projects
    ) {
        this.artifacts = artifacts;
        this.sessions = sessions;
        this.projects = projects;
    }

    @GetMapping("/api/v1/sessions/{sid}/artifacts")
    public List<ArtifactSummary> list(@PathVariable Long sid) {
        sessions.requireOwned(sid, SecurityUtils.currentUserId());
        return artifacts.listForSession(sid).stream().map(ArtifactSummary::of).toList();
    }

    @GetMapping("/api/v1/projects/{pid}/artifacts")
    public List<ArtifactSummary> listForProject(@PathVariable Long pid) {
        projects.requireOwned(pid, SecurityUtils.currentUserId());
        return artifacts.listForProject(pid).stream().map(ArtifactSummary::of).toList();
    }

    @GetMapping("/api/v1/artifacts/{aid}")
    public ArtifactSummary get(@PathVariable Long aid) {
        Artifact a = artifacts.get(aid);
        // Ownership is implicit through the Session; require it.
        sessions.requireOwned(a.getSessionId(), SecurityUtils.currentUserId());
        return ArtifactSummary.of(a);
    }

    @GetMapping("/api/v1/artifacts/{aid}/content")
    public ResponseEntity<Resource> content(@PathVariable Long aid) {
        Artifact a = artifacts.get(aid);
        sessions.requireOwned(a.getSessionId(), SecurityUtils.currentUserId());
        Path file = artifacts.resolveAbsolute(a);

        // Inline preview-friendly mime types use Content-Disposition: inline
        // so the browser renders directly. Everything else downloads.
        String mime = a.getMimeType();
        if (mime == null) {
            mime = URLConnection.guessContentTypeFromName(file.getFileName().toString());
            if (mime == null) mime = MediaType.APPLICATION_OCTET_STREAM_VALUE;
        }
        String name = file.getFileName().toString();
        String encoded = URLEncoder.encode(name, StandardCharsets.UTF_8).replace("+", "%20");
        String disposition = "inline; filename=\"" + name.replace("\"", "_") + "\"; "
                + "filename*=UTF-8''" + encoded;

        long size;
        try { size = Files.size(file); } catch (IOException e) { size = -1; }

        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, disposition)
                .contentType(MediaType.parseMediaType(mime))
                .contentLength(size)
                .body(new PathResource(file));
    }

    /**
     * Streaming ZIP of the session's output tree. For typical /do-all runs
     * (under 30 files) this is fine; for huge sessions it stays low-memory
     * because the response is written incrementally.
     */
    @GetMapping(value = "/api/v1/sessions/{sid}/bundle")
    public org.springframework.web.servlet.mvc.method.annotation.StreamingResponseBody bundleZip(
            @PathVariable Long sid,
            jakarta.servlet.http.HttpServletResponse response
    ) {
        Session s = sessions.requireOwned(sid, SecurityUtils.currentUserId());
        List<Artifact> all = artifacts.listForSession(sid);
        if (all.isEmpty()) throw new NotFoundException("session has no artifacts to bundle");

        String zipName = ("session-" + sid + ".zip");
        response.setContentType("application/zip");
        response.setHeader(HttpHeaders.CONTENT_DISPOSITION,
                "attachment; filename=\"" + zipName + "\"");

        return out -> {
            try (ZipOutputStream zos = new ZipOutputStream(out)) {
                for (Artifact a : all) {
                    try {
                        Path p = artifacts.resolveAbsolute(a);
                        ZipEntry entry = new ZipEntry(a.getLogicalPath());
                        entry.setSize(Files.size(p));
                        entry.setTime(Files.getLastModifiedTime(p).toMillis());
                        zos.putNextEntry(entry);
                        Files.copy(p, (OutputStream) zos);
                        zos.closeEntry();
                    } catch (NotFoundException e) {
                        // Skip artifacts whose files vanished — log inside the
                        // bundle as a placeholder so callers see the gap.
                        ZipEntry stub = new ZipEntry(a.getLogicalPath() + ".missing.txt");
                        zos.putNextEntry(stub);
                        zos.write(("file missing on disk\n").getBytes(StandardCharsets.UTF_8));
                        zos.closeEntry();
                    }
                }
            }
        };
    }
}
