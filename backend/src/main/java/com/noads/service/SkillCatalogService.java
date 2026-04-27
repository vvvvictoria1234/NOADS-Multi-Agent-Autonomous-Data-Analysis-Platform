package com.noads.service;

import com.noads.exception.NotFoundException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.reactive.function.client.WebClient;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Proxy + lightweight cache over Python's /api/v1/skills and /api/v1/agents.
 *
 * Skill / Agent metadata is static — Python loads it from the filesystem at
 * startup. Spring Boot caches the list for 60s so the Dashboard's repeated
 * calls don't hit Python every time. Stale-while-revalidate keeps the UI
 * responsive even if Python is briefly unreachable.
 */
@Service
public class SkillCatalogService {

    private static final Logger log = LoggerFactory.getLogger(SkillCatalogService.class);
    private static final Duration TTL = Duration.ofSeconds(60);

    private final WebClient client;
    private final AtomicReference<CachedList<Map<String, Object>>> skillsCache = new AtomicReference<>();
    private final AtomicReference<CachedList<Map<String, Object>>> agentsCache = new AtomicReference<>();

    public SkillCatalogService(WebClient pythonWebClient) {
        this.client = pythonWebClient;
    }

    public List<Map<String, Object>> listSkills() {
        return resolve(skillsCache, "/api/v1/skills", "skills");
    }

    public Map<String, Object> getSkill(String name) {
        return listSkills().stream()
                .filter(m -> name.equals(m.get("name")))
                .findFirst()
                .orElseThrow(() -> new NotFoundException("skill '" + name + "' not found"));
    }

    public List<Map<String, Object>> listAgents() {
        return resolve(agentsCache, "/api/v1/agents", "agents");
    }

    @SuppressWarnings("unchecked")
    private List<Map<String, Object>> resolve(
            AtomicReference<CachedList<Map<String, Object>>> ref,
            String path,
            String listKey
    ) {
        CachedList<Map<String, Object>> existing = ref.get();
        if (existing != null && !existing.isExpired()) return existing.value;
        try {
            Map<String, Object> resp = client.get()
                    .uri(path)
                    .retrieve()
                    .bodyToMono(Map.class)
                    .timeout(Duration.ofSeconds(5))
                    .block();
            if (resp == null) throw new IllegalStateException("null response from " + path);
            Object items = resp.get(listKey);
            if (!(items instanceof List)) {
                throw new IllegalStateException("missing '" + listKey + "' in " + path);
            }
            List<Map<String, Object>> typed = (List<Map<String, Object>>) items;
            ref.set(new CachedList<>(typed, Instant.now().plus(TTL)));
            return typed;
        } catch (Exception e) {
            log.warn("[skill-catalog] {} fetch failed; falling back to last-known", path, e);
            if (existing != null) return existing.value;
            throw new IllegalStateException("python catalog unreachable: " + e.getMessage(), e);
        }
    }

    private record CachedList<T>(List<T> value, Instant expiresAt) {
        boolean isExpired() { return Instant.now().isAfter(expiresAt); }
    }
}
