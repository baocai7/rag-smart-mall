// 声明搜索模块的测试包，便于直接组织检索、索引任务和 ES 适配器测试。
package com.example.smartmall.search;

// 引入 JUnit 的 assertEquals，用于注册测试或表达预期结果。
import static org.junit.jupiter.api.Assertions.assertEquals;
// 引入 JUnit 的 assertThrows，用于注册测试或表达预期结果。
import static org.junit.jupiter.api.Assertions.assertThrows;
// 引入 Mockito 的 any，用于模拟依赖或核对交互。
import static org.mockito.ArgumentMatchers.any;
// 引入 Mockito 的 anyMap，用于模拟依赖或核对交互。
import static org.mockito.ArgumentMatchers.anyMap;
// 引入 Mockito 的 mock，用于模拟依赖或核对交互。
import static org.mockito.Mockito.mock;
// 引入 Mockito 的 never，用于模拟依赖或核对交互。
import static org.mockito.Mockito.never;
// 引入 Mockito 的 verify，用于模拟依赖或核对交互。
import static org.mockito.Mockito.verify;
// 引入 Mockito 的 when，用于模拟依赖或核对交互。
import static org.mockito.Mockito.when;

// 引入独立测试部署与索引命名空间前缀。
import com.example.smartmall.bootstrap.config.DeploymentResourceProperties;
// 引入知识索引版本、固定维度和分词器。
import com.example.smartmall.search.infrastructure.KnowledgeSearchIndexProperties;
// 引入知识索引准备和发布别名管理。
import com.example.smartmall.search.infrastructure.KnowledgeSearchIndexProvisioner;
// 引入集合或可选值工具 Map，组织候选、查询条件和测试数据。
import java.util.Map;
// 引入 JUnit 的 Test，用于注册测试或表达预期结果。
import org.junit.jupiter.api.Test;
// 引入Spring Data ES 操作入口。
import org.springframework.data.elasticsearch.core.ElasticsearchOperations;
// 引入物理索引 mapping 和别名操作。
import org.springframework.data.elasticsearch.core.IndexOperations;
// 引入 Spring 的 Document，核对配置、事务、权限或数据访问行为。
import org.springframework.data.elasticsearch.core.document.Document;
// 引入 Spring 的 IndexCoordinates，核对配置、事务、权限或数据访问行为。
import org.springframework.data.elasticsearch.core.mapping.IndexCoordinates;

// 校验知识索引准备不会改写不兼容 mapping 或擅自更换已发布代际。
class KnowledgeSearchIndexProvisionerTests {

    // 把 operations 设为 Mockito 替身，独立控制Spring Data ES 操作入口的返回、故障和调用次数。
    private final ElasticsearchOperations operations = mock(ElasticsearchOperations.class);
    // 把 indices 设为 Mockito 替身，独立控制物理索引 mapping 和别名操作的返回、故障和调用次数。
    private final IndexOperations indices = mock(IndexOperations.class);
    // 用本例的受控依赖组装 provisioner，测试知识索引准备和发布别名管理的实际实现。
    private final KnowledgeSearchIndexProvisioner provisioner = new KnowledgeSearchIndexProvisioner(
            operations, new DeploymentResourceProperties("test", "test", "test", "contract-test"),
            new KnowledgeSearchIndexProperties(1, 2, "standard"));

    // 注册独立测试用例，验证下述业务约束。
    @Test
    // 不兼容知识 mapping 直接拒绝，不能重建、修改、删除或切换别名。
    void rejectsExistingIncompatibleMappingWithoutMutatingIndexOrAlias() {
        // 预设取得指定物理索引操作对象返回 indices，使本例进入指定业务状态。
        when(operations.indexOps(any(IndexCoordinates.class))).thenReturn(indices);
        // 预设检查索引是否存在返回 true，使本例进入指定业务状态。
        when(indices.exists()).thenReturn(true);
        // 预设读取服务器实际 mapping返回 Map.of("dynamic", "strict", "properties", Map.of())，使本例进入指定业务状态。
        when(indices.getMapping()).thenReturn(Map.of("dynamic", "strict", "properties", Map.of()));
        // 断言切换已验证索引的读别名会抛出异常 IllegalStateException。
        assertThrows(IllegalStateException.class, () -> provisioner.switchReadAlias("previous"));
        // 确认没有发生原子创建任务。
        verify(indices, never()).create(anyMap(), any(Document.class));
        // 确认没有发生修改现有 mapping。
        verify(indices, never()).putMapping(any(Document.class));
        // 确认没有发生写下架墓碑或删除测试分块。
        verify(indices, never()).delete();
        // 确认没有发生变更索引别名绑定。
        verify(indices, never()).alias(any());
    }

