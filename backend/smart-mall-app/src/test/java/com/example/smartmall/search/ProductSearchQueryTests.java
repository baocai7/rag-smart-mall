// 声明搜索模块的测试包，便于直接组织检索、索引任务和 ES 适配器测试。
package com.example.smartmall.search;

// 引入 AssertJ 的 assertThat，用于流式结果断言。
import static org.assertj.core.api.Assertions.assertThat;
// 引入 AssertJ 的 assertThatThrownBy，用于流式结果断言。
import static org.assertj.core.api.Assertions.assertThatThrownBy;

// 引入单路搜索文本或向量、过滤、排序与分页条件。
import com.example.smartmall.search.domain.ProductSearchQuery;
// 引入候选命中页及总量精确性。
import com.example.smartmall.search.domain.ProductSearchPage;
// 引入 ProductSearchSort，作为本测试使用的业务类型或辅助工具。
import com.example.smartmall.search.domain.ProductSearchSort;
// 引入 BigDecimal，支持测试所需的标准库操作。
import java.math.BigDecimal;
// 引入集合或可选值工具 List，组织候选、查询条件和测试数据。
import java.util.List;
// 引入 JUnit 的 Test，用于注册测试或表达预期结果。
import org.junit.jupiter.api.Test;

// 校验商品搜索条件、价格精度、分页窗口、向量与排序白名单。
class ProductSearchQueryTests {
    // 注册独立测试用例，验证下述业务约束。
    @Test
    // 搜索至少提供文字或向量，规范化可选分类标识并按页码计算偏移。
    void requiresTextOrEmbeddingAndNormalizesOptionalIds() {
        // 断言构造单路搜索文本或向量、过滤、排序与分页条件会抛出异常 IllegalArgumentException。
        assertThatThrownBy(() -> new ProductSearchQuery("", null, null, null, null, false, 1, 20, List.of()))
                .isInstanceOf(IllegalArgumentException.class);
        // 构造 query：单路搜索文本或向量、过滤、排序与分页条件，数据由本用例固定。
        var query = new ProductSearchQuery("  耳机  ", " 12 ", "34", new BigDecimal("10"),
                new BigDecimal("99"), true, 3, 10, List.of());
        // 断言查询正文（query.text()）：等于 "耳机"。
        assertThat(query.text()).isEqualTo("耳机");
        // 断言分类 ID（query.categoryId()）：等于 "12"。
        assertThat(query.categoryId()).isEqualTo("12");
        // 断言分页偏移（query.offset()）：等于 20。
        assertThat(query.offset()).isEqualTo(20);
    }

    // 注册独立测试用例，验证下述业务约束。
    @Test
    // 非法 ID、倒置价格、页码、每页上限和价格精度在构造查询时被拒绝。
    void rejectsUnsafePagingIdsAndPriceBounds() {
        // 断言构造单路搜索文本或向量、过滤、排序与分页条件会抛出异常 IllegalArgumentException。
        assertThatThrownBy(() -> new ProductSearchQuery("x", "0", null, null, null, false, 1, 20, List.of()))
                .isInstanceOf(IllegalArgumentException.class);
        // 断言构造单路搜索文本或向量、过滤、排序与分页条件会抛出异常 IllegalArgumentException。
        assertThatThrownBy(() -> new ProductSearchQuery("x", null, null, new BigDecimal("9"),
                new BigDecimal("1"), false, 1, 20, List.of())).isInstanceOf(IllegalArgumentException.class);
        // 断言构造单路搜索文本或向量、过滤、排序与分页条件会抛出异常 IllegalArgumentException。
        assertThatThrownBy(() -> new ProductSearchQuery("x", null, null, null, null, false, -1, 20, List.of()))
                .isInstanceOf(IllegalArgumentException.class);
        // 断言构造单路搜索文本或向量、过滤、排序与分页条件会抛出异常 IllegalArgumentException。
        assertThatThrownBy(() -> new ProductSearchQuery("x", null, null, null, null, false, 1, 101, List.of()))
                .isInstanceOf(IllegalArgumentException.class);
        // 断言构造单路搜索文本或向量、过滤、排序与分页条件会抛出异常 IllegalArgumentException。
        assertThatThrownBy(() -> new ProductSearchQuery("x", null, null, new BigDecimal("1.001"), null,
                false, 1, 20, List.of())).isInstanceOf(IllegalArgumentException.class);
        // 断言构造单路搜索文本或向量、过滤、排序与分页条件会抛出异常 IllegalArgumentException。
        assertThatThrownBy(() -> new ProductSearchQuery("x", "99999999999999999999", null, null, null,
                false, 1, 20, List.of())).isInstanceOf(IllegalArgumentException.class);
    }

    // 注册独立测试用例，验证下述业务约束。
    @Test
    // NaN、浮点溢出、零向量及 null 元素不得进入向量搜索。
    void rejectsNonFiniteVectors() {
        // 断言构造单路搜索文本或向量、过滤、排序与分页条件会抛出异常 IllegalArgumentException。
        assertThatThrownBy(() -> new ProductSearchQuery("", null, null, null, null, false, 1, 20,
                List.of(Double.NaN))).isInstanceOf(IllegalArgumentException.class);
        // 断言构造单路搜索文本或向量、过滤、排序与分页条件会抛出异常 IllegalArgumentException。
        assertThatThrownBy(() -> new ProductSearchQuery("", null, null, null, null, false, 1, 20,
                List.of(Double.MAX_VALUE))).isInstanceOf(IllegalArgumentException.class);
        // 断言构造单路搜索文本或向量、过滤、排序与分页条件会抛出异常 IllegalArgumentException。
        assertThatThrownBy(() -> new ProductSearchQuery("", null, null, null, null, false, 1, 20,
                List.of(0.0, 0.0))).isInstanceOf(IllegalArgumentException.class);
        // 断言构造单路搜索文本或向量、过滤、排序与分页条件会抛出异常 IllegalArgumentException。
        assertThatThrownBy(() -> new ProductSearchQuery("", null, null, null, null, false, 1, 20,
                java.util.Arrays.asList(0.1, null))).isInstanceOf(IllegalArgumentException.class);
    }

