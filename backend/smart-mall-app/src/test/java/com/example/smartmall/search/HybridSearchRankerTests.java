// 声明搜索模块的测试包，便于直接组织检索、索引任务和 ES 适配器测试。
package com.example.smartmall.search;

// 引入 AssertJ 的 assertThat，用于流式结果断言。
import static org.assertj.core.api.Assertions.assertThat;
// 引入 AssertJ 的 assertThatThrownBy，用于流式结果断言。
import static org.assertj.core.api.Assertions.assertThatThrownBy;

// 引入 HybridSearchRanker，作为本测试使用的业务类型或辅助工具。
import com.example.smartmall.search.domain.HybridSearchRanker;
// 引入集合或可选值工具 List，组织候选、查询条件和测试数据。
import java.util.List;
// 引入 JUnit 的 Test，用于注册测试或表达预期结果。
import org.junit.jupiter.api.Test;

// 校验 RRF 排名融合的双路贡献、同分稳定性、去重及输入边界。
class HybridSearchRankerTests {

    // 注册独立测试用例，验证下述业务约束。
    @Test
    // 同时被 BM25 与 KNN 命中的文档累计两路 RRF 贡献，排名高于单路文档。
    void promotesDocumentsPresentInBothRetrievers() {
        // 对下方两路固定排名执行实际RRF融合并保存hits，后续核对文档顺序、贡献数量或返回上限。
        List<HybridSearchRanker.FusedHit> hits = HybridSearchRanker.fuse(
                List.of(new HybridSearchRanker.RankedHit("a", 4),
                        new HybridSearchRanker.RankedHit("b", 3)),
                List.of(new HybridSearchRanker.RankedHit("b", 0.9),
                        new HybridSearchRanker.RankedHit("c", 0.8)),
                60, 10);

        // 断言hits所提取的 HybridSearchRanker.FusedHit::documentId：按顺序恰好包含 "b", "a", "c"。
        assertThat(hits).extracting(HybridSearchRanker.FusedHit::documentId)
                .containsExactly("b", "a", "c");
        // 断言RRF 排名贡献（hits.getFirst().contributions()）：数量为 2。
        assertThat(hits.getFirst().contributions()).hasSize(2);
    }

    // 注册独立测试用例，验证下述业务约束。
    @Test
    // 融合分数相同时用文档 ID 稳定排序，避免翻页抖动。
    void keepsTieOrderingStableByDocumentId() {
        // 对下方两路固定排名执行实际RRF融合并保存hits，后续核对文档顺序、贡献数量或返回上限。
        List<HybridSearchRanker.FusedHit> hits = HybridSearchRanker.fuse(
                List.of(new HybridSearchRanker.RankedHit("z", 1)),
                List.of(new HybridSearchRanker.RankedHit("a", 1)),
                60, 10);

        // 断言hits所提取的 HybridSearchRanker.FusedHit::documentId：按顺序恰好包含 "a", "z"。
        assertThat(hits).extracting(HybridSearchRanker.FusedHit::documentId)
                .containsExactly("a", "z");
    }

    // 注册独立测试用例，验证下述业务约束。
    @Test
    // 合并所有候选后才截取结果上限。
    void appliesResultLimitAfterFusion() {
        // 对下方两路固定排名执行实际RRF融合并保存hits，后续核对文档顺序、贡献数量或返回上限。
        List<HybridSearchRanker.FusedHit> hits = HybridSearchRanker.fuse(
                List.of(new HybridSearchRanker.RankedHit("a", 1),
                        new HybridSearchRanker.RankedHit("b", 1),
                        new HybridSearchRanker.RankedHit("c", 1)),
                List.of(), 60, 2);

        // 断言hits：数量为 2。
        assertThat(hits).hasSize(2);
    }

    // 注册独立测试用例，验证下述业务约束。
    @Test
    // 同一召回路出现重复文档时拒绝融合，避免重复累计排名贡献。
    void rejectsDuplicateDocumentsWithinOneRetriever() {
        // 断言按两路文档排名计算RRF、稳定排序并截取结果会抛出异常 IllegalArgumentException。
        assertThatThrownBy(() -> HybridSearchRanker.fuse(
                List.of(new HybridSearchRanker.RankedHit("a", 1),
                        new HybridSearchRanker.RankedHit("a", 0.5)), List.of(), 60, 10))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("duplicate");
    }

    // 注册独立测试用例，验证下述业务约束。
    @Test
    // 拒绝 NaN 等非有限分数，防止排序或证据强度失真。
    void rejectsNonFiniteScores() {
        // 断言按两路文档排名计算RRF、稳定排序并截取结果会抛出异常 IllegalArgumentException。
        assertThatThrownBy(() -> HybridSearchRanker.fuse(
                List.of(new HybridSearchRanker.RankedHit("a", Double.NaN)), List.of(), 60, 10))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("invalid");
    }

    // 注册独立测试用例，验证下述业务约束。
    @Test
    // RRF 平滑参数和结果上限必须位于允许范围。
    void rejectsUnsafeLimits() {
        // 断言按两路文档排名计算RRF、稳定排序并截取结果会抛出异常 IllegalArgumentException。
        assertThatThrownBy(() -> HybridSearchRanker.fuse(List.of(), List.of(), 0, 10))
                .isInstanceOf(IllegalArgumentException.class);
        // 断言按两路文档排名计算RRF、稳定排序并截取结果会抛出异常 IllegalArgumentException。
        assertThatThrownBy(() -> HybridSearchRanker.fuse(List.of(), List.of(), 60, 101))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
