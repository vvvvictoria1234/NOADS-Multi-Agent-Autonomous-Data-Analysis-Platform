package com.noads.dto;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.noads.entity.Artifact;
import com.noads.entity.HilRequest;
import com.noads.entity.Session;
import com.noads.entity.SessionStatus;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.Instant;
import java.util.List;
import java.util.Map;

public final class SessionDtos {

    private SessionDtos() {}

    private static final Logger log = LoggerFactory.getLogger(SessionDtos.class);
    private static final ObjectMapper JSON = new ObjectMapper();

    public record CreateSessionRequest(
            @NotBlank @Size(max = 64) String skillName,
            @NotNull Long datasetId,
            @Size(max = 128) String name,
            Map<String, Object> args
    ) {}

    public record UpdateSessionRequest(
            @Size(max = 128) String name,
            List<String> tags
    ) {}

    public record CloneSessionRequest(
            Long datasetId,            // optional override
            Map<String, Object> args   // optional override
    ) {}

    public record HilAnswerRequest(@NotBlank @Size(max = 4000) String answer) {}

    public record ArtifactSummary(
            Long id,
            Long sessionId,
            Artifact.Kind kind,
            String logicalPath,
            String mimeType,
            Long sizeBytes,
            Instant createdAt
    ) {
        public static ArtifactSummary of(Artifact a) {
            return new ArtifactSummary(
                    a.getId(), a.getSessionId(), a.getKind(),
                    a.getLogicalPath(), a.getMimeType(), a.getSizeBytes(),
                    a.getCreatedAt()
            );
        }
    }

    public record HilSummary(
            Long id,
            Integer checkpointNo,
            String prompt,
            Map<String, Object> context,
            HilRequest.Status status,
            String answer,
            Instant answeredAt,
            Instant createdAt
    ) {
        public static HilSummary of(HilRequest h) {
            return new HilSummary(
                    h.getId(), h.getCheckpointNo(), h.getPrompt(),
                    decodeJsonMap(h.getContextJson()),
                    h.getStatus(), h.getAnswer(),
                    h.getAnsweredAt(), h.getCreatedAt()
            );
        }
    }

    public record SessionResponse(
            Long id,
            Long projectId,
            Long userId,
            String name,
            String skillName,
            Map<String, Object> args,
            Long datasetId,
            SessionStatus status,
            Instant startedAt,
            Instant completedAt,
            String errorMessage,
            String pythonRunId,
            Long parentSessionId,
            List<String> tags,
            String lastSummary,
            Instant createdAt,
            // Optional rich fields populated by SessionService.detail()
            List<ArtifactSummary> artifacts,
            List<HilSummary> hilRequests
    ) {
        public static SessionResponse of(Session s) {
            return new SessionResponse(
                    s.getId(), s.getProjectId(), s.getUserId(), s.getName(),
                    s.getSkillName(), decodeJsonMap(s.getSkillArgs()),
                    s.getDatasetId(), s.getStatus(),
                    s.getStartedAt(), s.getCompletedAt(),
                    s.getErrorMessage(), s.getPythonRunId(),
                    s.getParentSessionId(),
                    decodeJsonStringList(s.getTags()),
                    s.getLastSummary(), s.getCreatedAt(),
                    null, null
            );
        }

        public SessionResponse withDetail(List<ArtifactSummary> arts, List<HilSummary> hils) {
            return new SessionResponse(
                    id, projectId, userId, name, skillName, args, datasetId,
                    status, startedAt, completedAt, errorMessage, pythonRunId,
                    parentSessionId, tags, lastSummary, createdAt,
                    arts, hils
            );
        }
    }

    @SuppressWarnings("unchecked")
    static Map<String, Object> decodeJsonMap(String json) {
        if (json == null || json.isBlank()) return Map.of();
        try {
            Object o = JSON.readValue(json, Object.class);
            return o instanceof Map ? (Map<String, Object>) o : Map.of();
        } catch (Exception e) {
            log.warn("[session] malformed JSON map: {}", e.getMessage());
            return Map.of();
        }
    }

    @SuppressWarnings("unchecked")
    static List<String> decodeJsonStringList(String json) {
        if (json == null || json.isBlank()) return List.of();
        try {
            Object o = JSON.readValue(json, Object.class);
            return o instanceof List ? (List<String>) o : List.of();
        } catch (Exception e) {
            return List.of();
        }
    }

    public static String encodeJson(Object value) {
        if (value == null) return null;
        try {
            return JSON.writeValueAsString(value);
        } catch (Exception e) {
            throw new IllegalArgumentException("cannot serialize JSON: " + e.getMessage(), e);
        }
    }
}
