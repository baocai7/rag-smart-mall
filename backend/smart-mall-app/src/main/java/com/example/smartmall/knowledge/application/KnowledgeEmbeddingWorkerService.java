// 知识管理模块：用例编排与事务边界。
package com.example.smartmall.knowledge.application;

// 引入 EmbeddingClient：文本向量化端口、带下标的向量结果及故障分类。
import com.example.smartmall.embedding.domain.EmbeddingClient;
// 引入 EmbeddingVector：文本向量化端口、带下标的向量结果及故障分类。
import com.example.smartmall.embedding.domain.EmbeddingVector;
// 引入 KnowledgeChunk：含原始页码、正文和摘要的分块结果。
import com.example.smartmall.knowledge.domain.KnowledgeChunk;
// 引入 KnowledgeIndexJobClaim：一个 worker 领取索引任务后持有的阶段、重试次数和租约快照。
import com.example.smartmall.knowledge.domain.KnowledgeIndexJobClaim;
// 引入 KnowledgeIndexStage：定义知识索引从等待、解析、分块、向量化、写入、验证、切换别名到结束的顺序阶段。
import com.example.smartmall.knowledge.domain.KnowledgeIndexStage;
// 引入 KnowledgeIndexedChunk：ES 验证通过后写入 MySQL 的片段页码、token 和内容来源记录。
import com.example.smartmall.knowledge.domain.KnowledgeIndexedChunk;
// 引入 KnowledgeVersionIndexContext：构建一个知识版本 ES 文档所需的版本、源和可选商品标识。
import com.example.smartmall.knowledge.domain.KnowledgeVersionIndexContext;
// 引入 KnowledgeVersionIndexContextRepository：定义构建一个知识版本 ES 文档所需的版本、源和可选商品标识的持久化访问契约。
import com.example.smartmall.knowledge.domain.KnowledgeVersionIndexContextRepository;
// 引入 ParsedKnowledgeDocument：解析器输出的标题、页面正文、字符统计及人工复核标记。
import com.example.smartmall.knowledge.domain.ParsedKnowledgeDocument;
// 引入 KnowledgeIndexWritePort：知识索引写入、验证和读别名协作端口。
import com.example.smartmall.shared.indexing.KnowledgeIndexWritePort;
// 引入 KnowledgeIndexWriteRequest：知识索引写入、验证和读别名协作端口。
import com.example.smartmall.shared.indexing.KnowledgeIndexWriteRequest;
// 引入 KnowledgeIndexWriteResult：知识索引写入、验证和读别名协作端口。
import com.example.smartmall.shared.indexing.KnowledgeIndexWriteResult;
// 引入 List：集合、可选值及数据校验。
import java.util.List;
// 引入 Map：集合、可选值及数据校验。
import java.util.Map;
// 引入 ArrayList：集合、可选值及数据校验。
import java.util.ArrayList;
// 引入 Service：Spring 组件注册。
import org.springframework.stereotype.Service;

/** Runs the leased SPLIT→EMBED→WRITE_ES→VERIFY portion of one knowledge job. */
// 注册由 Spring 注入的业务服务。
@Service
// 在租约有效时完成分块、分批向量化、ES 写入与回读验证，再登记 MySQL 片段来源信息。
public class KnowledgeEmbeddingWorkerService {

    // 声明或接收 documentService：版本原文读取与校验服务。
    private final KnowledgeVersionDocumentService documentService;
    // 声明或接收 chunkingService：文档分块服务。
    private final KnowledgeChunkingService chunkingService;
    // 声明或接收 embeddingClient：文本向量化客户端。
    private final EmbeddingClient embeddingClient;
    // 声明或接收 contextRepository：构建索引所需的知识版本来源仓储。
    private final KnowledgeVersionIndexContextRepository contextRepository;
    // 声明或接收 indexWriter：知识搜索索引写入与回读校验端口。
    private final KnowledgeIndexWritePort indexWriter;
    // 声明或接收 completion：索引结果登记与终态服务。
    private final KnowledgeIndexJobCompletionService completion;
    // 声明或接收 stageService：索引任务阶段迁移服务。
    private final KnowledgeIndexJobStageService stageService;

