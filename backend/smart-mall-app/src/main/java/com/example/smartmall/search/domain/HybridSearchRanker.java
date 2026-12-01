// 搜索领域模型、排序策略和存储端口所在包。
package com.example.smartmall.search.domain;

// 引入可追加列表，逐项组装候选、批次或条件。
import java.util.ArrayList;
// 引入排序规则组合工具，固定相关度及同分顺序。
import java.util.Comparator;
// 引入哈希集合，用于检查标识去重。
import java.util.HashSet;
// 引入有序列表，保留候选排名或批次顺序。
import java.util.List;
// 引入集合，用于唯一性检查或固定值白名单。
import java.util.Set;

/** Deterministic reciprocal-rank fusion for BM25 and vector candidate lists. */
// 对BM25和kNN排名做确定性的倒数排名融合，每路贡献为1/(k+排名)，并保留贡献来源供诊断。
public final class HybridSearchRanker {

    // RRF平滑参数取60，降低头部名次微小差异对两路融合的影响。
    public static final int DEFAULT_RRF_K = 60;

    // 注入HybridSearchRanker所需依赖；外部组件由Spring提供，测试可替换为受控实现。
    private HybridSearchRanker() {
    }

    // 将BM25和kNN排名按RRF合并、稳定排序并截取有界候选。
    public static List<FusedHit> fuse(List<RankedHit> bm25, List<RankedHit> knn,
            // 声明或传递rrfK（RRF平滑参数）、limit（读取条数上限），保持调用参数与当前业务范围一致。
            int rrfK, int limit) {
        // RRF平滑参数必须为正，最终返回上限必须处于1到100之间。
        if (rrfK < 1 || limit < 1 || limit > 100) {
            // 拒绝上述非法或不一致状态，保留此步骤的完整性要求。
            throw new IllegalArgumentException("rrfK must be positive and limit must be 1..100.");
        }
        // 取得关键词侧候选或首个值：检查渠道命中非空、标识唯一且分数有限，复制输入防止融合期间被修改。
        List<RankedHit> first = validateAndCopy(bm25, "BM25");
        // 取得向量侧候选或第二个值：检查渠道命中非空、标识唯一且分数有限，复制输入防止融合期间被修改。
        List<RankedHit> second = validateAndCopy(knn, "kNN");
        // 将HashMap对象作为accumulators。
        java.util.Map<String, Accumulator> accumulators = new java.util.HashMap<>();
        // 把一条渠道内的排名折算为倒数排名贡献，累加到同一文档。
        add(accumulators, first, rrfK, "BM25");
        // 把一条渠道内的排名折算为倒数排名贡献，累加到同一文档。
        add(accumulators, second, rrfK, "KNN");
        // 按当前业务规则转换并收集候选，保持排名和窗口边界。
        return accumulators.values().stream()
                // 把当前集合逐项转换为当前步骤所需的结果投影，保持输入顺序。
                .map(Accumulator::toHit)
                // 按RRF相关度及固定同分规则排序，再按请求的窗口截取结果。
                .sorted(Comparator.comparingDouble(FusedHit::rrfScore).reversed()
                        // 组合确定性的排序规则，同分时使用业务标识保证重复查询顺序稳定。
                        .thenComparing(FusedHit::documentId))
                // 按当前分页偏移及上限截取集合，避免返回窗口外的候选。
                .limit(limit)
                // 收集当前有序转换结果为列表，交给后续校验或响应组装。
                .toList();
    }

