// 搜索领域模型、排序策略和存储端口所在包。
package com.example.smartmall.search.domain;

// 引入BigInteger，精确表示金额或检查无符号ID范围。
import java.math.BigInteger;
// 引入有序列表，保留候选排名或批次顺序。
import java.util.List;

/** One bounded read-only query against the published knowledge alias. */
// 对已发布知识别名的一次有界召回，必须携带已验证活跃版本白名单，并在文本和向量中选择一种。
public record KnowledgeSearchQuery(String text, String sourceId, String productId,
        // 声明或传递embedding（查询或文档向量）、limit（读取条数上限），保持调用参数与当前业务范围一致。
        List<String> activeVersionIds, List<Double> embedding, int limit) {

    // 知识标识允许的无符号BIGINT最大值。
    private static final BigInteger MAX_ID = new BigInteger("18446744073709551615");

    // 规范化可选ID和文本，固定活跃版本白名单，并要求文本或非零向量二选一。
    public KnowledgeSearchQuery {
        // 规范化查询文本的首尾空白或大小写，后续按固定格式和白名单检查。
        text = text == null ? "" : text.strip();
        // 单路知识查询文本最长200字符；向量查询可以把文本留空。
        if (text.length() > 200) {
            // 拒绝上述非法或不一致状态，保留此步骤的完整性要求。
            throw new IllegalArgumentException("Knowledge query text must be at most 200 characters.");
        }
        // 取得知识来源标识：清理可选十进制标识并检查格式及数值范围。
        sourceId = normalizeId(sourceId, "sourceId");
        // 取得商品标识：清理可选十进制标识并检查格式及数值范围。
        productId = normalizeId(productId, "productId");
        // 召回必须限定在1到10000个唯一、规范的活跃版本ID内，不能省略白名单。
        if (activeVersionIds == null || activeVersionIds.isEmpty() || activeVersionIds.size() > 10_000
                || activeVersionIds.stream().anyMatch(value -> value == null || value.isBlank()
                    // 每个白名单ID必须已经规范化，不能靠首尾空白形成不同值绕过去重。
                    || !value.equals(normalizeId(value, "activeVersionId")))
                || activeVersionIds.stream().distinct().count() != activeVersionIds.size()) {
            // 拒绝上述非法或不一致状态，保留此步骤的完整性要求。
            throw new IllegalArgumentException("Knowledge search requires unique active version IDs.");
        }
        // 将已验证活跃知识版本白名单保存为不可变副本，缺省集合按当前规则处理，防止外部修改。
        activeVersionIds = List.copyOf(activeVersionIds);
        // 每路只允许返回1到10个知识分块。
        if (limit < 1 || limit > 10) {
            // 拒绝上述非法或不一致状态，保留此步骤的完整性要求。
            throw new IllegalArgumentException("Knowledge query limit must be between 1 and 10.");
        }
        // 有向量时逐项检查非空、有限double且转为float32后仍有限。
        if (embedding != null && embedding.stream().anyMatch(value -> value == null
                // 禁止NaN、无穷大和float32溢出元素进入ES查询。
                || !Double.isFinite(value) || !Float.isFinite(value.floatValue()))) {
            // 拒绝上述非法或不一致状态，保留此步骤的完整性要求。
            throw new IllegalArgumentException("Knowledge query vector must contain finite float32 numbers.");
        }
        // 将查询或文档向量保存为不可变副本，缺省集合按当前规则处理，防止外部修改。
        embedding = embedding == null ? List.of() : List.copyOf(embedding);
        // 余弦检索不能使用在float32精度下全为零的向量。
        if (!embedding.isEmpty() && embedding.stream().allMatch(value -> value.floatValue() == 0)) {
            // 拒绝上述非法或不一致状态，保留此步骤的完整性要求。
            throw new IllegalArgumentException("Knowledge query vector must be non-zero.");
        }
        // 有效文本与非空向量必须恰好存在一种；两者都没有或同时存在均拒绝。
        if (text.isBlank() == embedding.isEmpty()) {
            // 拒绝上述非法或不一致状态，保留此步骤的完整性要求。
            throw new IllegalArgumentException("Knowledge query must contain either text or a vector.");
        }
    }

    // 根据向量列表是否为空判断当前是否走kNN。
    public boolean vectorQuery() {
        // 返回本步骤结果：根据向量列表是否为空判断当前是否走kNN。
        return !embedding.isEmpty();
    }

    // 将查询形态映射为BM25或KNN渠道。
    public KnowledgeSearchRetriever retriever() {
        // 返回本步骤结果：将查询形态映射为BM25或KNN渠道。
        return vectorQuery() ? KnowledgeSearchRetriever.KNN : KnowledgeSearchRetriever.BM25;
    }

    // 构造带有效文本、活跃版本白名单和范围过滤的知识BM25查询。
    public static KnowledgeSearchQuery keyword(String text, String sourceId, String productId,
            // 声明或传递activeVersionIds（已验证活跃知识版本白名单）、limit（读取条数上限），保持调用参数与当前业务范围一致。
            List<String> activeVersionIds, int limit) {
        // 返回对已发布知识别名的一次有界召回对象。
        return new KnowledgeSearchQuery(text, sourceId, productId, activeVersionIds, List.of(), limit);
    }

    // 构造带向量、活跃版本白名单和同一范围过滤的知识kNN查询。
    public static KnowledgeSearchQuery vector(List<Double> embedding, String sourceId, String productId,
            // 声明或传递activeVersionIds（已验证活跃知识版本白名单）、limit（读取条数上限），保持调用参数与当前业务范围一致。
            List<String> activeVersionIds, int limit) {
        // 返回对已发布知识别名的一次有界召回对象。
        return new KnowledgeSearchQuery("", sourceId, productId, activeVersionIds, embedding, limit);
    }

    // 清理可选十进制标识并检查格式及数值范围。
    private static String normalizeId(String value, String field) {
        // 可选来源/商品ID缺失时不附加该过滤。
        if (value == null || value.isBlank()) {
            // 返回未设置值。
            return null;
        }
        // 规范化去除首尾空白后的输入的首尾空白或大小写，后续按固定格式和白名单检查。
        String normalized = value.strip();
        // 可选ID必须符合规范正十进制格式且不超过无符号BIGINT上限。
        if (!normalized.matches("[1-9][0-9]{0,19}")
                // 以BigInteger检查ID上界，避免长整型转换溢出。
                || new BigInteger(normalized).compareTo(MAX_ID) > 0) {
            // 拒绝上述非法或不一致状态，保留此步骤的完整性要求。
            throw new IllegalArgumentException(field + " must be an unsigned decimal ID.");
        }
        // 返回去除首尾空白后的输入。
        return normalized;
    }
}
