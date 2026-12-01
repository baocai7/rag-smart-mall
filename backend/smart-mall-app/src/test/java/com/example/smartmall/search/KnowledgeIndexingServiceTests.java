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
// 引入 Mockito 的 verifyNoInteractions，用于模拟依赖或核对交互。
import static org.mockito.Mockito.verifyNoInteractions;
// 引入 Mockito 的 when，用于模拟依赖或核对交互。
import static org.mockito.Mockito.when;

// 引入 KnowledgeIndexingService，作为本测试使用的业务类型或辅助工具。
import com.example.smartmall.search.application.KnowledgeIndexingService;
// 引入正文与 SHA-256 绑定的知识分块及向量。
import com.example.smartmall.search.domain.KnowledgeIndexDocument;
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

// 校验知识分块先写入后核验的流程及发布前的输入完整性检查。
class KnowledgeIndexingServiceTests {

    // 把 provisioner 设为 Mockito 替身，独立控制知识索引准备和发布别名管理的返回、故障和调用次数。
    private final KnowledgeSearchIndexProvisioner provisioner = mock(KnowledgeSearchIndexProvisioner.class);
    // 把 store 设为 Mockito 替身，独立控制KnowledgeIndexStore的返回、故障和调用次数。
    private final KnowledgeIndexStore store = mock(KnowledgeIndexStore.class);
    // 用本例的受控依赖组装 service，测试KnowledgeIndexingService的实际实现。
    private final KnowledgeIndexingService service = new KnowledgeIndexingService(provisioner, store);
    // 构造 contract：知识索引版本、向量维度和分词器契约，数据由本用例固定。
    private final KnowledgeSearchIndexContract contract =
            new KnowledgeSearchIndexContract("test", 1, 2, "standard");

    // 注册独立测试用例，验证下述业务约束。
    @Test
    // 先写入再回读核验，索引服务只给收据而不切换读别名。
    void verifiesOnlyAfterSuccessfulWriteAndNeverPublishes() {
        // 预设读取部署索引契约返回 contract，使本例进入指定业务状态。
        when(provisioner.configuredContract()).thenReturn(contract);
        // 预设准备并验证物理索引返回 contract，使本例进入指定业务状态。
        when(provisioner.provision()).thenReturn(contract);
        // 断言已核验分块数（service.writeAndVerify(List.of(document(1, "2", List.of(0.1, 0.2)))).chunkCount()）等于 1。
        assertEquals(1, service.writeAndVerify(List.of(document(1, "2", List.of(0.1, 0.2)))).chunkCount());
        // 建立跨依赖调用顺序校验器，确保授权、远程变更和确认的先后关系。
        var order = inOrder(store);
        // 按顺序确认写入并回读核验商品或知识索引。
        order.verify(store).write(any(), any());
        // 按顺序确认回读核验索引完整性。
        order.verify(store).verify(any(), any());
        // 确认没有发生切换已验证索引的读别名。
        verify(provisioner, never()).switchReadAlias(any());
    }

    // 注册独立测试用例，验证下述业务约束。
    @Test
    // 写入失败后不得继续核验或返回完成收据。
    void writeFailurePreventsVerificationAndReceipt() {
        // 预设读取部署索引契约返回 contract，使本例进入指定业务状态。
        when(provisioner.configuredContract()).thenReturn(contract);
        // 预设准备并验证物理索引返回 contract，使本例进入指定业务状态。
        when(provisioner.provision()).thenReturn(contract);
        // 使指定依赖调用抛出测试故障，核对异常不会被当成成功或泄露私有详情。
        doThrow(new IllegalStateException("write failed")).when(store).write(any(), any());
        // 断言先写入知识分块再回读核验会抛出异常 IllegalStateException。
        assertThrows(IllegalStateException.class,
                () -> service.writeAndVerify(List.of(document(1, "2", List.of(0.1, 0.2)))));
        // 确认没有发生回读核验索引完整性。
        verify(store, never()).verify(any(), any());
    }

    // 注册独立测试用例，验证下述业务约束。
    @Test
    // 回读核验失败后不得返回成功收据，也不得发布。
    void verificationFailurePreventsReceipt() {
        // 预设读取部署索引契约返回 contract，使本例进入指定业务状态。
        when(provisioner.configuredContract()).thenReturn(contract);
        // 预设准备并验证物理索引返回 contract，使本例进入指定业务状态。
        when(provisioner.provision()).thenReturn(contract);
        // 确认发生回读核验索引完整性。
        doThrow(new IllegalStateException("verification failed")).when(store).verify(any(), any());
        // 断言先写入知识分块再回读核验会抛出异常 IllegalStateException。
        assertThrows(IllegalStateException.class,
                () -> service.writeAndVerify(List.of(document(1, "2", List.of(0.1, 0.2)))));
        // 确认没有发生切换已验证索引的读别名。
        verify(provisioner, never()).switchReadAlias(any());
    }

