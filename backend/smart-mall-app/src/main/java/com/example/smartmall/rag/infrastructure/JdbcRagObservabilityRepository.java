// 归入 RAG 基础设施包，承接领域接口到数据库、Redis 与外部聊天协议的适配。
package com.example.smartmall.rag.infrastructure;

// 引入会话、导购、引用和流事件等领域契约，保持适配层与业务模型一致。
import com.example.smartmall.rag.domain.CitationSnapshot;
// 引入会话、导购、引用和流事件等领域契约，保持适配层与业务模型一致。
import com.example.smartmall.rag.domain.RagObservabilityRepository;
// 引入会话、导购、引用和流事件等领域契约，保持适配层与业务模型一致。
import com.example.smartmall.rag.domain.RagTraceRecord;
// 引入会话、导购、引用和流事件等领域契约，保持适配层与业务模型一致。
import com.example.smartmall.rag.domain.RetrievalHitSnapshot;
// 引入十进制数值类型，保存分值时避免二进制浮点表示差异。
import java.math.BigDecimal;
// 引入 JDBC 结果或时间类型，在数据库行和领域快照之间转换。
import java.sql.Timestamp;
// 引入集合、可选值、UUID 或摘要格式工具，构造受限查询及业务结果。
import java.util.HexFormat;
// 引入集合、可选值、UUID 或摘要格式工具，构造受限查询及业务结果。
import java.util.List;
// 引入 JDBC 模板，通过参数绑定执行关系数据库读写。
import org.springframework.jdbc.core.JdbcTemplate;
// 引入 Spring 组件标记，使适配器可被容器发现与注入。
import org.springframework.stereotype.Repository;

/** JDBC adapter for the existing V1 AI trace, hit and citation tables. */
// 注册为 Spring 数据访问适配器，参与依赖注入。
@Repository
// 把一次问答的追踪指标、检索命中和最终引用分别写入已有观测表。
public class JdbcRagObservabilityRepository implements RagObservabilityRepository {

    // JDBC 访问入口；SQL 参数均通过绑定传入。
    private final JdbcTemplate jdbc;

    // 保存注入的 JDBC 访问依赖，供本适配器执行参数化持久化操作。
    public JdbcRagObservabilityRepository(JdbcTemplate jdbc) {
        // 保存构造参数：JDBC 访问入口；SQL 参数均通过绑定传入。
        this.jdbc = jdbc;
    }

    // 实现领域或应用层约定的适配方法。
    @Override
    // 将 tracePk 与追踪对象中的身份、路由、模型、耗时及 token 指标写入 ai_trace。
    public void insertTrace(long tracePk, RagTraceRecord trace) {
        // 新增追踪主记录，SQL 各列依次对应领域追踪快照。
        jdbc.update("""
                INSERT INTO ai_trace
                    (id, trace_id, session_id, user_id, user_message_id, assistant_message_id,
                     route, status, query_hash, chat_model_profile_id, embedding_model_profile_id,
                     prompt_version_id, index_version, retrieval_top_k, evidence_count, tool_count,
                     retrieval_ms, tool_ms, first_token_ms, generation_ms, total_ms,
                     input_tokens, output_tokens, error_code, created_at, completed_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, tracePk, trace.traceId(), trace.sessionId(), trace.userId(), trace.userMessageId(),
                // 保存关联助手消息、路由、终态、问题摘要和聊天模型配置 ID。
                trace.assistantMessageId(), trace.route(), trace.status(), trace.queryHash(), trace.chatModelProfileId(),
                // 保存向量模型、提示词、索引版本与检索上限。
                trace.embeddingModelProfileId(), trace.promptVersionId(), trace.indexVersion(), trace.retrievalTopK(),
                // 保存证据数量、工具次数和检索/工具/首 token 耗时。
                trace.evidenceCount(), trace.toolCount(), trace.retrievalMs(), trace.toolMs(), trace.firstTokenMs(),
                // 保存生成及总耗时、输入输出 token 和错误码。
                trace.generationMs(), trace.totalMs(), trace.inputTokens(), trace.outputTokens(), trace.errorCode(),
                // 创建时间转换为 JDBC 时间戳。
                Timestamp.valueOf(trace.createdAt()),
                // 未完成追踪允许完成时间为空，其余转换为 JDBC 时间戳。
                trace.completedAt() == null ? null : Timestamp.valueOf(trace.completedAt()));
    }

    // 实现领域或应用层约定的适配方法。
    @Override
    // 逐条保存候选检索命中，包含排序、分值、是否进入提示词及内容摘要。
    public void insertRetrievalHits(long tracePk, List<RetrievalHitSnapshot> hits) {
        // 逐个保留检索阶段的候选事实，供后续审计与排障。
        for (RetrievalHitSnapshot hit : hits) {
            // 为每个候选命中新建记录并关联同一 tracePk。
            jdbc.update("""
                    INSERT INTO ai_retrieval_hit
                        (id, trace_pk, retriever_type, rank_no, chunk_id, source_id, product_id,
                         score, selected_for_prompt, page_no, content_hash, metadata_json)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, CAST(? AS JSON))
                    """, com.baomidou.mybatisplus.core.toolkit.IdWorker.getId(), tracePk, hit.retrieverType(),
                    // 保存排名、分块/来源/商品 ID，并把分值转为十进制。
                    hit.rankNo(), hit.chunkId(), hit.sourceId(), hit.productId(), BigDecimal.valueOf(hit.score()),
                    // 保存是否选入提示词和页码，内容摘要允许为空。
                    hit.selectedForPrompt(), hit.pageNo(), hit.contentHash() == null ? null
                            // 非空摘要从十六进制还原为二进制，附带命中元数据 JSON。
                            : HexFormat.of().parseHex(hit.contentHash()), hit.metadataJson());
        }
    }

    // 实现领域或应用层约定的适配方法。
    @Override
    // 逐条保存消息实际引用的来源、版本、页码和摘录，保留展示时所需快照。
    public void insertCitations(long messageId, List<CitationSnapshot> citations) {
        // 逐个保存最终采纳的引用快照，与检索候选区分。
        for (CitationSnapshot citation : citations) {
            // 逐条插入引用，关联最终助手消息并生成独立主键。
            jdbc.update("""
                    INSERT INTO ai_message_citation
                        (id, message_id, source_id, knowledge_version_id, chunk_id, product_id,
                         ordinal, page_no, source_title_snapshot, source_version_snapshot, quote_snapshot)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                    """, com.baomidou.mybatisplus.core.toolkit.IdWorker.getId(), messageId, citation.sourceId(),
                    // 保存引用的版本、分块、商品及引用编号。
                    citation.knowledgeVersionId(), citation.chunkId(), citation.productId(), citation.ordinal(),
                    // 保留页码、来源标题和版本展示快照。
                    citation.pageNo(), citation.sourceTitleSnapshot(), citation.sourceVersionSnapshot(),
                    // 去除摘录两侧空白后持久化引用正文。
                    citation.quoteSnapshot().strip());
        }
    }
}
