// 搜索用例编排、后台索引任务及跨模块应用边界所在包。
package com.example.smartmall.search.application;

// 引入KnowledgeEvidenceService，将知识检索结果转换为RAG证据与引用。
import com.example.smartmall.rag.application.KnowledgeEvidenceService;
// 引入HybridSearchRanker，用于对BM25和kNN排名做确定性的倒数排名融合，每路贡献为1/(k+排名)，并保留贡献来源供诊断。
import com.example.smartmall.search.domain.HybridSearchRanker;
// 引入KnowledgeHybridSearchResult，用于保存知识BM25与kNN候选、各路命中数、耗时和模型降级原因。
import com.example.smartmall.search.domain.KnowledgeHybridSearchResult;
// 引入KnowledgeSearchHit，用于知识检索返回的安全证据投影，校验正文哈希与来源、版本、页码、分数，供后续引用核验。
import com.example.smartmall.search.domain.KnowledgeSearchHit;
// 引入哈希映射，按文档或商品标识归并结果。
import java.util.HashMap;
// 引入有序列表，保留候选排名或批次顺序。
import java.util.List;
// 引入键值映射，用于按标识定位投影或生成结构化字段。
import java.util.Map;
// 引入Service，把应用服务或适配器注册到Spring容器。
import org.springframework.stereotype.Service;

/** Bridges verified knowledge retrieval to the RAG evidence gate without calling a model. */
// 注册为Spring应用服务，由容器注入本用例依赖。
@Service
// 按RRF排列知识候选，校验两路命中内容一致，将ES向量分数还原为非负余弦相似度后交给RAG证据门槛判定。
public class KnowledgeHybridEvidenceService {

    // 保存RAG证据门槛服务，由当前对象后续步骤读取。
    private final KnowledgeEvidenceService evidenceService;

    // 注入KnowledgeHybridEvidenceService所需依赖；外部组件由Spring提供，测试可替换为受控实现。
    public KnowledgeHybridEvidenceService(KnowledgeEvidenceService evidenceService) {
        // 保存RAG证据门槛服务，供该对象后续业务步骤使用。
        this.evidenceService = evidenceService;
    }

    // 融合知识排名并生成可验证证据候选，再按引用数量和相似度门槛进行证据判定。
    public KnowledgeEvidenceService.Decision evaluate(KnowledgeHybridSearchResult retrieval) {
        // 返回本步骤结果：融合知识排名并生成可验证证据候选，再按引用数量和相似度门槛进行证据判定。
        return evaluate(retrieval,KnowledgeEvidenceService.DEFAULT_MAX_INJECTED_CHUNKS);
    }

    // 融合知识排名并生成可验证证据候选，再按引用数量和相似度门槛进行证据判定。
    public KnowledgeEvidenceService.Decision evaluate(KnowledgeHybridSearchResult retrieval,int maxCitations) {
        // 返回本步骤结果：融合知识排名并生成可验证证据候选，再按引用数量和相似度门槛进行证据判定。
        return evaluate(retrieval,maxCitations,KnowledgeEvidenceService.DEFAULT_MINIMUM_SCORE);
    }

