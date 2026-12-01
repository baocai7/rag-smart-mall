// 声明搜索模块的测试包，便于直接组织检索、索引任务和 ES 适配器测试。
package com.example.smartmall.search;

// 引入 JUnit 的 assertEquals，用于注册测试或表达预期结果。
import static org.junit.jupiter.api.Assertions.assertEquals;
// 引入 JUnit 的 assertThrows，用于注册测试或表达预期结果。
import static org.junit.jupiter.api.Assertions.assertThrows;
// 引入 Mockito 的 any，用于模拟依赖或核对交互。
import static org.mockito.ArgumentMatchers.any;
// 引入 Mockito 的 doThrow，用于模拟依赖或核对交互。
import static org.mockito.Mockito.doThrow;
// 引入 Mockito 的 inOrder，用于模拟依赖或核对交互。
import static org.mockito.Mockito.inOrder;
// 引入 Mockito 的 mock，用于模拟依赖或核对交互。
import static org.mockito.Mockito.mock;
// 引入 Mockito 的 never，用于模拟依赖或核对交互。
import static org.mockito.Mockito.never;
// 引入 Mockito 的 verify，用于模拟依赖或核对交互。
import static org.mockito.Mockito.verify;
// 引入 Mockito 的 when，用于模拟依赖或核对交互。
import static org.mockito.Mockito.when;

// 引入 KnowledgePublishService，作为本测试使用的业务类型或辅助工具。
import com.example.smartmall.search.application.KnowledgePublishService;
// 引入正文与 SHA-256 绑定的知识分块及向量。
import com.example.smartmall.search.domain.KnowledgeIndexDocument;
// 引入同一知识版本的精确分块快照。
import com.example.smartmall.search.domain.KnowledgeIndexSnapshot;
// 引入 KnowledgeIndexStore，作为本测试使用的业务类型或辅助工具。
import com.example.smartmall.search.domain.KnowledgeIndexStore;
// 引入知识索引版本、向量维度和分词器契约。
import com.example.smartmall.search.domain.KnowledgeSearchIndexContract;
// 引入知识索引准备和发布别名管理。
import com.example.smartmall.search.infrastructure.KnowledgeSearchIndexProvisioner;
// 引入集合或可选值工具 List，组织候选、查询条件和测试数据。
import java.util.List;
// 引入 JUnit 的 Test，用于注册测试或表达预期结果。
import org.junit.jupiter.api.Test;

// 校验知识索引发布前再次回读验证，核验失败时不得切换读别名。
class KnowledgePublishServiceTests {

    // 把 provisioner 设为 Mockito 替身，独立控制知识索引准备和发布别名管理的返回、故障和调用次数。
    private final KnowledgeSearchIndexProvisioner provisioner = mock(KnowledgeSearchIndexProvisioner.class);
    // 把 store 设为 Mockito 替身，独立控制KnowledgeIndexStore的返回、故障和调用次数。
    private final KnowledgeIndexStore store = mock(KnowledgeIndexStore.class);
    // 用本例的受控依赖组装 service，测试KnowledgePublishService的实际实现。
    private final KnowledgePublishService service = new KnowledgePublishService(provisioner, store);
    // 构造 contract：知识索引版本、向量维度和分词器契约，数据由本用例固定。
    private final KnowledgeSearchIndexContract contract =
            new KnowledgeSearchIndexContract("test", 1, 2, "standard");
    // 构造 snapshot：同一知识版本的精确分块快照，数据由本用例固定。
    private final KnowledgeIndexSnapshot snapshot = new KnowledgeIndexSnapshot(List.of(document()));

