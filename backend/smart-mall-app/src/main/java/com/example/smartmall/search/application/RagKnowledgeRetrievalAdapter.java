// 搜索用例编排、后台索引任务及跨模块应用边界所在包。
package com.example.smartmall.search.application;

// 引入RagKnowledgeRetrievalPort，将知识检索结果转换为RAG证据与引用。
import com.example.smartmall.rag.application.RagKnowledgeRetrievalPort;
// 引入RagKnowledgeSourceMetadataPort，将知识检索结果转换为RAG证据与引用。
import com.example.smartmall.rag.application.RagKnowledgeSourceMetadataPort;
// 引入KnowledgeEvidenceService，将知识检索结果转换为RAG证据与引用。
import com.example.smartmall.rag.application.KnowledgeEvidenceService;
// 引入AnswerCitationLimit，提供RAG引用和召回策略等跨模块只读契约。
import com.example.smartmall.shared.model.AnswerCitationLimit;
// 引入AnswerCitationLimitProvider，提供RAG引用和召回策略等跨模块只读契约。
import com.example.smartmall.shared.model.AnswerCitationLimitProvider;
// 引入KnowledgeRetrievalSettings，提供RAG引用和召回策略等跨模块只读契约。
import com.example.smartmall.shared.model.KnowledgeRetrievalSettings;
// 引入RagRetrievalPolicy，提供RAG引用和召回策略等跨模块只读契约。
import com.example.smartmall.shared.model.RagRetrievalPolicy;
// 引入RagRetrievalPolicyProvider，提供RAG引用和召回策略等跨模块只读契约。
import com.example.smartmall.shared.model.RagRetrievalPolicyProvider;
// 引入KnowledgeHybridSearchQuery，用于知识混合检索的用户输入，约束查询文本及可选来源、商品标识。
import com.example.smartmall.search.domain.KnowledgeHybridSearchQuery;
// 引入KnowledgeSearchHit，用于知识检索返回的安全证据投影，校验正文哈希与来源、版本、页码、分数，供后续引用核验。
import com.example.smartmall.search.domain.KnowledgeSearchHit;
// 引入KnowledgeSearchIndexProvisioner，用于创建并核验知识索引mapping，安全建立或切换知识读别名。
import com.example.smartmall.search.infrastructure.KnowledgeSearchIndexProvisioner;
// 引入哈希映射，按文档或商品标识归并结果。
import java.util.HashMap;
// 引入键值映射，用于按标识定位投影或生成结构化字段。
import java.util.Map;
// 引入Autowired，选择明确的依赖注入构造器或用途线程池。
import org.springframework.beans.factory.annotation.Autowired;
// 引入Service，把应用服务或适配器注册到Spring容器。
import org.springframework.stereotype.Service;

/** Keeps search index contracts behind the RAG application port. */
// 注册为Spring应用服务，由容器注入本用例依赖。
@Service
// 实现RAG检索端口，将搜索候选与证据判断转换为RAG可用引用；额外用MySQL活跃来源、版本和分块登记核验出处。
public class RagKnowledgeRetrievalAdapter implements RagKnowledgeRetrievalPort {

    // 保存物理索引和读别名管理服务，由当前对象后续步骤读取。
    private final KnowledgeSearchIndexProvisioner provisioner;
    // 保存并行检索服务，由当前对象后续步骤读取。
    private final KnowledgeHybridSearchService retrieval;
    // 保存候选证据准入服务，由当前对象后续步骤读取。
    private final KnowledgeHybridEvidenceService evidence;
    // 保存MySQL活跃知识元数据查询端口，由当前对象后续步骤读取。
    private final RagKnowledgeSourceMetadataPort sourceMetadata;
    // 保存当前RAG检索与引用策略提供者，由当前对象后续步骤读取。
    private final RagRetrievalPolicyProvider policies;

