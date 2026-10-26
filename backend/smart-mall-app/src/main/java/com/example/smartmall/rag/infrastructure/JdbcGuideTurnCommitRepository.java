package com.example.smartmall.rag.infrastructure;

import com.example.smartmall.rag.domain.*;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcGuideTurnCommitRepository implements GuideTurnCommitRepository {
    private final JdbcTemplate jdbc;
    private final ObjectMapper mapper;
    public JdbcGuideTurnCommitRepository(JdbcTemplate jdbc, ObjectMapper mapper) { this.jdbc=jdbc; this.mapper=mapper; }
    @Override public Optional<GuideTurnCommit> find(long sessionId, byte[] ownerHash, String requestId) {
        return jdbc.query("SELECT * FROM ai_guide_turn_commit WHERE session_id=? AND owner_hash=? AND request_id=?",
                this::map, sessionId, ownerHash, requestId).stream().findFirst();
    }
    @Override public List<GuideTurnCommit> pending(long sessionId, byte[] ownerHash) {
        // One admission can be outstanding; the bounded read also detects a broken invariant.
        var rows=jdbc.query("""
                SELECT * FROM ai_guide_turn_commit
                 WHERE session_id=? AND owner_hash=? AND projection_status='PENDING' ORDER BY id LIMIT 2
                """, this::map, sessionId, ownerHash);
        if (rows.size()>1) throw new IllegalStateException("Multiple pending guide admissions.");
        return rows;
    }
    @Override public void insert(GuideTurnCommit value, byte[] ownerHash, LocalDateTime now) {
        try {
            jdbc.update("""
                    INSERT INTO ai_guide_turn_commit
                      (id,session_id,owner_hash,request_id,request_hash,base_revision,snapshot_json,
                       user_message_no,assistant_message_no,projection_status,expires_at,created_at)
                    VALUES (?,?,?,?,?,?,CAST(? AS JSON),?,?,?,?,?)
                    """, value.id(), value.sessionId(), ownerHash, value.requestId(), HexFormat.of().parseHex(value.requestHash()),
                    value.baseRevision(), mapper.writeValueAsString(value.snapshot()), value.userMessageNo(),
                    value.assistantMessageNo(), value.projectionStatus().name(), Timestamp.valueOf(value.expiresAt()), Timestamp.valueOf(now));
        } catch (com.fasterxml.jackson.core.JsonProcessingException exception) { throw new IllegalStateException("Cannot encode guide admission."); }
    }
    @Override public void projected(long id, GuideTurnCommit.ProjectionStatus status, LocalDateTime now) {
        if (status==GuideTurnCommit.ProjectionStatus.PENDING) throw new IllegalArgumentException("A terminal projection outcome is required.");
        if (jdbc.update("UPDATE ai_guide_turn_commit SET projection_status=?,projected_at=? WHERE id=? AND projection_status='PENDING'",
                status.name(), Timestamp.valueOf(now), id)!=1) throw new IllegalStateException("Guide projection changed.");
    }
    private GuideTurnCommit map(ResultSet rs,int row) throws SQLException {
        try {
            var snapshot=mapper.readerFor(GuideStateSnapshot.class).with(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
                    .<GuideStateSnapshot>readValue(rs.getString("snapshot_json"));
            if (!snapshot.initialized() || snapshot.guideRound()<1) throw new IllegalStateException("Invalid committed guide snapshot.");
            return new GuideTurnCommit(rs.getLong("id"),rs.getLong("session_id"),rs.getString("request_id"),
                    HexFormat.of().formatHex(rs.getBytes("request_hash")),rs.getString("base_revision"),snapshot,
                    rs.getString("user_message_no"),rs.getString("assistant_message_no"),
                    GuideTurnCommit.ProjectionStatus.valueOf(rs.getString("projection_status")),rs.getTimestamp("expires_at").toLocalDateTime());
        } catch (com.fasterxml.jackson.core.JsonProcessingException exception) { throw new IllegalStateException("Invalid committed guide snapshot."); }
    }
}