    // 注册独立测试用例，验证下述业务约束。
    @Test
    // 向量维度不匹配时不得准备索引或写入文档。
    void dimensionMismatchStopsBeforeProvisioningOrWrite() {
        // 预设读取部署索引契约返回 contract，使本例进入指定业务状态。
        when(provisioner.configuredContract()).thenReturn(contract);
        // 断言先写入知识分块再回读核验会抛出异常 IllegalArgumentException。
        assertThrows(IllegalArgumentException.class,
                () -> service.writeAndVerify(List.of(document(1, "2", List.of(0.1)))));
        // 确认没有发生准备并验证物理索引。
        verify(provisioner, never()).provision();
        // 确认 store 完全未被调用，证明在前置失败处已停止后续依赖访问。
        verifyNoInteractions(store);
    }

    // 注册独立测试用例，验证下述业务约束。
    @Test
    // 重复分块、混合版本或不完整编号在访问索引前被拒绝。
    void duplicateOrMixedChunksStopBeforeIndexAccess() {
        // 保存 first：构造合法测试索引文档，明确正文、哈希、向量及业务版本，避免依赖真实模型。
        var first = document(1, "2", List.of(0.1, 0.2));
        // 断言先写入知识分块再回读核验会抛出异常 IllegalArgumentException。
        assertThrows(IllegalArgumentException.class, () -> service.writeAndVerify(List.of(first, first)));
        // 断言先写入知识分块再回读核验会抛出异常 IllegalArgumentException。
        assertThrows(IllegalArgumentException.class,
                () -> service.writeAndVerify(List.of(first, document(2, "3", List.of(0.1, 0.2)))));
        // 断言先写入知识分块再回读核验会抛出异常 IllegalArgumentException。
        assertThrows(IllegalArgumentException.class,
                () -> service.writeAndVerify(List.of(document(2, "2", List.of(0.1, 0.2)))));
        // 确认 provisioner, store 完全未被调用，证明在前置失败处已停止后续依赖访问。
        verifyNoInteractions(provisioner, store);
    }

    // 注册独立测试用例，验证下述业务约束。
    @Test
    // 页码倒置、正文哈希错误、NaN 或零向量不能形成可写知识分块。
    void invalidContentHashPagesAndVectorsAreRejectedBeforeWrite() {
        // 固定 content 的测试输入为 "商品说明"，保证边界条件可重复。
        String content = "商品说明";
        // 断言构造正文与 SHA-256 绑定的知识分块及向量会抛出异常 IllegalArgumentException。
        assertThrows(IllegalArgumentException.class, () -> new KnowledgeIndexDocument("1", "2", null,
                1, 2, 1, KnowledgeIndexDocument.sha256(content), content, List.of(0.1, 0.2)));
        // 断言构造正文与 SHA-256 绑定的知识分块及向量会抛出异常 IllegalArgumentException。
        assertThrows(IllegalArgumentException.class, () -> new KnowledgeIndexDocument("1", "2", null,
                1, null, null, "incorrect", content, List.of(0.1, 0.2)));
        // 断言构造合法测试索引文档，明确正文、哈希、向量及业务版本，避免依赖真实模型会抛出异常 IllegalArgumentException。
        assertThrows(IllegalArgumentException.class, () -> document(1, "2", List.of(Double.NaN)));
        // 断言构造合法测试索引文档，明确正文、哈希、向量及业务版本，避免依赖真实模型会抛出异常 IllegalArgumentException。
        assertThrows(IllegalArgumentException.class, () -> document(1, "2", List.of(0.0, 0.0)));
        // 确认 provisioner, store 完全未被调用，证明在前置失败处已停止后续依赖访问。
        verifyNoInteractions(provisioner, store);
    }

    // 构造合法测试索引文档，明确正文、哈希、向量及业务版本，避免依赖真实模型。
    private KnowledgeIndexDocument document(int number, String versionId, List<Double> vector) {
        // 固定 content 的测试输入为 "商品说明 " + number，保证边界条件可重复。
        String content = "商品说明 " + number;
        // 返回构造正文与 SHA-256 绑定的知识分块及向量得到的测试数据或业务结果。
        return new KnowledgeIndexDocument("1", versionId, null, number, null, null,
                KnowledgeIndexDocument.sha256(content), content, vector);
    }
}
