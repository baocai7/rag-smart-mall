package com.example.smartmall.search.infrastructure;

import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.example.smartmall.search.domain.PublicProductSearchTelemetry;
import com.example.smartmall.search.domain.PublicProductSearchTelemetryRepository;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.LinkedHashMap;
import org.springframework.jdbc.core.PreparedStatementSetter;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcPublicProductSearchTelemetryRepository implements PublicProductSearchTelemetryRepository {
    private final JdbcTemplate jdbc;
    private final ObjectMapper mapper;

    public JdbcPublicProductSearchTelemetryRepository(JdbcTemplate jdbc, ObjectMapper mapper) {
        this.jdbc = jdbc;
        this.mapper = mapper;
    }

    @Override
    public void append(PublicProductSearchTelemetry telemetry) {
        try {
            var metadata = new LinkedHashMap<String, Object>();
            metadata.put("schemaVersion", 1);
            metadata.put("outcome", telemetry.outcome().name());
            metadata.put("filters", telemetry.filters());
            metadata.put("total", telemetry.total());
            metadata.put("returnedCount", telemetry.returnedCount());
            metadata.put("totalIsExact", telemetry.totalIsExact());
            metadata.put("indexStale", telemetry.indexStale());
            metadata.put("mode", telemetry.actualMode());
            metadata.put("degradationReason", telemetry.degradationReason());
            metadata.put("readAlias", telemetry.readAlias());
            String filters = mapper.writeValueAsString(metadata);
            var snapshot = new LinkedHashMap<String, Object>();
            snapshot.put("schemaVersion", 1);
            snapshot.put("scope", "DISPLAYED_PAGE_TOP20");
            snapshot.put("completeReplay", false);
            snapshot.put("items", telemetry.snapshot().stream().map(item -> {
                var row = new LinkedHashMap<String, Object>();
                row.put("productId", item.productId());
                row.put("rank", item.rank());
                row.put("score", item.score());
                row.put("scoreType", item.scoreType());
                row.put("channel", item.channel());
                row.put("productVersion", item.productVersion());
                return row;
            }).toList());
            String snapshotJson = mapper.writeValueAsString(snapshot);
            jdbc.update("""
                    INSERT INTO mall_search_log
                      (id, user_id, session_hash, query_text, normalized_query, filters_json,
                       result_snapshot_json, hit_count, latency_ms, trace_id)
                    VALUES (?, NULL, NULL, ?, ?, CAST(? AS JSON), CAST(? AS JSON), ?, ?, ?)
                    """, (PreparedStatementSetter) statement -> {
                        statement.setQueryTimeout(1);
                        statement.setLong(1, IdWorker.getId());
                        statement.setString(2, telemetry.queryFingerprint());
                        statement.setString(3, telemetry.queryFingerprint());
                        statement.setString(4, filters);
                        statement.setString(5, snapshotJson);
                        statement.setInt(6, telemetry.returnedCount());
                        statement.setInt(7, telemetry.latencyMs());
                        statement.setString(8, telemetry.traceId());
                    });
        } catch (JsonProcessingException exception) {
            throw new IllegalArgumentException("Search telemetry JSON could not be serialized.", exception);
        }
    }
}
