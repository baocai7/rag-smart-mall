// 知识管理模块：模块边界。
package com.example.smartmall.knowledge;

// 引入 assertEquals：JUnit 测试生命周期与场景标记。
import static org.junit.jupiter.api.Assertions.assertEquals;
// 引入 assertThrows：JUnit 测试生命周期与场景标记。
import static org.junit.jupiter.api.Assertions.assertThrows;
// 引入 any：Mockito 依赖模拟与交互验证。
import static org.mockito.ArgumentMatchers.any;
// 引入 eq：Mockito 依赖模拟与交互验证。
import static org.mockito.ArgumentMatchers.eq;
// 引入 inOrder：Mockito 依赖模拟与交互验证。
import static org.mockito.Mockito.inOrder;
// 引入 lenient：Mockito 依赖模拟与交互验证。
import static org.mockito.Mockito.lenient;
// 引入 never：Mockito 依赖模拟与交互验证。
import static org.mockito.Mockito.never;
// 引入 verify：Mockito 依赖模拟与交互验证。
import static org.mockito.Mockito.verify;
// 引入 when：Mockito 依赖模拟与交互验证。
import static org.mockito.Mockito.when;

// 引入 EmbeddingClient：文本向量化端口、带下标的向量结果及故障分类。
import com.example.smartmall.embedding.domain.EmbeddingClient;
// 引入 EmbeddingVector：文本向量化端口、带下标的向量结果及故障分类。
import com.example.smartmall.embedding.domain.EmbeddingVector;
// 引入 KnowledgeChunkingService：逐页规范化正文，以估算 800 token 为目标并保留约 120 token 重叠，生成带页码和摘要的稳定片段。
import com.example.smartmall.knowledge.application.KnowledgeChunkingService;
// 引入 KnowledgeEmbeddingWorkerService：在租约有效时完成分块、分批向量化、ES 写入与回读验证，再登记 MySQL 片段来源信息。
import com.example.smartmall.knowledge.application.KnowledgeEmbeddingWorkerService;
// 引入 KnowledgeIndexJobStageService：校验流水线只能前进一步，通过 worker、当前阶段和租约条件原子推进进度。
import com.example.smartmall.knowledge.application.KnowledgeIndexJobStageService;
// 引入 KnowledgeVersionDocumentService：优先读取内联原文，否则读取已登记私有文件，验证大小和 SHA-256 后交给解析器。
import com.example.smartmall.knowledge.application.KnowledgeVersionDocumentService;
// 引入 KnowledgeChunk：含原始页码、正文和摘要的分块结果。
import com.example.smartmall.knowledge.domain.KnowledgeChunk;
// 引入 KnowledgeIndexJobCompletionService：在租约保护下登记验证片段、完成索引或安排有预算的依赖故障重试。
import com.example.smartmall.knowledge.application.KnowledgeIndexJobCompletionService;
// 引入 KnowledgeIndexJobClaim：一个 worker 领取索引任务后持有的阶段、重试次数和租约快照。
import com.example.smartmall.knowledge.domain.KnowledgeIndexJobClaim;
// 引入 KnowledgeIndexStage：定义知识索引从等待、解析、分块、向量化、写入、验证、切换别名到结束的顺序阶段。
import com.example.smartmall.knowledge.domain.KnowledgeIndexStage;
// 引入 KnowledgeVersionIndexContext：构建一个知识版本 ES 文档所需的版本、源和可选商品标识。
import com.example.smartmall.knowledge.domain.KnowledgeVersionIndexContext;
// 引入 KnowledgeVersionIndexContextRepository：定义构建一个知识版本 ES 文档所需的版本、源和可选商品标识的持久化访问契约。
import com.example.smartmall.knowledge.domain.KnowledgeVersionIndexContextRepository;
// 引入 ParsedKnowledgeDocument：解析器输出的标题、页面正文、字符统计及人工复核标记。
import com.example.smartmall.knowledge.domain.ParsedKnowledgeDocument;
// 引入 KnowledgeIndexWritePort：知识索引写入、验证和读别名协作端口。
import com.example.smartmall.shared.indexing.KnowledgeIndexWritePort;
// 引入 KnowledgeIndexWriteResult：知识索引写入、验证和读别名协作端口。
import com.example.smartmall.shared.indexing.KnowledgeIndexWriteResult;
// 引入 LocalDateTime：UTC 时间、时长和租约截止时间计算。
import java.time.LocalDateTime;
// 引入 List：集合、可选值及数据校验。
import java.util.List;
// 引入 Optional：集合、可选值及数据校验。
import java.util.Optional;
// 引入 BeforeEach：JUnit 测试生命周期与场景标记。
import org.junit.jupiter.api.BeforeEach;
// 引入 Test：JUnit 测试生命周期与场景标记。
import org.junit.jupiter.api.Test;
// 引入 ExtendWith：JUnit 测试生命周期与场景标记。
import org.junit.jupiter.api.extension.ExtendWith;
// 引入 InOrder：Mockito 依赖模拟与交互验证。
import org.mockito.InOrder;
// 引入 Mock：Mockito 依赖模拟与交互验证。
import org.mockito.Mock;
// 引入 MockitoExtension：Mockito 依赖模拟与交互验证。
import org.mockito.junit.jupiter.MockitoExtension;

