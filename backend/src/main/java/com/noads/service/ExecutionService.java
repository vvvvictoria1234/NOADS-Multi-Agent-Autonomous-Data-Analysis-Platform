package com.noads.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.noads.entity.Dataset;
import com.noads.entity.HilRequest;
import com.noads.entity.Session;
import com.noads.entity.SessionStatus;
import com.noads.exception.ConflictException;
import com.noads.exception.NotFoundException;
import com.noads.repository.HilRequestRepository;
import com.noads.repository.SessionRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.MediaType;
import org.springframework.http.codec.ServerSentEvent;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Sinks;

import java.nio.file.Path;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Drives Session execution by talking to Python's /internal/run.
 *
 * Three responsibilities:
 *   1. Mint a `python_run_id`, transition Session to QUEUED/RUNNING, hand the
 *      absolute paths Python needs to chdir into the right output tree.
 *   2. Subscribe to the SSE flux Python streams back; tee each event so that
 *      Spring Boot can:
 *        - update Session status on run_end / run_error / cancel_requested
 *        - persist Artifact rows on file_write events
 *        - persist HilRequest rows on hil_request events
 *        - re-broadcast the same flux to the frontend SSE consumer
 *   3. Forward HIL answers + cancel requests to /internal/runs/{rid}/...
 */
@Service
public class ExecutionService {

    private static final Logger log = LoggerFactory.getLogger(ExecutionService.class);
    private static final ObjectMapper JSON = new ObjectMapper();
    private static final ParameterizedTypeReference<ServerSentEvent<String>> SSE_TYPE =
            new ParameterizedTypeReference<>() {};

    private final WebClient pythonClient;
    private final SessionService sessions;
    private final SessionRepository sessionRepo;
    private final ArtifactService artifacts;
    private final DatasetService datasets;
    private final HilRequestRepository hilRepo;

    /**
     * Per-run fan-out. The Python SSE flux has a single subscriber (us); a
     * Sink lets us re-broadcast to whichever HTTP client is currently
     * consuming /sessions/{sid}/events. SSE clients can disconnect and
     * reconnect — they just rejoin the live tail.
     */
    private final Map<Long, Sinks.Many<String>> liveSinks = new ConcurrentHashMap<>();
    private final Map<Long, String> sessionToRunId = new ConcurrentHashMap<>();

    public ExecutionService(
            WebClient pythonWebClient,
            SessionService sessions,
            SessionRepository sessionRepo,
            ArtifactService artifacts,
            DatasetService datasets,
            HilRequestRepository hilRepo
    ) {
        this.pythonClient = pythonWebClient;
        this.sessions = sessions;
        this.sessionRepo = sessionRepo;
        this.artifacts = artifacts;
        this.datasets = datasets;
        this.hilRepo = hilRepo;
    }

    /**
     * Begin executing a Session. Returns the run_id Spring Boot generated;
     * the actual SSE flux lives in `events(sessionId)`.
     */
    @Transactional
    public String startRun(Long sessionId, Long userId) {
        Session s = sessions.requireOwned(sessionId, userId);
        if (s.getStatus().isActive()) {
            throw new ConflictException("session already " + s.getStatus());
        }
        Dataset dataset = datasets.requireOwned(s.getDatasetId(), userId);
        Path datasetAbs = datasets.absolutePath(dataset);
        Path outputRoot = sessions.outputRoot(s);

        String runId = UUID.randomUUID().toString().replace("-", "");
        sessions.markQueued(sessionId, runId);
        sessionToRunId.put(sessionId, runId);

        Sinks.Many<String> sink = Sinks.many().multicast().onBackpressureBuffer();
        liveSinks.put(sessionId, sink);

        // Compose the request body Python wants. skill_args may be the raw map
        // we stored on creation; if absent, we send an empty object.
        Map<String, Object> body = Map.of(
                "run_id", runId,
                "skill_name", s.getSkillName(),
                "skill_args", parseArgs(s.getSkillArgs()),
                "data_path", datasetAbs.toString(),
                "output_root", outputRoot.toString()
        );

        // Subscribe asynchronously. The frontend SSE flux reads from `sink`,
        // not from the Python flux directly, so client (dis)connects don't
        // break the upstream subscription.
        pythonClient.post()
                .uri("/internal/run")
                .contentType(MediaType.APPLICATION_JSON)
                .accept(MediaType.TEXT_EVENT_STREAM)
                .bodyValue(body)
                .retrieve()
                .bodyToFlux(SSE_TYPE)
                .doOnSubscribe(sub -> sessions.setStatus(sessionId, SessionStatus.RUNNING))
                .doOnNext(evt -> handleEvent(sessionId, runId, evt, sink))
                .doOnError(err -> {
                    log.warn("[exec] session={} python stream error: {}", sessionId, err.toString());
                    sessions.recordError(sessionId, "python stream: " + err.getMessage());
                    sink.tryEmitNext(serializeEvent(Map.of(
                            "type", "run_error",
                            "kind", "transport",
                            "error", err.toString()
                    )));
                    sink.tryEmitComplete();
                })
                .doOnComplete(() -> {
                    sink.tryEmitComplete();
                    teardown(sessionId);
                })
                .subscribe();

        log.info("[exec] session={} started run_id={}", sessionId, runId);
        return runId;
    }

    /** Reactive flux a controller can wrap into ResponseEntity<Flux<String>>. */
    public Flux<String> liveEvents(Long sessionId) {
        Sinks.Many<String> sink = liveSinks.get(sessionId);
        if (sink == null) {
            // Session isn't live; the controller may decide to 404 or replay
            // a synthesized "session_complete" so the frontend redirects.
            return Flux.empty();
        }
        return sink.asFlux();
    }