    // 注册独立测试用例，验证下述业务约束。
    @Test
    // 发布必须紧邻别名切换前再次核验快照，防止使用过期写入收据。
    void verifiesImmediatelyBeforeSwitchingAlias() {
        // 预设读取部署索引契约返回 contract，使本例进入指定业务状态。
        when(provisioner.configuredContract()).thenReturn(contract);
        // 预设切换已验证索引的读别名返回 contract，使本例进入指定业务状态。
        when(provisioner.switchReadAlias("test_knowledge_chunk_v0" )).thenReturn(contract);
        // 执行再次核验快照并发布知识读别名并保存published，后续核对真实返回字段与当前场景预期。
        var published = service.publishVerified(contract, snapshot, "test_knowledge_chunk_v0");
        // 断言稳定读别名（published.readAlias()）等于 contract.readAlias()。
        assertEquals(contract.readAlias(), published.readAlias());
        // 建立跨依赖调用顺序校验器，确保授权、远程变更和确认的先后关系。
        var order = inOrder(store, provisioner);
        // 按顺序确认回读核验索引完整性。
        order.verify(store).verify(contract, snapshot);
        // 按顺序确认切换已验证索引的读别名。
        order.verify(provisioner).switchReadAlias("test_knowledge_chunk_v0");
    }

    // 注册独立测试用例，验证下述业务约束。
    @Test
    // 发布前回读失败时禁止切换知识读别名。
    void verificationFailureCannotSwitchAlias() {
        // 预设读取部署索引契约返回 contract，使本例进入指定业务状态。
        when(provisioner.configuredContract()).thenReturn(contract);
        // 确认发生回读核验索引完整性。
        doThrow(new IllegalStateException("verification failed")).when(store).verify(any(), any());
        // 断言再次核验快照并发布知识读别名会抛出异常 IllegalStateException。
        assertThrows(IllegalStateException.class,
                () -> service.publishVerified(contract, snapshot, "test_knowledge_chunk_v0"));
        // 确认没有发生切换已验证索引的读别名。
        verify(provisioner, never()).switchReadAlias(any());
    }

    // 注册独立测试用例，验证下述业务约束。
    @Test
    // 当前部署契约与收据契约不一致时不得核验或发布旧索引。
    void contractMismatchCannotVerifyOrSwitch() {
        // 预设读取部署索引契约返回 new KnowledgeSearchIndexContract("test", 2, 2, "standard")，使本例进入指定业务状态。
        when(provisioner.configuredContract()).thenReturn(
                new KnowledgeSearchIndexContract("test", 2, 2, "standard"));
        // 断言再次核验快照并发布知识读别名会抛出异常 IllegalArgumentException。
        assertThrows(IllegalArgumentException.class,
                () -> service.publishVerified(contract, snapshot, null));
        // 确认  完全未被调用，证明在前置失败处已停止后续依赖访问。
        verifyNoInteractionsForStore();
    }

    // 注册独立测试用例，验证下述业务约束。
    @Test
    // 发布契约和快照都必须存在，缺任一输入直接拒绝。
    void nullPublishInputIsRejected() {
        // 断言再次核验快照并发布知识读别名会抛出异常 IllegalArgumentException。
        assertThrows(IllegalArgumentException.class, () -> service.publishVerified(null, snapshot, null));
        // 断言再次核验快照并发布知识读别名会抛出异常 IllegalArgumentException。
        assertThrows(IllegalArgumentException.class, () -> service.publishVerified(contract, null, null));
    }

    // 确认契约不匹配时不会调用知识仓储回读核验。
    private void verifyNoInteractionsForStore() {
        // 确认没有发生回读核验索引完整性。
        verify(store, never()).verify(any(), any()); }

    // 构造合法测试索引文档，明确正文、哈希、向量及业务版本，避免依赖真实模型。
    private KnowledgeIndexDocument document() {
        // 固定 content 的测试输入为 "商品发布前核验"，保证边界条件可重复。
        String content = "商品发布前核验";
        // 返回构造正文与 SHA-256 绑定的知识分块及向量得到的测试数据或业务结果。
        return new KnowledgeIndexDocument("1", "2", null, 1, null, null,
                KnowledgeIndexDocument.sha256(content), content, List.of(0.1, 0.2));
    }
}