    // 注入RagKnowledgeRetrievalAdapter所需依赖；外部组件由Spring提供，测试可替换为受控实现。
    public RagKnowledgeRetrievalAdapter(KnowledgeSearchIndexProvisioner provisioner,
            // 声明或传递retrieval（并行检索服务）、evidence（候选证据准入服务），保持调用参数与当前业务范围一致。
            KnowledgeHybridSearchService retrieval, KnowledgeHybridEvidenceService evidence) {
        // 复用完整构造器补齐默认字段，保持旧调用方式与当前模型校验一致。
        this(provisioner, retrieval, evidence, versionIds -> Map.of());
    }

    // 注入RagKnowledgeRetrievalAdapter所需依赖；外部组件由Spring提供，测试可替换为受控实现。
    public RagKnowledgeRetrievalAdapter(KnowledgeSearchIndexProvisioner provisioner,
            // 声明或传递retrieval（并行检索服务）、evidence（候选证据准入服务），保持调用参数与当前业务范围一致。
            KnowledgeHybridSearchService retrieval, KnowledgeHybridEvidenceService evidence,
            // 声明或传递sourceMetadata（MySQL活跃知识元数据查询端口），保持调用参数与当前业务范围一致。
            RagKnowledgeSourceMetadataPort sourceMetadata) {
        // 复用完整构造器补齐默认字段，保持旧调用方式与当前模型校验一致。
        this(provisioner,retrieval,evidence,sourceMetadata,(RagRetrievalPolicyProvider)RagRetrievalPolicy::defaults);
    }

    // 注入RagKnowledgeRetrievalAdapter所需依赖；外部组件由Spring提供，测试可替换为受控实现。
    public RagKnowledgeRetrievalAdapter(KnowledgeSearchIndexProvisioner provisioner,
            // 声明或传递retrieval（并行检索服务）、evidence（候选证据准入服务），保持调用参数与当前业务范围一致。
            KnowledgeHybridSearchService retrieval, KnowledgeHybridEvidenceService evidence,
            // 声明或传递sourceMetadata（MySQL活跃知识元数据查询端口），保持调用参数与当前业务范围一致。
            RagKnowledgeSourceMetadataPort sourceMetadata,AnswerCitationLimitProvider citationLimits) {
        // 复用完整构造器补齐默认字段，保持旧调用方式与当前模型校验一致。
        this(provisioner,retrieval,evidence,sourceMetadata,(RagRetrievalPolicyProvider)()->new RagRetrievalPolicy(citationLimits.current(),KnowledgeRetrievalSettings.defaults()));
    }

    // 指定生产运行时使用的完整依赖注入构造器。
    @Autowired
    // 注入RagKnowledgeRetrievalAdapter所需依赖；外部组件由Spring提供，测试可替换为受控实现。
    public RagKnowledgeRetrievalAdapter(KnowledgeSearchIndexProvisioner provisioner,
            // 声明或传递retrieval（并行检索服务）、evidence（候选证据准入服务），保持调用参数与当前业务范围一致。
            KnowledgeHybridSearchService retrieval, KnowledgeHybridEvidenceService evidence,
            // 声明或传递sourceMetadata（MySQL活跃知识元数据查询端口）、policies（当前RAG检索与引用策略提供者），保持调用参数与当前业务范围一致。
            RagKnowledgeSourceMetadataPort sourceMetadata,RagRetrievalPolicyProvider policies) {
        // 保存物理索引和读别名管理服务，供该对象后续业务步骤使用。
        this.provisioner = provisioner;
        // 保存并行检索服务，供该对象后续业务步骤使用。
        this.retrieval = retrieval;
        // 保存候选证据准入服务，供该对象后续业务步骤使用。
        this.evidence = evidence;
        // 保存MySQL活跃知识元数据查询端口，供该对象后续业务步骤使用。
        this.sourceMetadata = sourceMetadata;
        // 保存当前RAG检索与引用策略提供者，供该对象后续业务步骤使用。
        this.policies = policies;
    }

