// 声明搜索模块的测试包，便于直接组织检索、索引任务和 ES 适配器测试。
package com.example.smartmall.search;

// 引入 AssertJ 的 assertThat，用于流式结果断言。
import static org.assertj.core.api.Assertions.assertThat;
// 引入 AssertJ 的 assertThatThrownBy，用于流式结果断言。
import static org.assertj.core.api.Assertions.assertThatThrownBy;

// 引入RAG 证据可信度与澄清决策服务。
import com.example.smartmall.rag.application.KnowledgeEvidenceService;
// 引入知识双路候选融合与证据门槛评估。
import com.example.smartmall.search.application.KnowledgeHybridEvidenceService;
// 引入知识双路命中、数量、耗时和降级原因。
import com.example.smartmall.search.domain.KnowledgeHybridSearchResult;
// 引入正文与 SHA-256 绑定的知识分块及向量。
import com.example.smartmall.search.domain.KnowledgeIndexDocument;
// 引入知识来源、版本、分块、正文哈希、页码与检索路分数。
import com.example.smartmall.search.domain.KnowledgeSearchHit;
// 引入 KnowledgeSearchRetriever，作为本测试使用的业务类型或辅助工具。
import com.example.smartmall.search.domain.KnowledgeSearchRetriever;
// 引入集合或可选值工具 List，组织候选、查询条件和测试数据。
import java.util.List;
// 引入 JUnit 的 Test，用于注册测试或表达预期结果。
import org.junit.jupiter.api.Test;

// 校验知识候选融合、余弦分数转换和跨检索路正文一致性。
class KnowledgeHybridEvidenceServiceTests {

    // 用本例的受控依赖组装 service，测试知识双路候选融合与证据门槛评估的实际实现。
    private final KnowledgeHybridEvidenceService service =
            new KnowledgeHybridEvidenceService(new KnowledgeEvidenceService());

    // 注册独立测试用例，验证下述业务约束。
    @Test
    // 知识证据按双路排名融合，但证据强度使用 KNN 分数还原的余弦值，而非 BM25 或 RRF 原值。
    void fusesKnowledgeCandidatesAndUsesKnnScoreForEvidence() {
        // 执行融合知识候选并按阈值与引用上限作证据决策并保存result，后续核对真实返回字段与当前场景预期。
        var result = service.evaluate(new KnowledgeHybridSearchResult(
                List.of(hit("1", 5.0, KnowledgeSearchRetriever.BM25),
                        hit("2", 4.0, KnowledgeSearchRetriever.BM25)),
                List.of(hit("2", 0.91, KnowledgeSearchRetriever.KNN),
                        hit("1", 0.88, KnowledgeSearchRetriever.KNN)),
                2, 2, 1, 1, 1, null));

        // 断言决策类型（result.type()）：等于 KnowledgeEvidenceService.DecisionType.ALLOW。
        assertThat(result.type()).isEqualTo(KnowledgeEvidenceService.DecisionType.ALLOW);
        // 断言允许引用的证据（result.selected()）所提取的 KnowledgeEvidenceService.Candidate::chunkId：按顺序恰好包含 "2", "1"。
        assertThat(result.selected()).extracting(KnowledgeEvidenceService.Candidate::chunkId)
                .containsExactly("2", "1");
        // 断言允许引用的证据的证据或召回分数（result.selected().getFirst().score()）：在指定误差内接近 0.82, org.assertj.core.data.Offset.offset(1e-12)。
        assertThat(result.selected().getFirst().score()).isCloseTo(0.82,org.assertj.core.data.Offset.offset(1e-12));
    }

    // 注册独立测试用例，验证下述业务约束。
    @Test
    // 同一分块在两路的正文、哈希或商品投影冲突时拒绝作为证据。
    void refusesConflictingDocumentProjectionsAcrossRetrievers() {
        // 保存 keyword：知识来源、版本、分块、正文哈希、页码与检索路分数，来自构造带可控标识、分数或检索路的合法命中投影，供排序和一致性校验。
        KnowledgeSearchHit keyword = hit("1", 5.0, KnowledgeSearchRetriever.BM25);
        // 构造 semantic：知识来源、版本、分块、正文哈希、页码与检索路分数，数据由本用例固定。
        KnowledgeSearchHit semantic = new KnowledgeSearchHit("10", "20", "1", "99", 1, 1,
                KnowledgeIndexDocument.sha256("不同正文"), "不同正文", 0.9, KnowledgeSearchRetriever.KNN);
        // 构造 retrieval：知识双路命中、数量、耗时和降级原因，数据由本用例固定。
        var retrieval = new KnowledgeHybridSearchResult(List.of(keyword), List.of(semantic),
                1, 1, 1, 1, 1, null);

        // 断言融合知识候选并按阈值与引用上限作证据决策会抛出异常 IllegalArgumentException。
        assertThatThrownBy(() -> service.evaluate(retrieval))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("conflicting");
    }

    // 构造带可控标识、分数或检索路的合法命中投影，供排序和一致性校验。
    private static KnowledgeSearchHit hit(String chunkId, double score, KnowledgeSearchRetriever retriever) {
        // 固定 content 的测试输入为 "知识 " + chunkId，保证边界条件可重复。
        String content = "知识 " + chunkId;
        // 返回构造知识来源、版本、分块、正文哈希、页码与检索路分数得到的测试数据或业务结果。
        return new KnowledgeSearchHit("10", "20", chunkId, "3", 1, 1,
                KnowledgeIndexDocument.sha256(content), content, score, retriever);
    }
}