// 注册 Mockito 等测试框架扩展。
@ExtendWith(MockitoExtension.class)
// 验证在租约有效时完成分块、分批向量化、ES 写入与回读验证，再登记 MySQL 片段来源信息的正常路径、边界与失败保护。
class KnowledgeEmbeddingWorkerServiceTests {

    // 把外部依赖替换为可控制的模拟对象。
    @Mock KnowledgeVersionDocumentService documentService;
    // 把外部依赖替换为可控制的模拟对象。
    @Mock KnowledgeChunkingService chunkingService;
    // 把外部依赖替换为可控制的模拟对象。
    @Mock EmbeddingClient embeddingClient;
    // 把外部依赖替换为可控制的模拟对象。
    @Mock KnowledgeVersionIndexContextRepository contextRepository;
    // 把外部依赖替换为可控制的模拟对象。
    @Mock KnowledgeIndexWritePort indexWriter;
    // 把外部依赖替换为可控制的模拟对象。
    @Mock KnowledgeIndexJobCompletionService completion;
    // 把外部依赖替换为可控制的模拟对象。
    @Mock KnowledgeIndexJobStageService stageService;

    // 声明或接收 service：当前接口依赖的业务服务。
    private KnowledgeEmbeddingWorkerService service;
    // 声明或接收 claim：本 worker 持有的任务领取凭据。
    private KnowledgeIndexJobClaim claim;
    // 声明或接收 chunks：含原始页码、正文和摘要的分块结果查询结果集合。
    private List<KnowledgeChunk> chunks;

