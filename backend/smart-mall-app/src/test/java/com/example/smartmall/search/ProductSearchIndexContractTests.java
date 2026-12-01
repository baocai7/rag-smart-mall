// 声明搜索模块的测试包，便于直接组织检索、索引任务和 ES 适配器测试。
package com.example.smartmall.search;

// 引入 AssertJ 的 assertThat，用于流式结果断言。
import static org.assertj.core.api.Assertions.assertThat;
// 引入 AssertJ 的 assertThatIllegalArgumentException，用于流式结果断言。
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
// 引入 AssertJ 的 assertThatIllegalStateException，用于流式结果断言。
import static org.assertj.core.api.Assertions.assertThatIllegalStateException;

// 引入商品索引命名空间、物理代际和向量维度契约。
import com.example.smartmall.search.domain.ProductSearchIndexContract;
// 引入 JUnit 的 Test，用于注册测试或表达预期结果。
import org.junit.jupiter.api.Test;

// 校验商品物理索引与读别名规则，未锁定向量维度时禁止正式建索引。
class ProductSearchIndexContractTests {

    // 注册独立测试用例，验证下述业务约束。
    @Test
    // 商品物理索引按版本命名，读别名稳定不变，已配置维度标记为锁定。
    void derivesVersionedPhysicalIndexAndStableReadAlias() {
        // 构造 contract：商品索引命名空间、物理代际和向量维度契约，数据由本用例固定。
        ProductSearchIndexContract contract =
                new ProductSearchIndexContract("smart-mall-dev", 1, 1024);

        // 断言带代际的物理索引名（contract.physicalIndexName()）：等于 "smart-mall-dev_product_v1"。
        assertThat(contract.physicalIndexName()).isEqualTo("smart-mall-dev_product_v1");
        // 断言稳定读别名（contract.readAlias()）：等于 "smart-mall-dev_product_read"。
        assertThat(contract.readAlias()).isEqualTo("smart-mall-dev_product_read");
        // 断言向量维度已锁定标记（contract.embeddingDimensionLocked()）：为真。
        assertThat(contract.embeddingDimensionLocked()).isTrue();
    }

    // 注册独立测试用例，验证下述业务约束。
    @Test
    // OQ-02 向量维度未确定时只允许保留契约，禁止正式建索引。
    void missingDimensionBlocksFormalProvisioningUntilOq02IsClosed() {
        // 构造 contract：商品索引命名空间、物理代际和向量维度契约，数据由本用例固定。
        ProductSearchIndexContract contract =
                new ProductSearchIndexContract("smart-mall-dev", 1, null);

        // 断言向量维度已锁定标记（contract.embeddingDimensionLocked()）：为假。
        assertThat(contract.embeddingDimensionLocked()).isFalse();
        // 断言调用 contract::requireProvisionable会抛出预期异常。
        assertThatIllegalStateException()
                .isThrownBy(contract::requireProvisionable)
                .withMessageContaining("OQ-02");
    }

    // 注册独立测试用例，验证下述业务约束。
    @Test
    // 非法 ES 前缀、非正代际或维度不能构造商品索引契约。
    void rejectsUnsafeNamesAndVersions() {
        // 断言构造商品索引命名空间、物理代际和向量维度契约会抛出预期异常。
        assertThatIllegalArgumentException()
                .isThrownBy(() -> new ProductSearchIndexContract("Smart Mall", 1, 1024));
        // 断言构造商品索引命名空间、物理代际和向量维度契约会抛出预期异常。
        assertThatIllegalArgumentException()
                .isThrownBy(() -> new ProductSearchIndexContract("smart-mall-dev", 0, 1024));
        // 断言构造商品索引命名空间、物理代际和向量维度契约会抛出预期异常。
        assertThatIllegalArgumentException()
                .isThrownBy(() -> new ProductSearchIndexContract("smart-mall-dev", 1, 0));
    }
}