    // 注册独立测试用例，验证下述业务约束。
    @Test
    // 创建后读取真实 mapping 校验，不能仅信任创建请求中的模板。
    void readsMappingAfterCreatingIndexAndRejectsUnexpectedMapping() {
        // 预设取得指定物理索引操作对象返回 indices，使本例进入指定业务状态。
        when(operations.indexOps(any(IndexCoordinates.class))).thenReturn(indices);
        // 预设检查索引是否存在返回 false，使本例进入指定业务状态。
        when(indices.exists()).thenReturn(false);
        // 预设原子创建任务返回 true，使本例进入指定业务状态。
        when(indices.create(anyMap(), any(Document.class))).thenReturn(true);
        // 预设读取服务器实际 mapping返回 Map.of()，使本例进入指定业务状态。
        when(indices.getMapping()).thenReturn(Map.of());
        // 断言调用 provisioner::provision会抛出异常 IllegalStateException。
        assertThrows(IllegalStateException.class, provisioner::provision);
        // 确认发生读取服务器实际 mapping。
        verify(indices).getMapping();
        // 确认没有发生写下架墓碑或删除测试分块。
        verify(indices, never()).delete();
    }

    // 注册独立测试用例，验证下述业务约束。
    @Test
    // 建索引返回失败时不再回读 mapping 或发布别名。
    void createFailureStopsBeforeMappingRead() {
        // 预设取得指定物理索引操作对象返回 indices，使本例进入指定业务状态。
        when(operations.indexOps(any(IndexCoordinates.class))).thenReturn(indices);
        // 预设检查索引是否存在返回 false，使本例进入指定业务状态。
        when(indices.exists()).thenReturn(false);
        // 预设原子创建任务返回 false，使本例进入指定业务状态。
        when(indices.create(anyMap(), any(Document.class))).thenReturn(false);
        // 断言调用 provisioner::provision会抛出异常 IllegalStateException。
        assertThrows(IllegalStateException.class, provisioner::provision);
        // 确认没有发生读取服务器实际 mapping。
        verify(indices, never()).getMapping();
        // 确认没有发生变更索引别名绑定。
        verify(indices, never()).alias(any());
    }

    // 注册独立测试用例，验证下述业务约束。
    @Test
    // 兼容的现有索引应幂等复用，不能重建或重写 mapping。
    void compatibleExistingIndexDoesNotRecreateOrRewriteMapping() {
        // 预设取得指定物理索引操作对象返回 indices，使本例进入指定业务状态。
        when(operations.indexOps(any(IndexCoordinates.class))).thenReturn(indices);
        // 预设检查索引是否存在返回 false, true，使本例进入指定业务状态。
        when(indices.exists()).thenReturn(false, true);
        // 拦截原子创建任务，在实际调用时按用例设置返回数据或切换状态，复现读取期间的竞态。
        when(indices.create(anyMap(), any(Document.class))).thenAnswer(invocation -> {
            // 保存 mapping：Document，来自调用 invocation.getArgument(1)。
            Document mapping = invocation.getArgument(1);
            // 预设读取服务器实际 mapping返回 mapping，使本例进入指定业务状态。
            when(indices.getMapping()).thenReturn(mapping);
            // 返回 true，作为当前模拟操作是否成功的结果。
            return true;
        });
        // 断言provisioner.provision()等于 provisioner.provision()。
        assertEquals(provisioner.provision(), provisioner.provision());
        // 确认发生原子创建任务。
        verify(indices).create(anyMap(), any(Document.class));
        // 确认没有发生修改现有 mapping。
        verify(indices, never()).putMapping(any(Document.class));
        // 确认没有发生变更索引别名绑定。
        verify(indices, never()).alias(any());
    }