    // 每个测试前建立本场景独立初始状态。
    @BeforeEach
    // 为每个测试建立互相隔离的模拟依赖和有效默认样本。
    void setUp() {
        // 更新 service（当前接口依赖的业务服务）为KnowledgeEmbeddingWorkerService 数据。
        service = new KnowledgeEmbeddingWorkerService(documentService, chunkingService, embeddingClient,
                // 声明或接收 indexWriter：知识搜索索引写入与回读校验端口；stageService：索引任务阶段迁移服务。
                contextRepository, indexWriter, completion, stageService);
        // 更新 claim（本 worker 持有的任务领取凭据）为一个 worker 领取索引任务后持有的阶段、重试次数和租约快照。
        claim = new KnowledgeIndexJobClaim(11L, "JOB-11", 22L, KnowledgeIndexStage.SPLIT, 0,
                // 传入LocalDateTime的当前 UTC 时间，供当前对象映射或边界校验使用。
                LocalDateTime.now().plusMinutes(1));
        // 更新 chunks（含原始页码、正文和摘要的分块结果查询结果集合）为固定样本或只读集合。
        chunks = List.of(
                // 提供当前测试或业务映射需要的具体数据样本：含原始页码、正文和摘要的分块结果。
                new KnowledgeChunk(1, 2, "售后支持七天。", KnowledgeChunkingServiceTestData.hash("售后支持七天。")),
                // 提供当前测试或业务映射需要的具体数据样本：含原始页码、正文和摘要的分块结果。
                new KnowledgeChunk(2, 3, "商品支持退货。", KnowledgeChunkingServiceTestData.hash("商品支持退货。")));
        // 模拟 读取向量服务的最大单批数量，后续检查其安全边界；本场景返回 10。
        lenient().when(embeddingClient.maxBatchSize()).thenReturn(10);
        // 模拟 查询构建索引所需的版本、源和可选商品标识。
        when(contextRepository.findByVersionId(22L)).thenReturn(
                // 使用 Optional 的 of 处理当前参数，结果用于本段业务约束校验。
                Optional.of(new KnowledgeVersionIndexContext(22L, 33L, 44L)));
        // 模拟 优先解析内联原文，否则校验并解析已登记的私有文件。
        when(documentService.parseVersion(22L)).thenReturn(
                // 提供当前测试或业务映射需要的具体数据样本：解析器输出的标题、页面正文、字符统计及人工复核标记。
                new ParsedKnowledgeDocument("demo", List.of(), 20));
        // 模拟 逐页按目标长度及重叠窗口生成可追溯知识片段；本场景返回 含原始页码、正文和摘要的分块结果查询结果集合。
        when(chunkingService.chunk(any())).thenReturn(chunks);
        // 模拟 把当前批次片段正文交给向量服务并保留批内下标。
        lenient().when(embeddingClient.embed(List.of("售后支持七天。", "商品支持退货。")))
                // 设置上述模拟调用的返回值、失败或阶段回调，用于验证当前业务分支。
                .thenReturn(List.of(new EmbeddingVector(0, List.of(0.1, 0.2)),
                        // 提供当前测试或业务映射需要的具体数据样本：保留全局片段下标的向量结果。
                        new EmbeddingVector(1, List.of(0.3, 0.4))));
        // 模拟 写入全部知识片段后回读验证内容与来源完整性。
        lenient().when(indexWriter.writeAndVerifyKnowledge(any())).thenReturn(
                // 提供当前测试或业务映射需要的具体数据样本：KnowledgeIndexWriteResult 数据。
                new KnowledgeIndexWriteResult("smart-mall-dev_knowledge_chunk_v1", "22", 2));
    }

    // 标记独立业务场景测试。
    @Test
    // 验证必须先核实 ES 完整写入，再登记 MySQL 片段来源。
    void verifiesEsBeforeRegisteringMysqlChunks() {
        // 计算并保存 result（本次处理结果）：在有效领取凭据下处理当前 worker 对应的知识索引阶段。
        KnowledgeEmbeddingWorkerService.WorkerResult result = service.process(claim, "worker-a");

        // 传入本次处理结果的索引流水线阶段，供当前对象映射或边界校验使用。
        assertEquals(KnowledgeIndexStage.VERIFY, result.stage());
        // 传入本次处理结果的知识片段数量，供当前对象映射或边界校验使用。
        assertEquals(2, result.chunkCount());
        // 计算并保存 order（order）：inOrder(indexWriter, completion)（知识搜索索引写入与回读校验端口、索引结果登记与终态服务）。
        InOrder order = inOrder(indexWriter, completion);
        // 确认按顺序调用：写入全部知识片段后回读验证内容与来源完整性。
        order.verify(indexWriter).writeAndVerifyKnowledge(any());
        // 确认按顺序调用：锁定当前 worker 的验证阶段，再登记已核实的片段来源数据。
        order.verify(completion).registerVerified(eq(claim), eq("worker-a"), eq(33L), any());
        // 确认发生预期调用：校验相邻阶段关系及进度范围，按预期当前阶段推进流水线。
        verify(stageService).advance(11L, "worker-a", KnowledgeIndexStage.SPLIT,
                // 声明 45，承载当前方法或结果结构的对应业务数据。
                KnowledgeIndexStage.EMBED, 45);
        // 确认发生预期调用：校验相邻阶段关系及进度范围，按预期当前阶段推进流水线。
        verify(stageService).advance(11L, "worker-a", KnowledgeIndexStage.EMBED,
                // 声明 65，承载当前方法或结果结构的对应业务数据。
                KnowledgeIndexStage.WRITE_ES, 65);
        // 确认发生预期调用：校验相邻阶段关系及进度范围，按预期当前阶段推进流水线。
        verify(stageService).advance(11L, "worker-a", KnowledgeIndexStage.WRITE_ES,
                // 声明 90，承载当前方法或结果结构的对应业务数据。
                KnowledgeIndexStage.VERIFY, 90);
    }

