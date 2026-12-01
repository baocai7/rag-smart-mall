// 将本组单元测试放入 RAG 包，便于访问同包测试夹具与业务类型。
package com.example.smartmall.rag;

// 引入 assertThat 断言能力，用于比较业务结果与预期。
import static org.assertj.core.api.Assertions.assertThat;
// 引入 assertThatThrownBy 断言能力，用于比较业务结果与预期。
import static org.assertj.core.api.Assertions.assertThatThrownBy;

// 引入被测 RAG 协作者或数据模型 KnowledgeEvidenceService。
import com.example.smartmall.rag.application.KnowledgeEvidenceService;
// 引入集合或工具类型 List，构造有界测试输入与结果。
import java.util.List;
// 引入 JUnit 的 Test，用于声明测试生命周期或参数化场景。
import org.junit.jupiter.api.Test;

// RRF 固定窗口与语义证据阈值组合规则的测试。
class KnowledgeEvidenceServiceTests {

    // 固定合法的内容 SHA-256 摘要，供证据结构校验使用。
    private static final String HASH = "00112233445566778899aabbccddeeff00112233445566778899aabbccddeeff";

    // 准备本类被测业务服务。
    private final KnowledgeEvidenceService service = new KnowledgeEvidenceService();

    @Test
    // 验证先按稳定 RRF 排名选定前五窗口，再按语义得分筛选证据。
    void gatesDeterministicRrfTopFiveUsingCalibratedSemanticScore() {
        // 保存 result：应用知识证据的排名窗口、有效性与语义得分门槛，供后续比较真实结果。
        var result = service.evaluate(List.of(
                candidate("1", 0.93, 1), candidate("2", 0.71, 2), candidate("3", 0.88, 3),
                candidate("4", 0.70, 4), candidate("5", 0.69, 5), candidate("6", 0.99, 6)));

        // 检查事件或证据决策类型应等于 KnowledgeEvidenceService.DecisionType.ALLOW。
        assertThat(result.type()).isEqualTo(KnowledgeEvidenceService.DecisionType.ALLOW);
        // 检查通过证据策略的片段；接下来的断言核对精确值、顺序或可用性。
        assertThat(result.selected()).extracting(KnowledgeEvidenceService.Candidate::chunkId)
                // 要求前述实际结果逐项且按顺序等于 "1", "3"。
                .containsExactly("1", "3");
        // 检查通过证据策略的片段中的固定 RRF 窗口内排序应等于 1。
        assertThat(result.selected().getFirst().rrfRank()).isEqualTo(1);
    }

    @Test
    // 验证检索窗口内全部分数不足时要求澄清且不保留生成证据。
    void reportsClarifyWhenTopWindowHasOnlyLowEvidence() {
        // 保存 result：应用知识证据的排名窗口、有效性与语义得分门槛，供后续比较真实结果。
        var result = service.evaluate(List.of(candidate("1", 0.71, 1), candidate("2", 0.70, 2)));

        // 检查事件或证据决策类型应等于 KnowledgeEvidenceService.DecisionType.CLARIFY。
        assertThat(result.type()).isEqualTo(KnowledgeEvidenceService.DecisionType.CLARIFY);
        // 检查通过证据策略的片段应为空集合。
        assertThat(result.selected()).isEmpty();
    }

    @Test
    // 验证 RRF 排名必须连续，候选片段不得重复。
    void rejectsNonContiguousOrDuplicateRrfRanks() {
        // 验证应用知识证据的排名窗口、有效性与语义得分门槛必须抛出异常；后续链式断言核对类型和业务错误码。
        assertThatThrownBy(() -> service.evaluate(List.of(candidate("1", 0.9, 2))))
                // 要求前述实际结果异常类型为 IllegalArgumentException.class，并且错误文本包含 "contiguous"。
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("contiguous");
        // 验证应用知识证据的排名窗口、有效性与语义得分门槛必须抛出异常；后续链式断言核对类型和业务错误码。
        assertThatThrownBy(() -> service.evaluate(List.of(candidate("1", 0.9, 1),
                candidate("1", 0.8, 2))))
                // 要求前述实际结果异常类型为 IllegalArgumentException.class，并且错误文本包含 "unique"。
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("unique");
    }

    // 创建带固定来源、页码、哈希及参数分数或排序的合成检索候选。 参数：id 表示合成编号或当前要模拟的账号标识；score 表示语义证据得分；rank 表示候选在固定 RRF 窗口中的连续排名。
    private static KnowledgeEvidenceService.Candidate candidate(String id, double score, int rank) {
        // 返回带连续 RRF 排名与语义分数的候选证据，字段由本辅助方法参数和固定测试基准提供。
        return new KnowledgeEvidenceService.Candidate("10", "20", id, 1, 1, HASH,
                "证据 " + id, score, true, rank);
    }
}