    // 构造KnowledgeEmbeddingWorkerService，保存依赖或校验数据快照，供后续业务处理使用。
    public KnowledgeEmbeddingWorkerService(KnowledgeVersionDocumentService documentService,
            // 声明或接收 chunkingService：文档分块服务；embeddingClient：文本向量化客户端。
            KnowledgeChunkingService chunkingService, EmbeddingClient embeddingClient,
            // 声明或接收 contextRepository：构建索引所需的知识版本来源仓储。
            KnowledgeVersionIndexContextRepository contextRepository,
            // 声明或接收 indexWriter：知识搜索索引写入与回读校验端口；completion：索引结果登记与终态服务。
            KnowledgeIndexWritePort indexWriter, KnowledgeIndexJobCompletionService completion,
            // 声明或接收 stageService：索引任务阶段迁移服务。
            KnowledgeIndexJobStageService stageService) {
        // 保存构造依赖：版本原文读取与校验服务。
        this.documentService = documentService;
        // 保存构造依赖：文档分块服务。
        this.chunkingService = chunkingService;
        // 保存构造依赖：文本向量化客户端。
        this.embeddingClient = embeddingClient;
        // 保存构造依赖：构建索引所需的知识版本来源仓储。
        this.contextRepository = contextRepository;
        // 保存构造依赖：知识搜索索引写入与回读校验端口。
        this.indexWriter = indexWriter;
        // 保存构造依赖：索引结果登记与终态服务。
        this.completion = completion;
        // 保存构造依赖：索引任务阶段迁移服务。
        this.stageService = stageService;
    }

    // 在有效领取凭据下处理当前 worker 对应的知识索引阶段。
    public WorkerResult process(KnowledgeIndexJobClaim claim, String workerId) {
        // 返回process(claim, workerId, () -> {（本 worker 持有的任务领取凭据、本次领取任务的唯一 worker 标识）。
        return process(claim, workerId, () -> {
            // 线程已收到取消信号时停止本轮处理。
            if (Thread.currentThread().isInterrupted()) {
                // 中止无法保证状态一致的处理。
                throw new IllegalStateException("Knowledge indexing was interrupted.");
            }
        }
        );
    }