    // 标记独立业务场景测试。
    @Test
    // 测试 rejectsEmbeddingCountMismatchBeforeEsWrite：非法输入或不允许的状态不会进入后续写入。
    void rejectsEmbeddingCountMismatchBeforeEsWrite() {
        // 模拟 把当前批次片段正文交给向量服务并保留批内下标；本场景返回 固定样本或只读集合。
        when(embeddingClient.embed(any())).thenReturn(List.of(new EmbeddingVector(0, List.of(0.1, 0.2))));

        // 执行应失败的业务动作，断言其异常类型和稳定错误分类。
        assertThrows(IllegalStateException.class, () -> service.process(claim, "worker-a"));
        // 确认绝不调用：写入全部知识片段后回读验证内容与来源完整性。
        verify(indexWriter, never()).writeAndVerifyKnowledge(any());
        // 使用 Mockito 的 verifyNoInteractions 处理当前参数，结果用于本段业务约束校验。
        org.mockito.Mockito.verifyNoInteractions(completion);
    }

    // 标记独立业务场景测试。
    @Test
    // 验证从写 ES 阶段恢复时不重复已经完成的阶段迁移。
    void retriesAtWriteStageWithoutRepeatingStageTransitions() {
        // 建立 writeClaim（writeClaim）：一个 worker 领取索引任务后持有的阶段、重试次数和租约快照。
        KnowledgeIndexJobClaim writeClaim = new KnowledgeIndexJobClaim(11L, "JOB-11", 22L,
                // 声明 0，承载当前方法或结果结构的对应业务数据。
                KnowledgeIndexStage.WRITE_ES, 0, LocalDateTime.now().plusMinutes(1));

        // 计算并保存 result（本次处理结果）：在有效领取凭据下处理当前 worker 对应的知识索引阶段。
        KnowledgeEmbeddingWorkerService.WorkerResult result = service.process(writeClaim, "worker-a");

        // 传入本次处理结果的索引流水线阶段，供当前对象映射或边界校验使用。
        assertEquals(KnowledgeIndexStage.VERIFY, result.stage());
        // 确认发生预期调用：校验相邻阶段关系及进度范围，按预期当前阶段推进流水线。
        verify(stageService).advance(11L, "worker-a", KnowledgeIndexStage.WRITE_ES,
                // 声明 90，承载当前方法或结果结构的对应业务数据。
                KnowledgeIndexStage.VERIFY, 90);
        // 确认绝不调用：校验相邻阶段关系及进度范围，按预期当前阶段推进流水线。
        verify(stageService, never()).advance(eq(11L), eq("worker-a"),
                // 使用精确值或类型匹配器限定模拟依赖的文件身份、内容与调用参数。
                eq(KnowledgeIndexStage.SPLIT), any(), any(Integer.class));
    }