    // 融合知识排名并生成可验证证据候选，再按引用数量和相似度门槛进行证据判定。
    public KnowledgeEvidenceService.Decision evaluate(KnowledgeHybridSearchResult retrieval,int maxCitations,double minimumScore) {
        // 并行检索服务缺失时按当前约定返回空值或拒绝，不能当作有效记录继续处理。
        if (retrieval == null) {
            // 拒绝上述非法或不一致状态，保留此步骤的完整性要求。
            throw new IllegalArgumentException("Knowledge retrieval result is required.");
        }
        // 取得fused：将BM25和kNN排名按RRF合并、稳定排序并截取有界候选。
        List<HybridSearchRanker.FusedHit> fused = HybridSearchRanker.fuse(
                // 只保留命中ID与渠道原分数，转换为RRF融合的有序输入。
                ranked(retrieval.keywordHits()), ranked(retrieval.semanticHits()),
                // 融合使用默认RRF平滑值60，候选上限100；此处只决定排名，不把RRF值当语义可信度。
                HybridSearchRanker.DEFAULT_RRF_K, 100);
        // 建立按文档ID建立的命中投影表，按业务标识或字段名归并后续数据。
        Map<String, KnowledgeSearchHit> projections = new HashMap<>();
        // 传递关键词命中、知识分块文档标识，用于当前结果组装或下一步核验。
        retrieval.keywordHits().forEach(hit -> projections.put(hit.chunkId(), hit));
        // 传递向量命中、知识分块文档标识，用于当前结果组装或下一步核验。
        retrieval.semanticHits().forEach(hit -> projections.merge(hit.chunkId(), hit,
                // 同一分块的两路内容必须一致，且优先保留kNN投影以取得原始语义分数。
                KnowledgeHybridEvidenceService::preferVerifiedProjection));

        // 计算经过资格复核的候选：把当前集合逐项转换为当前步骤所需的结果投影，保持输入顺序。
        List<KnowledgeEvidenceService.Candidate> candidates = fused.stream().map((fusedHit) -> {
            // 根据当前标识或批次位置取得hit，供资格或一致性核验。
            KnowledgeSearchHit hit = projections.get(fusedHit.documentId());
            // hit缺失时按当前约定返回空值或拒绝，不能当作有效记录继续处理。
            if (hit == null) {
                // 拒绝上述非法或不一致状态，保留此步骤的完整性要求。
                throw new IllegalArgumentException("Fused knowledge hit has no projection.");
            }
            // 取得evidenceScore：将ES余弦kNN分数按max(0, 2*score-1)还原为非负余弦相似度；没有有效语义命中时取0。
            double evidenceScore = semanticScore(retrieval.semanticHits(), hit.chunkId());
            // 返回Candidate对象。
            return new KnowledgeEvidenceService.Candidate(hit.sourceId(), hit.versionId(), hit.chunkId(),
                    // 传递来源起始页码、来源终止页码、正文SHA-256哈希、知识正文，用于当前结果组装或下一步核验。
                    hit.pageFrom(), hit.pageTo(), hit.contentHash(), hit.content(), evidenceScore,
                    // 候选已从活跃版本范围读取并核验；融合列表位置加1作为证据排序名次。
                    true, fused.indexOf(fusedHit) + 1);
        }).toList();
        // 返回本步骤结果：融合知识排名并生成可验证证据候选，再按引用数量和相似度门槛进行证据判定。
        return evidenceService.evaluate(candidates,KnowledgeEvidenceService.DEFAULT_MINIMUM_EVIDENCE,
                // 门槛同时限制证据最低相似度、最多引用条数和单条最大引用长度。
                minimumScore,maxCitations,KnowledgeEvidenceService.DEFAULT_MAX_QUOTE_LENGTH);
    }

    // 两路命中必须具有相同出处和正文；一致时优先保留kNN投影以使用语义分数。
    private static KnowledgeSearchHit preferVerifiedProjection(KnowledgeSearchHit first,
            // 声明或传递second（向量侧候选或第二个值），保持调用参数与当前业务范围一致。
            KnowledgeSearchHit second) {
        // 核验关键词侧候选或首个值、向量侧候选或第二个值之间的约束，条件不满足时按当前分支拒绝或处理。
        if (!sameProjection(first, second)) {
            // 当前状态或确认范围已变化，要求刷新后重新确认。
            throw new IllegalArgumentException("Knowledge retrievers returned conflicting projections.");
        }
        // 返回本步骤结果：两路命中必须具有相同出处和正文；一致时优先保留kNN投影以使用语义分数。
        return second.retriever().name().equals("KNN") ? second : first;
    }

    // 逐项比较两路知识命中的来源、版本、商品绑定、页码、哈希和正文。
    private static boolean sameProjection(KnowledgeSearchHit first, KnowledgeSearchHit second) {
        // 返回本步骤结果：逐项比较两路知识命中的来源、版本、商品绑定、页码、哈希和正文。
        return first.sourceId().equals(second.sourceId())
                && first.versionId().equals(second.versionId())
                && java.util.Objects.equals(first.productId(), second.productId())
                && java.util.Objects.equals(first.pageFrom(), second.pageFrom())
                && java.util.Objects.equals(first.pageTo(), second.pageTo())
                && first.contentHash().equals(second.contentHash())
                && first.content().equals(second.content());
    }

    // 将ES余弦kNN分数按max(0, 2*score-1)还原为非负余弦相似度；没有有效语义命中时取0。
    private static double semanticScore(List<KnowledgeSearchHit> semanticHits, String chunkId) {
        // 过滤缺失或不符合当前条件的数据，避免非法投影进入最终结果。
        return semanticHits.stream().filter(hit -> hit.chunkId().equals(chunkId))
                // 只取当前知识分块合法的语义分数，排除超出ES余弦分数范围的值。
                .mapToDouble(KnowledgeSearchHit::score).filter(score -> score >= 0 && score <= 1)
                // ES cosine kNN returns (1 + cosine) / 2. Evidence uses nonnegative cosine, not _score.
                // 按ES余弦分数公式还原相似度并截断负值，证据门槛使用这个相似度。
                .map(score -> Math.max(0.0d,2.0d*score-1.0d))
                // 没有有效语义命中时使用0分，不能以BM25分数冒充语义可信度。
                .findFirst().orElse(0.0d);
    }

    // 只保留命中ID与渠道原分数，转换为RRF融合的有序输入。
    private static List<HybridSearchRanker.RankedHit> ranked(List<KnowledgeSearchHit> hits) {
        // 按当前已校验字段构造RankedHit，交给调用方使用。
        return hits.stream().map(hit -> new HybridSearchRanker.RankedHit(hit.chunkId(), hit.score())).toList();
    }
}