    // 注册独立测试用例，验证下述业务约束。
    @Test
    // 关键词长度和 BM25 最大检索窗口在远程调用前受限。
    void boundsTextAndBm25WindowBeforeRemoteCalls() {
        // 断言分页偏移（new ProductSearchQuery("x", null, null, null, null, false, 100, 100, List.of()).offset()）：等于 9900。
        assertThat(new ProductSearchQuery("x", null, null, null, null, false, 100, 100, List.of()).offset())
                .isEqualTo(9900);
        // 断言构造单路搜索文本或向量、过滤、排序与分页条件会抛出异常 IllegalArgumentException。
        assertThatThrownBy(() -> new ProductSearchQuery("x", null, null, null, null, false, 101, 100, List.of()))
                .isInstanceOf(IllegalArgumentException.class);
        // 断言构造单路搜索文本或向量、过滤、排序与分页条件会抛出异常 IllegalArgumentException。
        assertThatThrownBy(() -> new ProductSearchQuery("x".repeat(201), null, null, null, null,
                false, 1, 20, List.of())).isInstanceOf(IllegalArgumentException.class);
    }

    // 注册独立测试用例，验证下述业务约束。
    @Test
    // 向量查询有一百条候选窗口，不能混入文字后静默忽略，并复制输入向量防修改。
    void keepsVectorRecallBoundedAndNeverSilentlyIgnoresText() {
        // 断言构造单路搜索文本或向量、过滤、排序与分页条件会抛出异常 IllegalArgumentException。
        assertThatThrownBy(() -> new ProductSearchQuery("耳机", null, null, null, null, false, 1, 20,
                List.of(0.1, 0.2))).isInstanceOf(IllegalArgumentException.class);
        // 断言构造单路搜索文本或向量、过滤、排序与分页条件会抛出异常 IllegalArgumentException。
        assertThatThrownBy(() -> new ProductSearchQuery("", null, null, null, null, false, 6, 20,
                List.of(0.1, 0.2))).isInstanceOf(IllegalArgumentException.class);
        // 构造 source：可变候选集合，用于构造批量和输入防修改用例，数据由本用例固定。
        var source = new java.util.ArrayList<>(List.of(0.1, 0.2));
        // 构造 query：单路搜索文本或向量、过滤、排序与分页条件，数据由本用例固定。
        var query = new ProductSearchQuery("", null, null, null, null, false, 5, 20, source);
        // 清空调用方持有的可变测试容器，验证查询已防御性复制或复用下一组输入。
        source.clear();
        // 断言向量（query.embedding()）：按顺序恰好包含 0.1, 0.2。
        assertThat(query.embedding()).containsExactly(0.1, 0.2);
    }

    // 注册独立测试用例，验证下述业务约束。
    @Test
    // 排序值仅接受封闭白名单，向量候选必须维持相关性顺序。
    void sortValuesAreAClosedWhitelistAndVectorCandidateOrderCannotBeChanged() {
        // 断言ProductSearchSort.parse(null)：等于 ProductSearchSort.RELEVANCE。
        assertThat(ProductSearchSort.parse(null)).isEqualTo(ProductSearchSort.RELEVANCE);
        // 断言ProductSearchSort.parse(" PRICE_ASC ")：等于 ProductSearchSort.PRICE_ASC。
        assertThat(ProductSearchSort.parse(" PRICE_ASC ")).isEqualTo(ProductSearchSort.PRICE_ASC);
        // 断言ProductSearchSort.parse("price_desc")：等于 ProductSearchSort.PRICE_DESC。
        assertThat(ProductSearchSort.parse("price_desc")).isEqualTo(ProductSearchSort.PRICE_DESC);
        // 断言调用 ProductSearchSort.parse("priceMin;_script")会抛出异常 IllegalArgumentException。
        assertThatThrownBy(() -> ProductSearchSort.parse("priceMin;_script"))
                .isInstanceOf(IllegalArgumentException.class);
        // 断言调用 ProductSearchSort.parse("_score desc")会抛出异常 IllegalArgumentException。
        assertThatThrownBy(() -> ProductSearchSort.parse("_score desc"))
                .isInstanceOf(IllegalArgumentException.class);
        // 断言构造单路搜索文本或向量、过滤、排序与分页条件会抛出异常 IllegalArgumentException。
        assertThatThrownBy(() -> new ProductSearchQuery("", null, null, null, null, false, 1, 20,
                List.of(0.1, 0.2), ProductSearchSort.PRICE_ASC)).isInstanceOf(IllegalArgumentException.class);
    }

    // 注册独立测试用例，验证下述业务约束。
    @Test
    // 下一页判断按从 1 开始的页码与总数计算。
    void computesNextPageUsingOneBasedPageNumbers() {
        // 断言是否还有下一页（new ProductSearchPage(List.of(), 21, true, 1, 20).hasNext()）：为真。
        assertThat(new ProductSearchPage(List.of(), 21, true, 1, 20).hasNext()).isTrue();
        // 断言是否还有下一页（new ProductSearchPage(List.of(), 20, true, 1, 20).hasNext()）：为假。
        assertThat(new ProductSearchPage(List.of(), 20, true, 1, 20).hasNext()).isFalse();
    }
}
