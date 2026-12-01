// 声明搜索模块的测试包，便于直接组织检索、索引任务和 ES 适配器测试。
package com.example.smartmall.search;

// 引入 AssertJ 的 assertThat，用于流式结果断言。
import static org.assertj.core.api.Assertions.assertThat;
// 引入 AssertJ 的 assertThatThrownBy，用于流式结果断言。
import static org.assertj.core.api.Assertions.assertThatThrownBy;
// 引入 Mockito 的 mock，用于模拟依赖或核对交互。
import static org.mockito.Mockito.mock;
// 引入 Mockito 的 verify，用于模拟依赖或核对交互。
import static org.mockito.Mockito.verify;
// 引入 Mockito 的 when，用于模拟依赖或核对交互。
import static org.mockito.Mockito.when;
// 引入 Mockito 的 verifyNoInteractions，用于模拟依赖或核对交互。
import static org.mockito.Mockito.verifyNoInteractions;

// 引入当前 SQL 商品公开字段、SKU 与属性投影。
import com.example.smartmall.catalog.application.CatalogProductIndexView;
// 引入向量模型客户端。
import com.example.smartmall.embedding.domain.EmbeddingClient;
// 引入输入批次位置与合成浮点向量。
import com.example.smartmall.embedding.domain.EmbeddingVector;
// 引入商品公开字段与向量文档组装器。
import com.example.smartmall.search.application.ProductIndexAssembler;
// 引入 BigDecimal，支持测试所需的标准库操作。
import java.math.BigDecimal;
// 引入 LocalDateTime 表达测试日期、UTC 时间或可控期限。
import java.time.LocalDateTime;
// 引入集合或可选值工具 List，组织候选、查询条件和测试数据。
import java.util.List;
// 引入集合或可选值工具 Map，组织候选、查询条件和测试数据。
import java.util.Map;
// 引入 JUnit 的 Test，用于注册测试或表达预期结果。
import org.junit.jupiter.api.Test;

// 校验仅用公开在售商品字段组装索引，并检查 SKU 汇总和向量批次。
class ProductIndexAssemblerTests {

    // 把 embeddingClient 设为 Mockito 替身，独立控制向量模型客户端的返回、故障和调用次数。
    private final EmbeddingClient embeddingClient = mock(EmbeddingClient.class);
    // 用本例的受控依赖组装 assembler，测试商品公开字段与向量文档组装器的实际实现。
    private final ProductIndexAssembler assembler = new ProductIndexAssembler(embeddingClient);

    // 注册独立测试用例，验证下述业务约束。
    @Test
    // 索引只组装公开在售字段，SKU 稳定排序并正确汇总最小/最大价格和库存。
    void assemblesOnlyPublicOnSaleFieldsAndStableSkuSummary() {
        // 保存 product：生成带公开字段、两个 SKU、价格、库存和指定上下架状态的 SQL 商品视图。
        var product = product("ON_SALE");
        // 预设为查询或商品正文生成向量返回 List.of(new EmbeddingVector(0, List.of(0.1, 0.2)))，使本例进入指定业务状态。
        when(embeddingClient.embed(List.of("耳机\n降噪\n主动降噪 长续航\n纯文本说明")))
                .thenReturn(List.of(new EmbeddingVector(0, List.of(0.1, 0.2))));

        // 执行从当前公开字段与模型向量组装索引并保存document，后续核对真实返回字段与当前场景预期。
        var document = assembler.assemble(product, 2);

        // 断言商品标识（document.productId()）：等于 "100"。
        assertThat(document.productId()).isEqualTo("100");
        // 断言商品最低价（document.priceMin()）：数值等于 "99.00"。
        assertThat(document.priceMin()).isEqualByComparingTo("99.00");
        // 断言商品最高价（document.priceMax()）：数值等于 "199.00"。
        assertThat(document.priceMax()).isEqualByComparingTo("199.00");
        // 断言库存可售标记（document.stockAvailable()）：为真。
        assertThat(document.stockAvailable()).isTrue();
        // 断言按 ID 稳定排列的 SKU 摘要（document.skuSummaries()）所提取的 "skuId"：按顺序恰好包含 "2", "3"。
        assertThat(document.skuSummaries()).extracting("skuId").containsExactly("2", "3");
        // 断言公开属性（document.attributes()）所提取的 "code"：按顺序恰好包含 "material"。
        assertThat(document.attributes()).extracting("code").containsExactly("material");
        // 确认发生为查询或商品正文生成向量。
        verify(embeddingClient).embed(List.of("耳机\n降噪\n主动降噪 长续航\n纯文本说明"));
    }

    // 注册独立测试用例，验证下述业务约束。
    @Test
    // 草稿商品在模型调用前被拒绝，避免泄露未公开内容或消耗模型额度。
    void rejectsDraftBeforeCallingEmbeddingProvider() {
        // 断言从当前公开字段与模型向量组装索引会抛出异常 IllegalArgumentException。
        assertThatThrownBy(() -> assembler.assemble(product("DRAFT"), 2))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("ON_SALE");
        // 确认 embeddingClient 完全未被调用，证明在前置失败处已停止后续依赖访问。
        verifyNoInteractions(embeddingClient);
    }

    // 注册独立测试用例，验证下述业务约束。
    @Test
    // 模型返回空批次或错误维度时不能组装索引文档。
    void rejectsUnexpectedEmbeddingBatchOrDimension() {
        // 预设为查询或商品正文生成向量返回 List.of()，使本例进入指定业务状态。
        when(embeddingClient.embed(org.mockito.ArgumentMatchers.anyList())).thenReturn(List.of());
        // 断言从当前公开字段与模型向量组装索引会抛出异常 IllegalStateException。
        assertThatThrownBy(() -> assembler.assemble(product("ON_SALE"), 2))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("embedding batch");
        // 预设为查询或商品正文生成向量返回 List.of(new EmbeddingVector(0, List.of(0.1)))，使本例进入指定业务状态。
        when(embeddingClient.embed(org.mockito.ArgumentMatchers.anyList()))
                .thenReturn(List.of(new EmbeddingVector(0, List.of(0.1))));
        // 断言从当前公开字段与模型向量组装索引会抛出异常 IllegalStateException。
        assertThatThrownBy(() -> assembler.assemble(product("ON_SALE"), 2))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("embedding batch");
    }

    // 生成带公开字段、两个 SKU、价格、库存和指定上下架状态的 SQL 商品视图。
    private static CatalogProductIndexView product(String status) {
        // 返回构造当前 SQL 商品公开字段、SKU 与属性投影得到的测试数据或业务结果。
        return new CatalogProductIndexView(100, "P-100", "耳机", "降噪", 9L, "声场", 7,
                List.of("7"), List.of("主动降噪", "长续航"), "纯文本说明", List.of(
                new CatalogProductIndexView.Attribute("material", "材质", "铝")), List.of(
                new CatalogProductIndexView.Sku(3, "SKU-B", new BigDecimal("199.00"),
                        Map.of("颜色", "黑"), 0),
                new CatalogProductIndexView.Sku(2, "SKU-A", new BigDecimal("99.00"),
                        Map.of("颜色", "白"), 4)), status, 4,
                LocalDateTime.of(2026, 10, 12, 12, 0));
    }
}