    // 在有效领取凭据下处理当前 worker 对应的知识索引阶段。
    public WorkerResult process(KnowledgeIndexJobClaim claim, String workerId, Runnable checkLease) {
        // 根据知识版本标识判断是否进入本分支（claim == null || claim.id() <= 0 || claim.versionId() <= 0)）。
        if (claim == null || claim.id() <= 0 || claim.versionId() <= 0) {
            // 拒绝违反调用约定的参数。
            throw new IllegalArgumentException("A valid knowledge index job claim is required.");
        }
        // 根据索引流水线阶段判断是否进入本分支（claim.stage() != KnowledgeIndexStage.SPLIT）。
        if (claim.stage() != KnowledgeIndexStage.SPLIT
                // 根据索引流水线阶段判断是否进入本分支（claim.stage() != KnowledgeIndexStage.EMBED）；此项与上方条件共同决定是否允许继续。
                && claim.stage() != KnowledgeIndexStage.EMBED
                // 根据索引流水线阶段判断是否进入本分支（claim.stage() != KnowledgeIndexStage.WRITE_ES）；此项与上方条件共同决定是否允许继续。
                && claim.stage() != KnowledgeIndexStage.WRITE_ES
                // 根据索引流水线阶段判断是否进入本分支（claim.stage() != KnowledgeIndexStage.VERIFY）；此项与上方条件共同决定是否允许继续。
                && claim.stage() != KnowledgeIndexStage.VERIFY
                // 根据索引流水线阶段判断是否进入本分支（claim.stage() != KnowledgeIndexStage.SWITCH_ALIAS)）；此项与上方条件共同决定是否允许继续。
                && claim.stage() != KnowledgeIndexStage.SWITCH_ALIAS) {
            // 拒绝违反调用约定的参数。
            throw new IllegalArgumentException("Knowledge job is not ready for embedding/indexing.");
        }
        // 计算并保存 normalizedWorkerId（校验后的 worker 标识）：workerId == null ? "" : workerId.trim()（本次领取任务的唯一 worker 标识）。
        String normalizedWorkerId = workerId == null ? "" : workerId.trim();
        // 根据校验后的 worker 标识判断是否进入本分支（normalizedWorkerId.isEmpty() || normalizedWorkerId.length() > 128)）。
        if (normalizedWorkerId.isEmpty() || normalizedWorkerId.length() > 128) {
            // 拒绝违反调用约定的参数。
            throw new IllegalArgumentException("workerId must contain 1 to 128 characters.");
        }
        // 使用 Objects 的 requireNonNull 处理当前参数，结果用于本段在有效领取凭据下处理当前 worker 对应的知识索引阶段。
        java.util.Objects.requireNonNull(checkLease, "checkLease").run();
        // 计算并保存 context（构建索引所需的知识源与版本上下文）：查询构建索引所需的版本、源和可选商品标识。
        KnowledgeVersionIndexContext context = contextRepository.findByVersionId(claim.versionId())
                // 目标或有效身份缺失时立即报告对应错误，禁止继续后续处理。
                .orElseThrow(() -> new IllegalStateException("Knowledge version metadata is unavailable."));
        // 计算并保存 parsed（解析结果）：优先解析内联原文，否则校验并解析已登记的私有文件。
        ParsedKnowledgeDocument parsed = documentService.parseVersion(claim.versionId());
        // 计算并保存 chunks（含原始页码、正文和摘要的分块结果查询结果集合）：文档分块服务中的当前知识片段。
        List<KnowledgeChunk> chunks = chunkingService.chunk(parsed);
        // 根据含原始页码、正文和摘要的分块结果查询结果集合判断是否进入本分支（chunks.isEmpty() || chunks.size() > 10_000)）。
        if (chunks.isEmpty() || chunks.size() > 10_000) {
            // 中止无法保证状态一致的处理。
            throw new IllegalStateException("Knowledge document requires 1 to 10000 indexable chunks.");
        }
        // 计算并保存 current（本次读取的当前状态）：本 worker 持有的任务领取凭据的索引流水线阶段。
        KnowledgeIndexStage current = claim.stage();
        // 根据本次读取的当前状态判断是否进入本分支（current == KnowledgeIndexStage.SPLIT)）。
        if (current == KnowledgeIndexStage.SPLIT) {
            // 校验相邻阶段关系及进度范围，按预期当前阶段推进流水线。
            stageService.advance(claim.id(), normalizedWorkerId, current, KnowledgeIndexStage.EMBED, 45);
            // 更新 current（本次读取的当前状态）为KnowledgeIndexStage.EMBED。
            current = KnowledgeIndexStage.EMBED;
        }
        // 计算并保存 vectors（文本向量结果集合）：embedBatches(chunks, checkLease)（含原始页码、正文和摘要的分块结果查询结果集合、外部调用前后的租约有效性检查）。
        List<EmbeddingVector> vectors = embedBatches(chunks, checkLease);
        // 使用 文本向量结果集合 的 stream 处理当前参数，结果用于本段在有效领取凭据下处理当前 worker 对应的知识索引阶段。
        Map<Integer, EmbeddingVector> byIndex = vectors.stream()
                // 按当前映射规则建立索引集合，供后续唯一性与完整性检查。
                .collect(java.util.stream.Collectors.toMap(EmbeddingVector::index, value -> value,
                        // 映射中出现重复向量下标即失败，禁止覆盖另一片段的向量。
                        (left, right) -> {
                            // 中止无法保证状态一致的处理。
                            throw new IllegalStateException("Embedding index is duplicated.");
                        }
                        ));
        // 向量下标必须一一覆盖全部知识片段。
        if (byIndex.size() != chunks.size()
                // 片段序号必须连续且和全量向量结果匹配；此项与上方条件共同决定是否允许继续。
                || chunks.stream().anyMatch(chunk -> !byIndex.containsKey(chunk.chunkNo() - 1))) {
            // 中止无法保证状态一致的处理。
            throw new IllegalStateException("Embedding result count or index does not match chunks.");
        }
        // 计算并保存 documents（待写入 ES 的片段文档）：chunks.stream()（含原始页码、正文和摘要的分块结果查询结果集合）。
        List<KnowledgeIndexWriteRequest> documents = chunks.stream()
                // 把当前条目转换为目标响应或片段数据，保留标识、正文来源与状态对应关系。
                .map(chunk -> toDocument(context, chunk, byIndex.get(chunk.chunkNo() - 1)))
                // 将当前转换后的条目收集为业务结果列表。
                .toList();
        // 根据本次读取的当前状态判断是否进入本分支（current == KnowledgeIndexStage.EMBED)）。
        if (current == KnowledgeIndexStage.EMBED) {
            // 校验相邻阶段关系及进度范围，按预期当前阶段推进流水线。
            stageService.advance(claim.id(), normalizedWorkerId, current, KnowledgeIndexStage.WRITE_ES, 65);
            // 更新 current（本次读取的当前状态）为KnowledgeIndexStage.WRITE_ES。
            current = KnowledgeIndexStage.WRITE_ES;
        }
        // 执行本次清理业务或租约检查回调。
        checkLease.run();
        // 计算并保存 write（搜索索引写入与校验结果）：写入全部知识片段后回读验证内容与来源完整性。
        KnowledgeIndexWriteResult write = indexWriter.writeAndVerifyKnowledge(documents);
        // 根据知识版本标识判断是否进入本分支（write == null || !Long.toUnsignedString(context.versionId()).equals(write.versionId())）。
        if (write == null || !Long.toUnsignedString(context.versionId()).equals(write.versionId())
                // 根据知识片段数量判断是否进入本分支（write.chunkCount() != chunks.size())）；此项与上方条件共同决定是否允许继续。
                || write.chunkCount() != chunks.size()) {
            // 中止无法保证状态一致的处理。
            throw new IllegalStateException("Verified index result does not match the knowledge version.");
        }
        // 执行本次清理业务或租约检查回调。
        checkLease.run();
        // 根据本次读取的当前状态判断是否进入本分支（current == KnowledgeIndexStage.WRITE_ES)）。
        if (current == KnowledgeIndexStage.WRITE_ES) {
            // 校验相邻阶段关系及进度范围，按预期当前阶段推进流水线。
            stageService.advance(claim.id(), normalizedWorkerId, current, KnowledgeIndexStage.VERIFY, 90);
        }
        // 计算并保存 indexedChunks（ES 验证通过后写入 MySQL 的片段页码、token 和内容来源记录查询结果集合）：chunks.stream()（含原始页码、正文和摘要的分块结果查询结果集合）。
        List<KnowledgeIndexedChunk> indexedChunks = chunks.stream()
                // 把当前条目转换为目标响应或片段数据，保留标识、正文来源与状态对应关系。
                .map(chunk -> new KnowledgeIndexedChunk(chunk.chunkNo(), chunk.pageNumber(),
                        // 传入当前知识片段的文档原始页码，供当前对象映射或边界校验使用。
                        chunk.pageNumber(), approximateTokenCount(chunk.content()), chunk.contentHash(),
                        // 传入构建索引所需的知识源与版本上下文的知识版本标识，供当前对象映射或边界校验使用。
                        context.versionId() + ":" + chunk.chunkNo()))
                // 将当前转换后的条目收集为业务结果列表。
                .toList();
        // 锁定当前 worker 的验证阶段，再登记已核实的片段来源数据。
        completion.registerVerified(claim, normalizedWorkerId, context.sourceId(), indexedChunks);
        // 返回验证后的物理索引、版本、片段数和恢复阶段结果。
        return new WorkerResult(write.physicalIndex(), context.versionId(), chunks.size(),
                // 从别名阶段恢复时保持该阶段，否则返回 VERIFY，供执行器决定是否推进切换别名。
                current == KnowledgeIndexStage.SWITCH_ALIAS ? current : KnowledgeIndexStage.VERIFY);
    }

