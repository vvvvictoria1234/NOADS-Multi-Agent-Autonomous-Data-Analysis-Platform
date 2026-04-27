package com.noads.controller;

import com.noads.dto.SessionDtos.CloneSessionRequest;
import com.noads.dto.SessionDtos.CreateSessionRequest;
import com.noads.dto.SessionDtos.SessionResponse;
import com.noads.dto.SessionDtos.UpdateSessionRequest;
import com.noads.security.SecurityUtils;
import com.noads.service.SessionService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * Session CRUD endpoints. business-layer §5.2 "会话管理".
 *
 * Run-related endpoints (run / events / hil / cancel) live in
 * ExecutionController so this file stays request/response only.
 */
@RestController
public class SessionController {

    private final SessionService service;

    public SessionController(SessionService service) {
        this.service = service;
    }

    @PostMapping("/api/v1/projects/{pid}/sessions")
    public SessionResponse create(@PathVariable Long pid, @Valid @RequestBody CreateSessionRequest body) {
        return service.create(pid, SecurityUtils.currentUserId(), body);
    }

    @GetMapping("/api/v1/projects/{pid}/sessions")
    public List<SessionResponse> list(@PathVariable Long pid) {
        return service.listForProject(pid, SecurityUtils.currentUserId());
    }

    @GetMapping("/api/v1/sessions/{sid}")
    public SessionResponse get(@PathVariable Long sid) {
        return service.detail(sid, SecurityUtils.currentUserId());
    }

    @PatchMapping("/api/v1/sessions/{sid}")
    public SessionResponse update(@PathVariable Long sid, @Valid @RequestBody UpdateSessionRequest body) {
        return service.update(sid, SecurityUtils.currentUserId(), body);
    }

    @DeleteMapping("/api/v1/sessions/{sid}")
    public ResponseEntity<Void> delete(@PathVariable Long sid) {
        service.softDelete(sid, SecurityUtils.currentUserId());
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/api/v1/sessions/{sid}/clone")
    public SessionResponse clone(@PathVariable Long sid, @RequestBody(required = false) CloneSessionRequest body) {
        return service.clone(sid, SecurityUtils.currentUserId(),
                body == null ? new CloneSessionRequest(null, null) : body);
    }
}