    // 实现相应领域端口的约定，保持上层用例与具体存储适配分离。
    @Override
    // 根据当前RAG检索策略查询知识、判定证据，并补齐经过SQL核验的来源信息。
    public RetrievalResult retrieve(String text, String productId) {
        // 返回本步骤结果：根据当前RAG检索策略查询知识、判定证据，并补齐经过SQL核验的来源信息。
        return retrieve(text,productId,policies.current());
    }

    // 实现相应领域端口的约定，保持上层用例与具体存储适配分离。
    @Override
    // 根据当前RAG检索策略查询知识、判定证据，并补齐经过SQL核验的来源信息。
    public RetrievalResult retrieve(String text,String productId,AnswerCitationLimit limit) {
        // 按当前已校验字段构造RagRetrievalPolicy，交给调用方使用。
        return retrieve(text,productId,new RagRetrievalPolicy(limit,KnowledgeRetrievalSettings.defaults()));
    }

    // 实现相应领域端口的约定，保持上层用例与具体存储适配分离。
    @Override
    // 根据当前RAG检索策略查询知识、判定证据，并补齐经过SQL核验的来源信息。
    public RetrievalResult retrieve(String text,String productId,RagRetrievalPolicy policy) {
        // 要求policy存在；缺失时立即失败，不以默认值伪造必要业务输入。
        java.util.Objects.requireNonNull(policy,"policy");
        // 只读取当前部署索引契约，查询路径不会因此创建索引或发布别名。
        var result = retrieval.search(provisioner.configuredContract(),
                // 构造此步骤需要的不可变输入或输出，后续字段沿用已校验的业务值。
                new KnowledgeHybridSearchQuery(text, null, productId),policy.retrieval());
        // 取得decision：融合知识排名并生成可验证证据候选，再按引用数量和相似度门槛进行证据判定。
        var decision = evidence.evaluate(result,policy.citations().maxCitations(),policy.retrieval().minimumScore());
        // 将MySQL活跃知识元数据查询端口作为脱敏搜索条件元数据。
        Map<String, RagKnowledgeSourceMetadataPort.SourceMetadata> metadata = sourceMetadata
                // 按当前业务规则转换并收集候选，保持排名和窗口边界。
                .findActiveByVersionIds(decision.selected().stream()
                        // 把当前集合逐项转换为当前步骤所需的结果投影，保持输入顺序。
                        .map(KnowledgeEvidenceService.Candidate::versionId).toList());
        // 将MySQL活跃知识元数据查询端口作为chunks。
        Map<String, RagKnowledgeSourceMetadataPort.ChunkMetadata> chunks = sourceMetadata
                // 按当前业务规则转换并收集候选，保持排名和窗口边界。
                .findActiveChunksByDocumentIds(decision.selected().stream()
                        // 把当前集合逐项转换为当前步骤所需的结果投影，保持输入顺序。
                        .map(KnowledgeEvidenceService.Candidate::chunkId).toList());
        // 建立按文档ID建立的命中投影表，按业务标识或字段名归并后续数据。
        Map<String, KnowledgeSearchHit> projections = new HashMap<>();
        // 传递关键词命中、知识分块文档标识，用于当前结果组装或下一步核验。
        result.keywordHits().forEach(hit -> projections.put(hit.chunkId(), hit));
        // 传递向量命中、知识分块文档标识，用于当前结果组装或下一步核验。
        result.semanticHits().forEach(hit -> projections.putIfAbsent(hit.chunkId(), hit));
        // 返回RetrievalResult对象。
        return new RetrievalResult(result.candidateCount(), result.totalMillis(), new Decision(
                // 按当前业务规则转换并收集候选，保持排名和窗口边界。
                DecisionType.valueOf(decision.type().name()), decision.selected().stream()
                        // 从当前候选提取知识分块文档标识并转换为下一步需要的模型。
                        .map(candidate -> toPortCandidate(candidate, projections.get(candidate.chunkId()),
                                // 传递知识版本标识、知识分块文档标识，用于当前结果组装或下一步核验。
                                metadata.get(candidate.versionId()), chunks.get(candidate.chunkId())))
                        // 收集当前有序转换结果为列表，交给后续校验或响应组装。
                        .toList(), decision.reason()));
    }