    // 标记独立业务场景测试。
    @Test
    // 验证长文分批向量化允许批内结果乱序，但必须恢复正确全局片段下标。
    void splitsLargeDocumentAndRestoresGlobalIndicesFromReorderedBatches() {
        // 计算并保存 large（large）：java.util.stream.IntStream.rangeClosed(1, 65)。
        var large = java.util.stream.IntStream.rangeClosed(1, 65)
                // 按整型序号构造片段测试样本，验证跨批向量下标恢复。
                .mapToObj(i -> new KnowledgeChunk(i, i, "chunk-" + i,
                        // 传入KnowledgeChunkingServiceTestData的内容摘要，供当前对象映射或边界校验使用。
                        KnowledgeChunkingServiceTestData.hash("chunk-" + i))).toList();
        // 模拟 逐页按目标长度及重叠窗口生成可追溯知识片段；本场景返回 large。
        when(chunkingService.chunk(any())).thenReturn(large);
        // 模拟 把当前批次片段正文交给向量服务并保留批内下标。
        when(embeddingClient.embed(any())).thenAnswer(call -> {
            // 计算并保存 texts（texts）：call.getArgument(0)（待断言业务调用）。
            List<String> texts = call.getArgument(0);
            // 使用 Assertions 的 assertTrue 处理当前参数，结果用于本段业务约束校验。
            org.junit.jupiter.api.Assertions.assertTrue(texts.size() <= 10);
            // 返回java.util.stream.IntStream.range(0, texts.size()).mapToObj(i ->（每页条数、当前循环下标）。
            return java.util.stream.IntStream.range(0, texts.size()).mapToObj(i ->
                    // 提供当前测试或业务映射需要的具体数据样本：保留全局片段下标的向量结果。
                    new EmbeddingVector(texts.size() - i - 1,
                            // 使用 List 的 of 处理当前参数，结果用于本段业务约束校验。
                            List.of(Double.valueOf(texts.get(texts.size() - i - 1).substring(6)), 0.5)))
                    // 将当前转换后的条目收集为业务结果列表。
                    .toList();
        }
        );
        // 模拟 写入全部知识片段后回读验证内容与来源完整性。
        when(indexWriter.writeAndVerifyKnowledge(any())).thenAnswer(call -> {
            // 计算并保存 documents（待写入 ES 的片段文档）：call.getArgument(0)（待断言业务调用）。
            List<com.example.smartmall.shared.indexing.KnowledgeIndexWriteRequest> documents = call.getArgument(0);
            // 传入待写入 ES 的片段文档的每页条数，供当前对象映射或边界校验使用。
            assertEquals(65, documents.size());
            // 逐项处理待写入 ES 的片段文档，当前项为 document（解析后的文档）。
            for (var document : documents) {
                // 传入解析后的文档的从 1 起的片段序号，供当前对象映射或边界校验使用。
                assertEquals((double) document.chunkNo(), document.embedding().getFirst());
            }
            // 返回KnowledgeIndexWriteResult 数据。
            return new KnowledgeIndexWriteResult("smart-mall-dev_knowledge_chunk_v1", "22", 65);
        }
        );

        // 在有效领取凭据下处理当前 worker 对应的知识索引阶段。
        assertEquals(65, service.process(claim, "worker-a").chunkCount());
        // 确认按声明次数调用：把当前批次片段正文交给向量服务并保留批内下标。
        verify(embeddingClient, org.mockito.Mockito.times(7)).embed(any());
    }

    // 标记独立业务场景测试。
    @Test
    // 验证后续向量批次失败时不会把前面部分结果写入 ES 或 MySQL。
    void failedLaterBatchNeverWritesPartialEsOrMysqlData() {
        // 模拟 读取向量服务的最大单批数量，后续检查其安全边界；本场景返回 1。
        when(embeddingClient.maxBatchSize()).thenReturn(1);
        // 模拟 把当前批次片段正文交给向量服务并保留批内下标。
        when(embeddingClient.embed(List.of("售后支持七天。")))
                // 设置上述模拟调用的返回值、失败或阶段回调，用于验证当前业务分支。
                .thenReturn(List.of(new EmbeddingVector(0, List.of(0.1, 0.2))));
        // 模拟 把当前批次片段正文交给向量服务并保留批内下标。
        when(embeddingClient.embed(List.of("商品支持退货。")))
                // 设置上述模拟调用的返回值、失败或阶段回调，用于验证当前业务分支。
                .thenThrow(new IllegalStateException("provider unavailable"));

        // 执行应失败的业务动作，断言其异常类型和稳定错误分类。
        assertThrows(IllegalStateException.class, () -> service.process(claim, "worker-a"));
        // 使用 Mockito 的 verifyNoInteractions 处理当前参数，结果用于本段业务约束校验。
        org.mockito.Mockito.verifyNoInteractions(indexWriter, completion);
    }

