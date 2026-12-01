// 声明搜索模块的测试包，便于直接组织检索、索引任务和 ES 适配器测试。
package com.example.smartmall.search;

// 引入 JUnit 的 assertEquals，用于注册测试或表达预期结果。
import static org.junit.jupiter.api.Assertions.assertEquals;
// 引入 JUnit 的 assertThrows，用于注册测试或表达预期结果。
import static org.junit.jupiter.api.Assertions.assertThrows;

// 引入知识索引版本、向量维度和分词器契约。
import com.example.smartmall.search.domain.KnowledgeSearchIndexContract;
// 引入 JUnit 的 Test，用于注册测试或表达预期结果。
import org.junit.jupiter.api.Test;

// 校验知识物理索引和读别名命名，以及向量维度和命名空间边界。
class KnowledgeSearchIndexContractTests {

    // 注册独立测试用例，验证下述业务约束。
    @Test
    // 知识物理索引包含代际版本，读别名保持稳定。
    void namesPhysicalIndexAndReadAliasByVersion() {
        // 构造 contract：知识索引版本、向量维度和分词器契约，数据由本用例固定。
        KnowledgeSearchIndexContract contract =
                new KnowledgeSearchIndexContract("smart-mall-dev", 3, 1024, "standard");
        // 断言带代际的物理索引名（contract.physicalIndexName()）等于 "smart-mall-dev_knowledge_chunk_v3"。
        assertEquals("smart-mall-dev_knowledge_chunk_v3", contract.physicalIndexName());
        // 断言稳定读别名（contract.readAlias()）等于 "smart-mall-dev_knowledge_active"。
        assertEquals("smart-mall-dev_knowledge_active", contract.readAlias());
    }

    // 注册独立测试用例，验证下述业务约束。
    @Test
    // 知识向量维度未锁定时不能构造正式索引契约。
    void provisioningCannotStartWithoutLockedDimension() {
        // 断言构造知识索引版本、向量维度和分词器契约会抛出异常 IllegalArgumentException。
        assertThrows(IllegalArgumentException.class,
                () -> new KnowledgeSearchIndexContract("smart-mall-dev", 1, null, "standard"));
    }

    // 注册独立测试用例，验证下述业务约束。
    @Test
    // 命名空间前缀必须符合安全的 ES 索引命名规则。
    void rejectsUnsafeIndexPrefix() {
        // 断言构造知识索引版本、向量维度和分词器契约会抛出异常 IllegalArgumentException。
        assertThrows(IllegalArgumentException.class,
                () -> new KnowledgeSearchIndexContract("Smart Mall", 1, 1024, "standard"));
    }
}