    // 注册独立测试用例，验证下述业务约束。
    @Test
    // 别名切换不能解除不属于当前知识命名空间的索引绑定。
    void refusesToRemoveAnIndexOutsideItsNamespace() {
        // 预设取得指定物理索引操作对象返回 indices，使本例进入指定业务状态。
        when(operations.indexOps(any(IndexCoordinates.class))).thenReturn(indices);
        // 预设检查索引是否存在返回 true，使本例进入指定业务状态。
        when(indices.exists()).thenReturn(true);
        // 预设读取服务器实际 mapping返回 Map.of("dynamic", "strict", "properties", Map.of( "chunkId", Map.of("type", "keyword"), "sourceId", Map.of("type", "keyword"), "versionId", Map.of("t…，使本例进入指定业务状态。
        when(indices.getMapping()).thenReturn(Map.of("dynamic", "strict", "properties", Map.of(
                "chunkId", Map.of("type", "keyword"), "sourceId", Map.of("type", "keyword"),
                "versionId", Map.of("type", "keyword"), "productId", Map.of("type", "keyword"),
                "contentHash", Map.of("type", "keyword"), "pageFrom", Map.of("type", "integer"),
                "pageTo", Map.of("type", "integer"), "content", Map.of("type", "text", "analyzer", "standard"),
                "embedding", Map.of("type", "dense_vector", "dims", 2, "index", true,
                        "similarity", "cosine", "index_options", Map.of("type", "hnsw", "m", 16,
                                "ef_construction", 100)))));
        // 断言切换已验证索引的读别名会抛出异常 IllegalArgumentException。
        assertThrows(IllegalArgumentException.class,
                () -> provisioner.switchReadAlias("unrelated_index"));
        // 确认没有发生变更索引别名绑定。
        verify(indices, never()).alias(any());
    }

    // 注册独立测试用例，验证下述业务约束。
    @Test
    // 文档任务不能替换已有知识读代际，也不能删除旧代。
    void documentJobCannotReplaceAnExistingAliasGeneration() {
        // 预设取得指定物理索引操作对象返回 indices，使本例进入指定业务状态。
        when(operations.indexOps(any(IndexCoordinates.class))).thenReturn(indices);
        // 预设读取别名当前全部物理目标返回 Map.of("contract-test_knowledge_chunk_v2", java.util.Set.of())，使本例进入指定业务状态。
        when(indices.getAliases("contract-test_knowledge_active"))
                .thenReturn(Map.of("contract-test_knowledge_chunk_v2", java.util.Set.of()));
        // 断言仅在安全首次引导时初始化读别名会抛出异常 IllegalStateException。
        assertThrows(IllegalStateException.class,
                () -> provisioner.ensureReadAlias("contract-test_knowledge_chunk_v1"));
        // 确认没有发生变更索引别名绑定。
        verify(indices, never()).alias(any());
        // 确认没有发生写下架墓碑或删除测试分块。
        verify(indices, never()).delete();
    }

    // 注册独立测试用例，验证下述业务约束。
    @Test
    // 读别名已准确指向目标代时直接幂等返回，不执行变更。
    void existingCorrectAliasIsIdempotentWithoutMutations() {
        // 预设取得指定物理索引操作对象返回 indices，使本例进入指定业务状态。
        when(operations.indexOps(any(IndexCoordinates.class))).thenReturn(indices);
        // 预设读取别名当前全部物理目标返回 Map.of("contract-test_knowledge_chunk_v1", java.util.Set.of())，使本例进入指定业务状态。
        when(indices.getAliases("contract-test_knowledge_active"))
                .thenReturn(Map.of("contract-test_knowledge_chunk_v1", java.util.Set.of()));
        // 断言provisioner.ensureReadAlias("contract-test_knowledge_chunk_v1")等于 provisioner.configuredContract()。
        assertEquals(provisioner.configuredContract(),
                provisioner.ensureReadAlias("contract-test_knowledge_chunk_v1"));
        // 确认没有发生变更索引别名绑定。
        verify(indices, never()).alias(any());
    }
}
