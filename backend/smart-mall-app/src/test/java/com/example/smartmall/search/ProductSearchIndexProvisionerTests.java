// 声明搜索模块的测试包，便于直接组织检索、索引任务和 ES 适配器测试。
package com.example.smartmall.search;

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
// 引入商品索引版本、固定维度和中文分词策略。
import com.example.smartmall.search.infrastructure.ProductSearchIndexProperties;
// 引入商品物理索引准备和读别名管理。
import com.example.smartmall.search.infrastructure.ProductSearchIndexProvisioner;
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

// 校验商品索引准备的维度门槛、mapping 兼容性和命名空间隔离。
class ProductSearchIndexProvisionerTests {

    // 把 operations 设为 Mockito 替身，独立控制Spring Data ES 操作入口的返回、故障和调用次数。
    private final ElasticsearchOperations operations = mock(ElasticsearchOperations.class);
    // 把 indices 设为 Mockito 替身，独立控制物理索引 mapping 和别名操作的返回、故障和调用次数。
    private final IndexOperations indices = mock(IndexOperations.class);
    // 用本例的受控依赖组装 provisioner，测试商品物理索引准备和读别名管理的实际实现。
    private final ProductSearchIndexProvisioner provisioner = new ProductSearchIndexProvisioner(
            operations, new DeploymentResourceProperties("test", "test", "test", "contract-test"),
            new ProductSearchIndexProperties(1, 2, "ik_smart"));

    // 注册独立测试用例，验证下述业务约束。
    @Test
    // 向量维度未锁定时，准备索引不得访问 ES。
    void refusesProvisioningUntilEmbeddingDimensionIsLocked() {
        // 用本例的受控依赖组装 unconfigured，测试商品物理索引准备和读别名管理的实际实现。
        var unconfigured = new ProductSearchIndexProvisioner(operations,
                new DeploymentResourceProperties("test", "test", "test", "contract-test"),
                new ProductSearchIndexProperties(1, null, "ik_smart"));
        // 断言调用 unconfigured::provision会抛出异常 IllegalStateException。
        assertThrows(IllegalStateException.class, unconfigured::provision);
        // 确认没有发生取得指定物理索引操作对象。
        verify(operations, never()).indexOps(any(IndexCoordinates.class));
    }

    // 注册独立测试用例，验证下述业务约束。
    @Test
    // 商品已有 mapping 不兼容时拒绝准备，不创建、不改写或切别名。
    void rejectsExistingIncompatibleMappingWithoutMutatingIt() {
        // 预设取得指定物理索引操作对象返回 indices，使本例进入指定业务状态。
        when(operations.indexOps(any(IndexCoordinates.class))).thenReturn(indices);
        // 预设检查索引是否存在返回 true，使本例进入指定业务状态。
        when(indices.exists()).thenReturn(true);
        // 预设读取服务器实际 mapping返回 Map.of("dynamic", "strict", "properties", Map.of())，使本例进入指定业务状态。
        when(indices.getMapping()).thenReturn(Map.of("dynamic", "strict", "properties", Map.of()));
        // 断言调用 provisioner::provision会抛出异常 IllegalStateException。
        assertThrows(IllegalStateException.class, provisioner::provision);
        // 确认没有发生原子创建任务。
        verify(indices, never()).create(anyMap(), any(Document.class));
        // 确认没有发生修改现有 mapping。
        verify(indices, never()).putMapping(any(Document.class));
        // 确认没有发生变更索引别名绑定。
        verify(indices, never()).alias(any());
    }

    // 注册独立测试用例，验证下述业务约束。
    @Test
    // 商品别名切换不能把知识索引当作本命名空间旧代移除。
    void refusesPreviousIndexOutsideProductNamespace() {
        // 预设取得指定物理索引操作对象返回 indices，使本例进入指定业务状态。
        when(operations.indexOps(any(IndexCoordinates.class))).thenReturn(indices);
        // 预设检查索引是否存在返回 false，使本例进入指定业务状态。
        when(indices.exists()).thenReturn(false);
        // 拦截原子创建任务，在实际调用时按用例设置返回数据或切换状态，复现读取期间的竞态。
        when(indices.create(anyMap(), any(Document.class))).thenAnswer(invocation -> {
            // 预设读取服务器实际 mapping返回 invocation.getArgument(1)，使本例进入指定业务状态。
            when(indices.getMapping()).thenReturn(invocation.getArgument(1));
            // 返回 true，作为当前模拟操作是否成功的结果。
            return true;
        });
        // 断言切换已验证索引的读别名会抛出异常 IllegalArgumentException。
        assertThrows(IllegalArgumentException.class, () -> provisioner.switchReadAlias("knowledge_chunk_v2"));
        // 确认没有发生变更索引别名绑定。
        verify(indices, never()).alias(any());
    }
}