    // 按向量服务批量上限调用，验证批内下标后恢复全部片段的全局下标。
    private List<EmbeddingVector> embedBatches(List<KnowledgeChunk> chunks, Runnable checkLease) {
        // 计算并保存 batchSize（向量服务允许的批次大小）：读取向量服务的最大单批数量，后续检查其安全边界。
        int batchSize = embeddingClient.maxBatchSize();
        // 根据向量服务允许的批次大小判断是否进入本分支（batchSize < 1 || batchSize > 256)）。
        if (batchSize < 1 || batchSize > 256) {
            // 中止无法保证状态一致的处理。
            throw new IllegalStateException("Embedding batch size must be between 1 and 256.");
        }
        // 建立 vectors（文本向量结果集合）：可变结果列表。
        List<EmbeddingVector> vectors = new ArrayList<>(chunks.size());
        // 按向量服务允许的批量大小遍历全部片段，避免一次提交超过批次限制。
        for (int offset = 0; offset < chunks.size(); offset += batchSize) {
            // 执行本次清理业务或租约检查回调。
            checkLease.run();
            // 计算并保存 batch（含原始页码、正文和摘要的分块结果查询结果集合）：chunks.subList(offset, Math.min(offset + batchSize, chunks.size()))（含原始页码、正文和摘要的分块结果查询结果集合、本批在全部片段中的起始下标、向量服务允许的批次大小）。
            List<KnowledgeChunk> batch = chunks.subList(offset, Math.min(offset + batchSize, chunks.size()));
            // 计算并保存 result（本次处理结果）：把当前批次片段正文交给向量服务并保留批内下标。
            List<EmbeddingVector> result = embeddingClient.embed(batch.stream()
                    // 把当前条目转换为目标响应或片段数据，保留标识、正文来源与状态对应关系。
                    .map(KnowledgeChunk::content).toList());
            // 根据本次处理结果判断是否进入本分支（result == null || result.size() != batch.size())）。
            if (result == null || result.size() != batch.size()) {
                // 中止无法保证状态一致的处理。
                throw new IllegalStateException("Embedding batch result count does not match chunks.");
            }
            // 建立 seen（本批已出现的向量下标标记）：向量下标已出现标记数组。
            boolean[] seen = new boolean[batch.size()];
            // 逐项处理本次处理结果，当前项为 vector（当前片段的向量）。
            for (EmbeddingVector vector : result) {
                // 根据当前片段的向量判断是否进入本分支（vector == null || vector.index() < 0 || vector.index() >= batch.size()）。
                if (vector == null || vector.index() < 0 || vector.index() >= batch.size()
                        // 同一批内的向量下标不能重复或越界；此项与上方条件共同决定是否允许继续。
                        || seen[vector.index()]) {
                    // 中止无法保证状态一致的处理。
                    throw new IllegalStateException("Embedding batch result indices are invalid.");
                }
                // 传入当前片段的向量的当前数组或字符下标，供当前对象映射或边界校验使用。
                seen[vector.index()] = true;
                // 将当前数据追加到结果集合或按顺序排列的 SQL 绑定参数。
                vectors.add(new EmbeddingVector(offset + vector.index(), vector.values()));
            }
        }
        // 返回集合的不可变副本。
        return List.copyOf(vectors);
    }

