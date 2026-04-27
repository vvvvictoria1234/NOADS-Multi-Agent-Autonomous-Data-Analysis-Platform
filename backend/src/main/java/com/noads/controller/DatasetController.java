package com.noads.controller;

import com.noads.dto.DatasetDtos.DatasetResponse;
import com.noads.entity.Dataset;
import com.noads.security.SecurityUtils;
import com.noads.service.DatasetService;
import org.springframework.core.io.PathResource;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.List;

/**
 * Dataset endpoints. business-layer §5.2 "数据集管理".
 *
 *   POST   /api/v1/projects/{pid}/datasets           upload (multipart)
 *   GET    /api/v1/projects/{pid}/datasets           list versions for a project
 *   GET    /api/v1/datasets/{did}                    detail (incl. schema)
 *   GET    /api/v1/datasets/{did}/content            download original
 */
@RestController
public class DatasetController {

    private final DatasetService service;

    public DatasetController(DatasetService service) {
        this.service = service;
    }

    @PostMapping(
            value = "/api/v1/projects/{pid}/datasets",
            consumes = MediaType.MULTIPART_FORM_DATA_VALUE
    )
    public DatasetResponse upload(@PathVariable Long pid, @RequestPart("file") MultipartFile file) {
        return service.upload(pid, SecurityUtils.currentUserId(), file);
    }

    @GetMapping("/api/v1/projects/{pid}/datasets")
    public List<DatasetResponse> list(@PathVariable Long pid) {
        return service.listForProject(pid, SecurityUtils.currentUserId());
    }

    @GetMapping("/api/v1/datasets/{did}")
    public DatasetResponse get(@PathVariable Long did) {
        return service.get(did, SecurityUtils.currentUserId());
    }

    @GetMapping("/api/v1/datasets/{did}/content")
    public ResponseEntity<Resource> download(@PathVariable Long did) {
        Long uid = SecurityUtils.currentUserId();
        Path p = service.resolveExistingFile(did, uid);
        Dataset d = service.requireOwned(did, uid);

        // Build a download filename that survives non-ASCII names. RFC 5987
        // filename* gets the URL-encoded UTF-8; plain `filename=` is a fallback.
        String name = d.getLogicalName();
        String encoded = URLEncoder.encode(name, StandardCharsets.UTF_8).replace("+", "%20");
        String disposition = "attachment; filename=\"" + name.replace("\"", "_") + "\"; "
                + "filename*=UTF-8''" + encoded;

        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, disposition)
                .contentType(MediaType.APPLICATION_OCTET_STREAM)
                .contentLength(d.getSizeBytes() == null ? -1 : d.getSizeBytes())
                .body(new PathResource(p));
    }
}