    // 检查渠道命中非空、标识唯一且分数有限，复制输入防止融合期间被修改。
    private static List<RankedHit> validateAndCopy(List<RankedHit> hits, String source) {
        // 每条召回渠道都必须提供列表，空列表可以参与融合，null不能表示正常空结果。
        if (hits == null) {
            // 拒绝上述非法或不一致状态，保留此步骤的完整性要求。
            throw new IllegalArgumentException(source + " hits must not be null.");
        }
        // 建立本批扫描的商品ID列表去重集合，用于检测重复标识或分块序号。
        Set<String> ids = new HashSet<>();
        // 创建可追加的copy，按本步骤处理顺序收集数据。
        List<RankedHit> copy = new ArrayList<>(hits.size());
        // 遍历当前召回命中，逐项处理并保持当前批次的业务约束。
        for (RankedHit hit : hits) {
            // 渠道命中必须带非空文档ID且原分数有限，避免非法值污染排序。
            if (hit == null || hit.documentId() == null || hit.documentId().isBlank()
                    || !Double.isFinite(hit.score())) {
                // 拒绝格式或范围不符合约定的参数，防止非法条件进入存储层。
                throw new IllegalArgumentException(source + " hit is invalid.");
            }
            // 同一路内同一文档只能出现一次，否则会被重复计算渠道贡献。
            if (!ids.add(hit.documentId())) {
                // 拒绝上述非法或不一致状态，保留此步骤的完整性要求。
                throw new IllegalArgumentException(source + " contains duplicate document IDs.");
            }
            // 把一条渠道内的排名折算为倒数排名贡献，累加到同一文档。
            copy.add(hit);
        }
        // 返回copy的不可变副本，避免调用方修改内部结果。
        return List.copyOf(copy);
    }

    // 把一条渠道内的排名折算为倒数排名贡献，累加到同一文档。
    private static void add(java.util.Map<String, Accumulator> accumulators,
            // 声明或传递hits（检索命中列表）、rrfK（RRF平滑参数）、retriever（召回渠道），保持调用参数与当前业务范围一致。
            List<RankedHit> hits, int rrfK, String retriever) {
        // 按原有顺序逐项处理，保留批次对应关系或从1开始的排名。
        for (int index = 0; index < hits.size(); index++) {
            // 根据当前标识或批次位置取得hit，供资格或一致性核验。
            RankedHit hit = hits.get(index);
            // 按文档ID取得或新建累加器，让两路中的同一文档共享融合分数。
            Accumulator accumulator = accumulators.computeIfAbsent(hit.documentId(),
                    // 传递检索文档标识，用于当前结果组装或下一步核验。
                    ignored -> new Accumulator(hit.documentId()));
            // 当前渠道排名从1开始，累加1/(rrfK+排名)，同时保留渠道、排名和原分数。
            accumulator.add(1.0 / (rrfK + index + 1), retriever, index + 1, hit.score());
        }
    }

    // 某个召回渠道中的文档ID及原始分数，列表顺序代表渠道排名。
    public record RankedHit(String documentId, double score) {
    }

    // 同一文档融合后的RRF分数及各渠道排名贡献。
    public record FusedHit(String documentId, double rrfScore,
            // 声明或传递contributions（各渠道排名贡献），保持调用参数与当前业务范围一致。
            List<Contribution> contributions) {
        // 复制渠道贡献明细，防止调用方事后修改已经排定的融合解释。
        public FusedHit {
            // 将各渠道排名贡献保存为不可变副本，缺省集合按当前规则处理，防止外部修改。
            contributions = List.copyOf(contributions);
        }
    }

    // 一条召回渠道对文档的贡献，记录渠道名、从1开始的排名与原分数。
    public record Contribution(String retriever, int rank, double sourceScore) {
    }

    // 按文档累加各召回渠道的RRF贡献，同时记录渠道排名和原始分数。
    private static final class Accumulator {
        // 保存检索文档标识，由当前对象后续步骤读取。
        private final String documentId;
        // 保存相关性分数，由当前对象后续步骤读取。
        private double score;
        // 创建可追加的各渠道排名贡献，按本步骤处理顺序收集数据。
        private final List<Contribution> contributions = new ArrayList<>();

        // 声明或传递documentId（检索文档标识），保持调用参数与当前业务范围一致。
        private Accumulator(String documentId) {
            // 保存检索文档标识，供该对象后续业务步骤使用。
            this.documentId = documentId;
        }

        // 把一条渠道内的排名折算为倒数排名贡献，累加到同一文档。
        private void add(double contribution, String retriever, int rank, double sourceScore) {
            // 将contribution作为相关性分数。
            score += contribution;
            // 把一条渠道内的排名折算为倒数排名贡献，累加到同一文档。
            contributions.add(new Contribution(retriever, rank, sourceScore));
        }

        // 将当前候选或ES投影转换为上层使用的命中模型。
        private FusedHit toHit() {
            // 返回FusedHit对象。
            return new FusedHit(documentId, score, contributions);
        }
    }
}
