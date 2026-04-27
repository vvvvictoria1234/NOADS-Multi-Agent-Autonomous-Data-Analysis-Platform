package com.noads.dto;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.noads.entity.Dataset;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.Instant;
import java.util.List;
import java.util.Map;

public final class DatasetDtos {

    private DatasetDtos() {}

    private static final Logger log = LoggerFactory.getLogger(DatasetDtos.class);
    private static final ObjectMapper JSON = new ObjectMapper();

    public record ColumnPreview(
            String name,
            String dtype,
            List<Object> sample,
            Integer nonNull,
            Integer nullCount
    ) {}

    public record DatasetResponse(
            Long id,
            Long projectId,
            String logicalName,
            Integer version,
            String storagePath,
            Long sizeBytes,
            Integer rowCount,
            Integer columnCount,
            List<ColumnPreview> columns,
            String contentHash,
            Instant uploadedAt,
            Long uploadedBy,
            // Reference count from Sessions (populated by service when listing)
            Integer sessionRefs
    ) {
        public static DatasetResponse of(Dataset d, Integer sessionRefs) {
            return new DatasetResponse(
                    d.getId(), d.getProjectId(), d.getLogicalName(), d.getVersion(),
                    d.getStoragePath(), d.getSizeBytes(), d.getRowCount(), d.getColumnCount(),
                    decodeColumns(d.getColumnsPreview()),
                    d.getContentHash(), d.getUploadedAt(), d.getUploadedBy(),
                    sessionRefs
            );
        }

        @SuppressWarnings("unchecked")
        private static List<ColumnPreview> decodeColumns(String json) {
            if (json == null || json.isBlank()) return List.of();
            try {
                List<Map<String, Object>> parsed = JSON.readValue(json, List.class);
                return parsed.stream().map(m -> new ColumnPreview(
                        (String) m.get("name"),
                        (String) m.get("dtype"),
                        (List<Object>) m.getOrDefault("sample", List.of()),
                        toInt(m.get("non_null")),
                        toInt(m.get("null"))
                )).toList();
            } catch (Exception e) {
                log.warn("[dataset] columns_preview JSON malformed for dataset id; treating as empty", e);
                return List.of();
            }
        }

        private static Integer toInt(Object o) {
            return o instanceof Number n ? n.intValue() : null;
        }
    }
}