    // 标记独立业务场景测试。
    @Test
    // 测试 lostLeaseStopsBeforeTheNextBatchAndBeforeIndexWrite：租约失效时不得继续写入任务结果。
    void lostLeaseStopsBeforeTheNextBatchAndBeforeIndexWrite() {
        // 模拟 读取向量服务的最大单批数量，后续检查其安全边界；本场景返回 1。
        when(embeddingClient.maxBatchSize()).thenReturn(1);
        // 模拟 把当前批次片段正文交给向量服务并保留批内下标。
        when(embeddingClient.embed(List.of("售后支持七天。")))
                // 设置上述模拟调用的返回值、失败或阶段回调，用于验证当前业务分支。
                .thenReturn(List.of(new EmbeddingVector(0, List.of(0.1, 0.2))));
        // 建立 checks（checks）：AtomicInteger 数据。
        var checks = new java.util.concurrent.atomic.AtomicInteger();
        // 执行应失败的业务动作，断言其异常类型和稳定错误分类。
        assertThrows(IllegalStateException.class, () -> service.process(claim, "worker-a", () -> {
            // 条件 checks.incrementAndGet() == 3 决定当前分支；条件触发则中止无法保证状态一致的处理。
            if (checks.incrementAndGet() == 3) throw new IllegalStateException("lease lost");
        }
        ));
        // 确认只调用一次：把当前批次片段正文交给向量服务并保留批内下标。
        verify(embeddingClient, org.mockito.Mockito.times(1)).embed(any());
        // 使用 Mockito 的 verifyNoInteractions 处理当前参数，结果用于本段业务约束校验。
        org.mockito.Mockito.verifyNoInteractions(indexWriter, completion);
    }

    // 标记独立业务场景测试。
    @Test
    // 验证批内出现重复向量下标时拒绝写入搜索索引。
    void duplicateBatchIndicesNeverReachIndexWriter() {
        // 模拟 把当前批次片段正文交给向量服务并保留批内下标。
        when(embeddingClient.embed(any())).thenReturn(List.of(
                // 提供当前测试或业务映射需要的具体数据样本：保留全局片段下标的向量结果。
                new EmbeddingVector(0, List.of(0.1, 0.2)),
                // 提供当前测试或业务映射需要的具体数据样本：保留全局片段下标的向量结果。
                new EmbeddingVector(0, List.of(0.3, 0.4))));
        // 执行应失败的业务动作，断言其异常类型和稳定错误分类。
        assertThrows(IllegalStateException.class, () -> service.process(claim, "worker-a"));
        // 使用 Mockito 的 verifyNoInteractions 处理当前参数，结果用于本段业务约束校验。
        org.mockito.Mockito.verifyNoInteractions(indexWriter, completion);
    }

    // KnowledgeIndexJobStageServiceTestData 的业务数据快照。
    private static final class KnowledgeIndexJobStageServiceTestData {
    }

    // KnowledgeChunkingServiceTestData 的业务数据快照。
    private static final class KnowledgeChunkingServiceTestData {
        // 按 UTF-8 计算稳定 SHA-256 文本摘要用于审计校验。
        static String hash(String text) {
            // 进入本阶段可失败的业务操作，异常由下面的分类处理或收尾逻辑接管。
            try {
                // 返回将摘要字节转成十六进制文本。
                return java.util.HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256")
                        // 按输入字节完成 SHA-256 摘要计算。
                        .digest(text.getBytes(java.nio.charset.StandardCharsets.UTF_8)));
            }
            // 运行环境不支持 SHA-256 时显式失败，禁止使用不可信摘要继续。
            catch (java.security.NoSuchAlgorithmException exception) {
                // 向上层传播本次失败，避免报告业务成功。
                throw new AssertionError(exception);
            }
        }
    }
}