    // 将片段正文、摘要、页码及对应向量拼成 ES 写入请求。
    private KnowledgeIndexWriteRequest toDocument(KnowledgeVersionIndexContext context,
            // 声明或接收 chunk：当前知识片段；vector：当前片段的向量。
            KnowledgeChunk chunk, EmbeddingVector vector) {
        // 返回包含来源、页码、正文和向量的知识索引请求。
        return new KnowledgeIndexWriteRequest(Long.toUnsignedString(context.sourceId()),
                // 使用 Long 的 toUnsignedString 处理当前参数，结果用于本段将片段正文、摘要、页码及对应向量拼成 ES 写入请求。
                Long.toUnsignedString(context.versionId()),
                // 传入构建索引所需的知识源与版本上下文的关联商品标识，供当前对象映射或边界校验使用。
                context.productId() == null ? null : Long.toUnsignedString(context.productId()),
                // 传入当前知识片段的从 1 起的片段序号，供当前对象映射或边界校验使用。
                chunk.chunkNo(), chunk.pageNumber(), chunk.pageNumber(), chunk.contentHash(),
                // 传入当前知识片段的知识正文，供当前对象映射或边界校验使用。
                chunk.content(), vector.values());
    }

    // 按每四字符约一个 token 估算，并保证非空片段至少计为一个。
    private int approximateTokenCount(String content) {
        // 返回Math.max(1, (content.length() + 3) / 4)（知识正文）。
        return Math.max(1, (content.length() + 3) / 4);
    }

    // 索引物理位置、内容版本、片段数和当前阶段。
    public record WorkerResult(String physicalIndex, long versionId, int chunkCount,
            // 声明或接收 stage：索引流水线阶段。
            KnowledgeIndexStage stage) {
    }
}
