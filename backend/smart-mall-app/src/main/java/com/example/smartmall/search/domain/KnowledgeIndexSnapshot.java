// 搜索领域模型、排序策略和存储端口所在包。
package com.example.smartmall.search.domain;

// 引入哈希集合，用于检查标识去重。
import java.util.HashSet;
// 引入有序列表，保留候选排名或批次顺序。
import java.util.List;
// 引入非空检查和可空值一致性比较工具。
import java.util.Objects;

/** One complete immutable knowledge version, not a fragment of a bulk batch. */
// 代表一个完整知识版本的不可变快照，要求分块来自同一来源和版本，序号连续且唯一。
public record KnowledgeIndexSnapshot(List<KnowledgeIndexDocument> documents) {

    // 复制完整分块列表，确保整个快照属于同一个知识版本且序号覆盖1到N。
    public KnowledgeIndexSnapshot {
        // 完整知识快照必须有1到10000个非空分块；不能把空批次当作完整版本发布。
        if (documents == null || documents.isEmpty() || documents.size() > 10_000
                || documents.stream().anyMatch(Objects::isNull)) {
            // 拒绝上述非法或不一致状态，保留此步骤的完整性要求。
            throw new IllegalArgumentException("A knowledge snapshot requires 1 to 10000 chunks.");
        }
        // 将完整知识版本分块列表保存为不可变副本，缺省集合按当前规则处理，防止外部修改。
        documents = List.copyOf(documents);
        // 计算关键词侧候选或首个值，使用已经校验过的当前批次或快照字段。
        var first = documents.getFirst();
        // 建立numbers去重集合，用于检测重复标识或分块序号。
        var numbers = new HashSet<Integer>();
        // 遍历完整快照中的文档，逐项处理并保持当前批次的业务约束。
        for (var document : documents) {
            // 所有分块的来源、版本和商品绑定一致；序号不超过快照大小且不得重复，因此可验证1到N连续覆盖。
            if (!document.sourceId().equals(first.sourceId()) || !document.versionId().equals(first.versionId())
                    || !Objects.equals(document.productId(), first.productId())
                    || document.chunkNo() > documents.size() || !numbers.add(document.chunkNo())) {
                // 拒绝上述非法或不一致状态，保留此步骤的完整性要求。
                throw new IllegalArgumentException("Snapshot must contain one version with consecutive unique chunks.");
            }
        }
    }

    // 传递知识版本标识，用于当前结果组装或下一步核验。
    public String versionId() { return documents.getFirst().versionId(); }
}
