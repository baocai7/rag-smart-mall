// RAG 应用服务所在的包；应用层在此组织业务流程与端口调用。
package com.example.smartmall.rag.application;

// 引入此处使用的集合、函数或框架类型，支持受限数据转换与应用编排。
import java.util.List;

/** Application-facing retrieval port; search index types do not cross into the RAG module. */
// 定义应用层知识检索契约，向调用方返回候选与证据决策，隔离索引存储类型。
public interface RagKnowledgeRetrievalPort {

    // 按当前文本和可选商品范围检索知识，返回候选统计与证据决策。
    RetrievalResult retrieve(String text, String productId);

    /** Explicit per-answer snapshot for composed retrievals; adapters may expand their bounded RRF window. */
    // 按查询和可选商品范围检索，并按本次捕获的证据阈值和引用上限裁剪结果。
    default RetrievalResult retrieve(String text,String productId,com.example.smartmall.shared.model.AnswerCitationLimit limit) {
        // 要求必需输入或依赖存在，避免在业务途中出现空指针。
        java.util.Objects.requireNonNull(limit,"limit");
        // 读取当前操作返回的结果，作为本轮后续校验和返回的依据。
        var result=retrieve(text,productId);
        // 保留原候选数和耗时，返回按本次证据策略裁剪后的决策。
        return new RetrievalResult(result.candidateCount(),result.durationMs(),new Decision(result.decision().type(),
                result.decision().selected().stream().limit(limit.maxCitations()).toList(),result.decision().reason()));
    }

    // 按查询和可选商品范围检索，并按本次捕获的证据阈值和引用上限裁剪结果。
    default RetrievalResult retrieve(String text,String productId,com.example.smartmall.shared.model.RagRetrievalPolicy policy) {
        // 要求必需输入或依赖存在，避免在业务途中出现空指针。
        java.util.Objects.requireNonNull(policy,"policy");
        // 读取当前操作返回的结果，作为本轮后续校验和返回的依据。
        var result=retrieve(text,productId,policy.citations());
        // 原决策不允许回答时保持其澄清或拒绝原因，不二次放宽门禁。
        if(result.decision().type()!=DecisionType.ALLOW)return result;
        // 按既有顺序转换当前门禁或模型选择的受限集合，保留本轮输入中已校验的事实。
        var selected=result.decision().selected().stream()
                .filter(c->Double.isFinite(c.score()) && c.score()>=policy.retrieval().minimumScore()).toList();
        // 保留原候选数和耗时，返回按本次证据策略裁剪后的决策。
        return new RetrievalResult(result.candidateCount(),result.durationMs(),new Decision(
                selected.isEmpty()?DecisionType.CLARIFY:DecisionType.ALLOW,selected,
                selected.isEmpty()?"Evidence does not meet the captured threshold.":result.decision().reason()));
    }

    // 保留候选数量、检索耗时和证据决策。
    record RetrievalResult(int candidateCount, long durationMs, Decision decision) {
        // 构造不可变快照时执行必要校验，拒绝不完整或越界事实。
        public RetrievalResult {
            // 候选数量和耗时必须非负，且必须有明确证据决策。
            if (candidateCount < 0 || durationMs < 0 || decision == null) {
                // 检索候选数与耗时不能为负，必须返回明确的证据决策。
                throw new IllegalArgumentException("RAG retrieval result is invalid.");
            }
        }
    }

    // 固定证据决策类型、选中候选与原因，并保护集合不被外部修改。
    record Decision(DecisionType type, List<Candidate> selected, String reason) {
        // 构造不可变快照时执行必要校验，拒绝不完整或越界事实。
        public Decision {
            // 证据决策类型与选中集合都不可缺失。
            if (type == null || selected == null) {
                // 检索决策必须有类型和所选列表，防止调用方误把缺失数据当作已允许生成。
                throw new IllegalArgumentException("RAG retrieval decision is invalid.");
            }
            // 复制为不可变列表，防止返回后被外部修改已校验的快照。
            selected = List.copyOf(selected);
        }
    }

    // 明确区分允许回答、需要澄清和拒绝回答。
    enum DecisionType { ALLOW, CLARIFY, REFUSED }

    // 保留知识来源、版本、分块、原文与分数等证据事实。
    record Candidate(String sourceId, String versionId, String chunkId, Integer pageFrom,
            Integer pageTo, String contentHash, String quote, double score, boolean activeAndVerified,
            String productId, String content, String sourceTitle, Integer sourceVersion) {

        // 兼容只提供基础证据字段的调用，商品和来源标签暂为空，正文使用引用文本。
        public Candidate(String sourceId, String versionId, String chunkId, Integer pageFrom,
                Integer pageTo, String contentHash, String quote, double score, boolean activeAndVerified) {
            // 补齐本重载缺省的依赖或可选字段，复用完整构造器。
            this(sourceId, versionId, chunkId, pageFrom, pageTo, contentHash, quote, score,
                    activeAndVerified, null, quote, null, null);
        }
    }
}
