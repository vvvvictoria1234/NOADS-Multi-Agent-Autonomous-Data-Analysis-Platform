package com.noads.service;

import com.noads.config.NoadsProperties;
import com.noads.exception.BadRequestException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientResponseException;

import java.time.Duration;
import java.util.Map;

/**
 * Thin façade over the Python FastAPI internal endpoints.
 *
 * Centralizing the calls here means timeouts, retries, and error translation
 * happen once. The two methods we expose:
 *
 *   probe(path)   — POST /internal/probe (schema preview for an uploaded file)
 *   run(...)      — used by ExecutionService for /api/v1/sessions/{sid}/run
 *                   (kept on the executor side because it's streaming SSE).
 */
@Service
public class PythonClient {

    private static final Logger log = LoggerFactory.getLogger(PythonClient.class);

    private final WebClient client;
    private final int timeoutSeconds;

    public PythonClient(WebClient pythonWebClient, NoadsProperties props) {
        this.client = pythonWebClient;
        this.timeoutSeconds = props.getPython().getTimeoutSeconds();
    }

    /**
     * Ask Python to read a file at an absolute path and return its schema.
     * Per business-layer §7.3 the Python layer never receives bytes, only paths.
     */
    @SuppressWarnings("unchecked")
    public Map<String, Object> probe(String absolutePath) {
        Map<String, Object> body = Map.of("path", absolutePath, "sample_rows", 5, "head_rows", 20);
        try {
            return client.post()
                    .uri("/internal/probe")
                    .contentType(MediaType.APPLICATION_JSON)
                    .bodyValue(body)
                    .retrieve()
                    .bodyToMono(Map.class)
                    .timeout(Duration.ofSeconds(timeoutSeconds))
                    .block();
        } catch (WebClientResponseException e) {
            // 4xx from Python is a caller error (bad path, unsupported format).
            // 5xx is engine trouble; rethrow plain so GlobalExceptionHandler can
            // surface a 500.
            String detail = e.getResponseBodyAsString();
            log.warn("[python] probe failed status={} detail={}", e.getStatusCode(), detail);
            if (e.getStatusCode().is4xxClientError()) {
                throw new BadRequestException("python probe rejected: " + detail);
            }
            throw new RuntimeException("python probe error: " + detail, e);
        } catch (Exception e) {
            log.warn("[python] probe call failed", e);
            throw new RuntimeException("python probe unreachable: " + e.getMessage(), e);
        }
    }

    /**
     * Returns true if the Python service answered /health within timeout.
     * Used by ExecutionService to fail fast on /run if the engine is down.
     */
    public boolean isHealthy() {
        try {
            client.get()
                    .uri("/health")
                    .retrieve()
                    .bodyToMono(Map.class)
                    .timeout(Duration.ofSeconds(2))
                    .block();
            return true;
        } catch (Exception e) {
            return false;
        }
    }
}
