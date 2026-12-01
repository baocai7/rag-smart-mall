// 将本组单元测试放入 RAG 包，便于访问同包测试夹具与业务类型。
package com.example.smartmall.rag;

// 引入 assertThat 断言能力，用于比较业务结果与预期。
import static org.assertj.core.api.Assertions.assertThat;
// 引入 assertThatThrownBy 断言能力，用于比较业务结果与预期。
import static org.assertj.core.api.Assertions.assertThatThrownBy;

// 引入被测 RAG 协作者或数据模型 EvidencePolicy。
import com.example.smartmall.rag.domain.EvidencePolicy;
// 引入集合或工具类型 List，构造有界测试输入与结果。
import java.util.List;
// 引入 JUnit 的 Test，用于声明测试生命周期或参数化场景。
import org.junit.jupiter.api.Test;

// 知识证据的有效性、得分阈值和上下文裁剪规则测试。
class EvidencePolicyTests {

    // 固定合法的内容 SHA-256 摘要，供证据结构校验使用。
    private static final String HASH = "00112233445566778899aabbccddeeff00112233445566778899aabbccddeeff";

    @Test
    // 验证只有已校验、仍有效且得分达标的知识片段能进入生成证据。
    void allowsOnlyVerifiedActiveEvidenceAboveThreshold() {
        // 保存 decision：应用知识证据的排名窗口、有效性与语义得分门槛，供后续比较真实结果。
        EvidencePolicy.Decision decision = EvidencePolicy.evaluate(List.of(
                candidate("1", 0.69, true), candidate("2", 0.91, true),
                candidate("3", 0.95, false)), 1, 0.70, 8, 500);

        // 检查事件或证据决策类型应等于 EvidencePolicy.DecisionType.ALLOW。
        assertThat(decision.type()).isEqualTo(EvidencePolicy.DecisionType.ALLOW);
        // 检查通过证据策略的片段；接下来的断言核对精确值、顺序或可用性。
        assertThat(decision.selected()).extracting(EvidencePolicy.Candidate::chunkId)
                // 要求前述实际结果逐项且按顺序等于 "2:2"。
                .containsExactly("2:2");
    }

    @Test
    // 验证存在有效资料但分数不足时要求澄清，不能勉强选取证据。
    void returnsClarifyWhenActiveEvidenceIsBelowThreshold() {
        // 保存 decision：应用知识证据的排名窗口、有效性与语义得分门槛，供后续比较真实结果。
        EvidencePolicy.Decision decision = EvidencePolicy.evaluate(
                List.of(candidate("1", 0.69, true)), 1, 0.70, 8, 500);

        // 检查事件或证据决策类型应等于 EvidencePolicy.DecisionType.CLARIFY。
        assertThat(decision.type()).isEqualTo(EvidencePolicy.DecisionType.CLARIFY);
        // 检查通过证据策略的片段应为空集合。
        assertThat(decision.selected()).isEmpty();
    }

    @Test
    // 验证没有经过校验的有效资料时拒绝回答，并说明证据不足。
    void returnsRefusedWhenNoVerifiedActiveEvidenceExists() {
        // 保存 decision：应用知识证据的排名窗口、有效性与语义得分门槛，供后续比较真实结果。
        EvidencePolicy.Decision decision = EvidencePolicy.evaluate(
                List.of(candidate("1", 0.99, false)), 1, 0.70, 8, 500);

        // 检查事件或证据决策类型应等于 EvidencePolicy.DecisionType.REFUSED。
        assertThat(decision.type()).isEqualTo(EvidencePolicy.DecisionType.REFUSED);
        // 检查固定的业务原因码应包含 "verified active"。
        assertThat(decision.reason()).contains("verified active");
    }

    @Test
    // 验证引用文本长度和注入片段数量分别受到上限约束。
    void limitsQuoteLengthAndInjectedChunkCount() {
        // 准备测试要求逐字保留的原文摘录。
        String quote = "甲乙丙丁戊己庚辛壬癸";
        // 准备第一次结果或首次注册的取消回调计数。
        EvidencePolicy.Candidate first = new EvidencePolicy.Candidate(
                "1", "2", "2:1", 1, 1, HASH, quote, 0.9, true);
        // 保存 decision：应用知识证据的排名窗口、有效性与语义得分门槛，供后续比较真实结果。
        EvidencePolicy.Decision decision = EvidencePolicy.evaluate(
                List.of(first, candidate("2", 0.8, true)), 1, 0.70, 1, 4);

        // 检查通过证据策略的片段应数量为 1。
        assertThat(decision.selected()).hasSize(1);
        // 检查通过证据策略的片段中的可核对的原文摘录应数量为 4。
        assertThat(decision.selected().getFirst().quote()).hasSize(4);
    }

    @Test
    // 验证非法证据策略参数和格式不正确的候选在领域边界被拒绝。
    void rejectsUnsafePolicyParametersAndMalformedCandidates() {
        // 验证应用知识证据的排名窗口、有效性与语义得分门槛必须抛出异常；后续链式断言核对类型和业务错误码。
        assertThatThrownBy(() -> EvidencePolicy.evaluate(List.of(), 0, 0.7, 8, 500))
                // 要求前述实际结果异常类型为 IllegalArgumentException.class。
                .isInstanceOf(IllegalArgumentException.class);
        // 验证非法参数不能构造带活动校验标记、得分和页码的知识证据；后续核对具体拒绝类型。
        assertThatThrownBy(() -> new EvidencePolicy.Candidate(
                "1", "2", "2:1", null, null, "bad", "quote", 0.9, true))
                // 要求前述实际结果异常类型为 IllegalArgumentException.class。
                .isInstanceOf(IllegalArgumentException.class);
    }

    // 创建带固定来源、页码、哈希及参数分数或排序的合成检索候选。 参数：id 表示合成编号或当前要模拟的账号标识；score 表示语义证据得分；verified 表示证据是否已被校验且仍有效。
    private static EvidencePolicy.Candidate candidate(String id, double score, boolean verified) {
        // 返回带活动校验标记、得分和页码的知识证据，字段由本辅助方法参数和固定测试基准提供。
        return new EvidencePolicy.Candidate("1", "2", "2:" + id, 1, 1, HASH,
                "evidence " + id, score, verified);
    }
}
