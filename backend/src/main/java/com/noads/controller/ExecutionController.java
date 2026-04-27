package com.noads.controller;

import com.noads.dto.SessionDtos.HilAnswerRequest;
import com.noads.security.SecurityUtils;
import com.noads.service.ExecutionService;
import jakarta.validation.Valid;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import reactor.core.publisher.Flux;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Run lifecycle endpoints. business-layer §5.2 "执行与流式事件" + HIL.
 *
 *   POST  /api/v1/sessions/{sid}/run           — kick off execution (non-blocking)
 *   GET   /api/v1/sessions/{sid}/events        — SSE stream of events
 *   POST  /api/v1/sessions/{sid}/hil/{hid}     — answer a HIL checkpoint
 *   POST  /api/v1/sessions/{sid}/cancel        — request cancellation
 *
 * /run starts the run and returns immediately with the python_run_id so the
 * frontend can begin a separate SSE subscription. This split avoids holding
 * an HTTP request open across the (potentially minutes-long) skill execution.
 */
@RestController
@RequestMapping("/api/v1/sessions/{sid}")
public class ExecutionController {

    private final ExecutionService execution;

    public ExecutionController(ExecutionService execution) {
        this.execution = execution;
    }

    @PostMapping("/run")
    public Map<String, Object> run(@PathVariable Long sid) {
        String runId = execution.startRun(sid, SecurityUtils.currentUserId());
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("session_id", sid);
        body.put("run_id", runId);
        body.put("events_url", "/api/v1/sessions/" + sid + "/events");
        return body;
    }

    @GetMapping(value = "/events", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public Flux<String> events(@PathVariable Long sid) {
        // Spring MVC frames each emitted String as a single SSE `data:` event
        // when the produces is text/event-stream — we just emit the raw JSON
        // payload Python sent us.
        SecurityUtils.currentUserId();
        return execution.liveEvents(sid);
    }

    @PostMapping("/hil/{hid}")
    public ResponseEntity<Void> answerHil(
            @PathVariable Long sid,
            @PathVariable Long hid,
            @Valid @RequestBody HilAnswerRequest body
    ) {
        execution.answerHil(sid, SecurityUtils.currentUserId(), hid, body.answer());
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/cancel")
    public ResponseEntity<Void> cancel(@PathVariable Long sid) {
        execution.cancel(sid, SecurityUtils.currentUserId());
        return ResponseEntity.noContent().build();
    }
}
