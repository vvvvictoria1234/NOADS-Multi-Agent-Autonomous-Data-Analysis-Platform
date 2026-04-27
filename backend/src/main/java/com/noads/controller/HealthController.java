package com.noads.controller;

import com.noads.config.NoadsProperties;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;

import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Liveness + Python-engine reachability probe.
 *
 * The Python side has its own `/health` endpoint already (api.py); this
 * controller does a best-effort GET so a single curl tells you both layers'
 * status. It never fails — Python being down should not 500 our health.
 */
@RestController
@RequestMapping("/api/v1/health")
public class HealthController {

    private final WebClient pythonClient;
    private final NoadsProperties props;

    public HealthController(WebClient pythonWebClient, NoadsProperties props) {
        this.pythonClient = pythonWebClient;
        this.props = props;
    }

    @GetMapping
    public Map<String, Object> health() {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("status", "ok");
        body.put("service", "noads-backend");
        body.put("singleUser", props.getSecurity().isSingleUser());
        body.put("python", probePython());
        return body;
    }

    private Map<String, Object> probePython() {
        Map<String, Object> entry = new LinkedHashMap<>();
        entry.put("baseUrl", props.getPython().getBaseUrl());
        try {
            Map<?, ?> resp = pythonClient.get()
                    .uri("/health")
                    .retrieve()
                    .bodyToMono(Map.class)
                    .timeout(Duration.ofSeconds(2))
                    .onErrorResume(e -> Mono.empty())
                    .block();
            entry.put("reachable", resp != null);
            if (resp != null) entry.put("body", resp);
        } catch (Exception e) {
            entry.put("reachable", false);
            entry.put("error", e.getClass().getSimpleName());
        }
        return entry;
    }
}
