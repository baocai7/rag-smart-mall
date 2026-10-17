package com.example.smartmall.rag.infrastructure;

import com.example.smartmall.rag.domain.CitationSnapshot;
import com.example.smartmall.rag.domain.RagObservabilityRepository;
import com.example.smartmall.rag.domain.RagTraceRecord;
import com.example.smartmall.rag.domain.RetrievalHitSnapshot;
import java.math.BigDecimal;
import java.sql.Timestamp;
import java.util.HexFormat;
import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/** JDBC adapter for the existing V1 AI trace, hit and citation tables. */
@Repository
public class JdbcRagObservabilityRepository implements RagObservabilityRepository {

    private final JdbcTemplate jdbc;

    public JdbcRagObservabilityRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public void insertTrace(long tracePk, RagTraceRecord trace) {
        jdbc.update("""
                INSERT INTO ai_trace
                    (id, trace_id, session_id, user_id, user_message_id, assistant_message_id,
                     route, status, query_hash, chat_model_profile_id, embedding_model_profile_id,
                     prompt_version_id, index_version, retrieval_top_k, evidence_count, tool_count,
                     retrieval_ms, tool_ms, first_token_ms, generation_ms, total_ms,
                     input_tokens, output_tokens, error_code, created_at, completed_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, tracePk, trace.traceId(), trace.sessionId(), trace.userId(), trace.userMessageId(),
                trace.assistantMessageId(), trace.route(), trace.status(), trace.queryHash(), trace.chatModelProfileId(),
                trace.embeddingModelProfileId(), trace.promptVersionId(), trace.indexVersion(), trace.retrievalTopK(),
                trace.evidenceCount(), trace.toolCount(), trace.retrievalMs(), trace.toolMs(), trace.firstTokenMs(),
                trace.generationMs(), trace.totalMs(), trace.inputTokens(), trace.outputTokens(), trace.errorCode(),
                Timestamp.valueOf(trace.createdAt()),
                trace.completedAt() == null ? null : Timestamp.valueOf(trace.completedAt()));
    }

    @Override
    public void insertRetrievalHits(long tracePk, List<RetrievalHitSnapshot> hits) {
        for (RetrievalHitSnapshot hit : hits) {
            jdbc.update("""
                    INSERT INTO ai_retrieval_hit
                        (id, trace_pk, retriever_type, rank_no, chunk_id, source_id, product_id,
                         score, selected_for_prompt, page_no, content_hash, metadata_json)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, CAST(? AS JSON))
                    """, com.baomidou.mybatisplus.core.toolkit.IdWorker.getId(), tracePk, hit.retrieverType(),
                    hit.rankNo(), hit.chunkId(), hit.sourceId(), hit.productId(), BigDecimal.valueOf(hit.score()),
                    hit.selectedForPrompt(), hit.pageNo(), hit.contentHash() == null ? null
                            : HexFormat.of().parseHex(hit.contentHash()), hit.metadataJson());
        }
    }

    @Override
    public void insertCitations(long messageId, List<CitationSnapshot> citations) {
        for (CitationSnapshot citation : citations) {
            jdbc.update("""
                    INSERT INTO ai_message_citation
                        (id, message_id, source_id, knowledge_version_id, chunk_id, product_id,
                         ordinal, page_no, source_title_snapshot, source_version_snapshot, quote_snapshot)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                    """, com.baomidou.mybatisplus.core.toolkit.IdWorker.getId(), messageId, citation.sourceId(),
                    citation.knowledgeVersionId(), citation.chunkId(), citation.productId(), citation.ordinal(),
                    citation.pageNo(), citation.sourceTitleSnapshot(), citation.sourceVersionSnapshot(),
                    citation.quoteSnapshot().strip());
        }
    }
}