    // 把选中证据与SQL活跃来源和分块登记交叉核验，再构造RAG引用候选。
    private Candidate toPortCandidate(KnowledgeEvidenceService.Candidate candidate,
            // 声明或传递projection（当前商品索引投影）、metadata（脱敏搜索条件元数据），保持调用参数与当前业务范围一致。
            KnowledgeSearchHit projection, RagKnowledgeSourceMetadataPort.SourceMetadata metadata,
            RagKnowledgeSourceMetadataPort.ChunkMetadata chunk) {
        // 当前商品索引投影缺失时按当前约定返回空值或拒绝，不能当作有效记录继续处理。
        if (projection == null) {
            // 拒绝上述非法或不一致状态，保留此步骤的完整性要求。
            throw new IllegalArgumentException("Selected knowledge evidence has no content projection.");
        }
        // 脱敏搜索条件元数据缺失时按当前约定返回空值或拒绝，不能当作有效记录继续处理。
        if (metadata == null) {
            // 拒绝上述非法或不一致状态，保留此步骤的完整性要求。
            throw new IllegalArgumentException("Selected knowledge evidence has no active source metadata.");
        }
        // 核验知识来源标识、脱敏搜索条件元数据、知识版本标识之间的约束，条件不满足时按当前分支拒绝或处理。
        if (!candidate.sourceId().equals(metadata.sourceId()) || !candidate.versionId().equals(metadata.versionId())) {
            // 拒绝上述非法或不一致状态，保留此步骤的完整性要求。
            throw new IllegalArgumentException("Selected knowledge evidence source metadata does not match.");
        }
        // 核验当前商品索引投影、商品标识、脱敏搜索条件元数据之间的约束，条件不满足时按当前分支拒绝或处理。
        if (!java.util.Objects.equals(projection.productId(), metadata.productId())) {
            // 拒绝上述非法或不一致状态，保留此步骤的完整性要求。
            throw new IllegalArgumentException("Selected knowledge evidence product binding does not match MySQL.");
        }
        // 校验分页或批次边界，确保读取量和候选窗口不超过当前接口约定。
        if (chunk == null || !candidate.chunkId().equals(chunk.documentId())
                || !candidate.sourceId().equals(chunk.sourceId()) || !candidate.versionId().equals(chunk.versionId())
                || !candidate.contentHash().equals(chunk.contentHash())
                || !java.util.Objects.equals(candidate.pageFrom(), chunk.pageFrom())
                || !java.util.Objects.equals(candidate.pageTo(), chunk.pageTo())) {
            // 拒绝上述非法或不一致状态，保留此步骤的完整性要求。
            throw new IllegalArgumentException("Selected knowledge evidence has no matching active chunk registration.");
        }
        // 返回Candidate对象。
        return new Candidate(candidate.sourceId(), candidate.versionId(), Long.toUnsignedString(chunk.chunkId()),
                // 传递来源起始页码、来源终止页码、正文SHA-256哈希，用于当前结果组装或下一步核验。
                candidate.pageFrom(), candidate.pageTo(), candidate.contentHash(), candidate.quote(),
                // 传递相关性分数、商品标识、知识正文，用于当前结果组装或下一步核验。
                candidate.score(), candidate.activeAndVerified(), projection.productId(), projection.content(),
                // 传递文档携带的业务版本，用于当前结果组装或下一步核验。
                metadata.sourceTitle(), metadata.sourceVersion());
    }
}
