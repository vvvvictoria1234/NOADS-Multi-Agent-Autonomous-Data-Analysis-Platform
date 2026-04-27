package com.noads.controller;

import com.noads.dto.ProjectDtos.CreateProjectRequest;
import com.noads.dto.ProjectDtos.ProjectResponse;
import com.noads.dto.ProjectDtos.UpdateProjectRequest;
import com.noads.security.SecurityUtils;
import com.noads.service.ProjectService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * Project CRUD endpoints. business-layer §5.2 "项目管理".
 */
@RestController
@RequestMapping("/api/v1/projects")
public class ProjectController {

    private final ProjectService service;

    public ProjectController(ProjectService service) {
        this.service = service;
    }

    @PostMapping
    public ProjectResponse create(@Valid @RequestBody CreateProjectRequest body) {
        return service.create(SecurityUtils.currentUserId(), body);
    }

    @GetMapping
    public List<ProjectResponse> list() {
        return service.list(SecurityUtils.currentUserId());
    }

    @GetMapping("/{pid}")
    public ProjectResponse get(@PathVariable Long pid) {
        return service.get(pid, SecurityUtils.currentUserId());
    }

    @PatchMapping("/{pid}")
    public ProjectResponse update(@PathVariable Long pid, @Valid @RequestBody UpdateProjectRequest body) {
        return service.update(pid, SecurityUtils.currentUserId(), body);
    }

    @DeleteMapping("/{pid}")
    public ResponseEntity<Void> delete(@PathVariable Long pid) {
        service.softDelete(pid, SecurityUtils.currentUserId());
        return ResponseEntity.noContent().build();
    }
}