    @Transactional
    public void answerHil(Long sessionId, Long userId, Long hilId, String answer) {
        Session s = sessions.requireOwned(sessionId, userId);
        HilRequest hil = hilRepo.findById(hilId).orElseThrow(
                () -> new NotFoundException("hil request " + hilId + " not found")
        );
        if (!hil.getSessionId().equals(sessionId)) {
            throw new ConflictException("hil " + hilId + " does not belong to session " + sessionId);
        }
        if (hil.getStatus() != HilRequest.Status.PENDING) {
            throw new ConflictException("hil " + hilId + " already " + hil.getStatus());
        }
        String runId = sessionToRunId.get(sessionId);
        if (runId == null) {
            throw new ConflictException("session has no active run to resume");
        }

        // Forward to Python first. If Python rejects (404 stale run), bail
        // out before flipping the local state.
        try {
            pythonClient.post()
                    .uri("/internal/runs/{rid}/resume", runId)
                    .contentType(MediaType.APPLICATION_JSON)
                    .bodyValue(Map.of(
                            "checkpoint_no", hil.getCheckpointNo(),
                            "answer", answer
                    ))
                    .retrieve()
                    .toBodilessEntity()
                    .block();
        } catch (Exception e) {
            throw new ConflictException("python rejected resume: " + e.getMessage());
        }

        hil.setStatus(HilRequest.Status.ANSWERED);
        hil.setAnswer(answer);
        hil.setAnsweredAt(java.time.Instant.now());
        hilRepo.save(hil);
        sessions.setStatus(sessionId, SessionStatus.RUNNING);
        log.info("[exec] session={} hil={} answered", sessionId, hilId);
    }

    @Transactional
    public void cancel(Long sessionId, Long userId) {
        Session s = sessions.requireOwned(sessionId, userId);
        if (!s.getStatus().isActive()) {
            // Idempotent — non-active sessions are a no-op.
            return;
        }
        String runId = sessionToRunId.get(sessionId);
        if (runId != null) {
            try {
                pythonClient.post()
                        .uri("/internal/runs/{rid}/cancel", runId)
                        .retrieve()
                        .toBodilessEntity()
                        .block();
            } catch (Exception e) {
                log.warn("[exec] cancel forward failed for session={}: {}", sessionId, e.getMessage());
                // Don't bail — the user wants the session marked cancelled
                // even if Python is unresponsive; the next run_end / error
                // will surface eventually.
            }
        }
        sessions.recordCancelled(sessionId);
    }

    // ---- private: SSE event handling --------------------------------------

    @SuppressWarnings("unchecked")
    private void handleEvent(Long sessionId, String runId, ServerSentEvent<String> evt, Sinks.Many<String> sink) {
        String data = evt.data();
        if (data == null) return;
        Map<String, Object> body;
        try {
            body = JSON.readValue(data, Map.class);
        } catch (Exception e) {
            log.debug("[exec] non-JSON SSE frame; passing through: {}", data);
            sink.tryEmitNext(data);
            return;
        }

        // Always tee to the frontend sink first so latency is bounded by the
        // network, not by our DB writes.
        sink.tryEmitNext(data);

        String type = String.valueOf(body.getOrDefault("type", "?"));
        try {
            switch (type) {
                case "file_write" -> {
                    Object pathObj = body.get("path");
                    if (pathObj instanceof String p && !p.isBlank()) {
                        artifacts.recordWrite(sessionId, p);
                    }
                }
                case "hil_request" -> persistHil(sessionId, body);
                case "run_end" -> {
                    Object summary = body.get("summary");
                    sessions.recordSummary(sessionId,
                            summary == null ? "" : String.valueOf(summary));
                    teardown(sessionId);
                }
                case "run_error" -> {
                    Object err = body.get("error");
                    sessions.recordError(sessionId,
                            err == null ? "unspecified python error" : String.valueOf(err));
                    teardown(sessionId);
                }
                default -> { /* informational; nothing to persist */ }
            }
        } catch (Exception e) {
            log.warn("[exec] event handler crashed for type={} session={}", type, sessionId, e);
        }
    }

    private void persistHil(Long sessionId, Map<String, Object> body) {
        Object cn = body.getOrDefault("checkpoint", body.get("step"));
        if (!(cn instanceof Number n)) return;
        int checkpoint = n.intValue();
        var existing = hilRepo.findBySessionIdAndCheckpointNo(sessionId, checkpoint);
        if (existing.isPresent()) return;  // idempotent on retransmit
        HilRequest h = new HilRequest();
        h.setSessionId(sessionId);
        h.setCheckpointNo(checkpoint);
        h.setPrompt(String.valueOf(body.getOrDefault("prompt", "")));
        try {
            h.setContextJson(JSON.writeValueAsString(body));
        } catch (Exception e) {
            h.setContextJson(null);
        }
        hilRepo.save(h);
        sessions.setStatus(sessionId, SessionStatus.WAITING_HIL);
    }

    private void teardown(Long sessionId) {
        sessionToRunId.remove(sessionId);
        Sinks.Many<String> sink = liveSinks.remove(sessionId);
        if (sink != null) sink.tryEmitComplete();
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> parseArgs(String json) {
        if (json == null || json.isBlank()) return Map.of();
        try {
            Object o = JSON.readValue(json, Object.class);
            return o instanceof Map ? (Map<String, Object>) o : Map.of();
        } catch (Exception e) {
            return Map.of();
        }
    }

    private String serializeEvent(Map<String, Object> evt) {
        try {
            return JSON.writeValueAsString(evt);
        } catch (Exception e) {
            return "{\"type\":\"run_error\",\"error\":\"json-serialize-failed\"}";
        }
    }
}
