// 搜索领域模型、排序策略和存储端口所在包。
package com.example.smartmall.search.domain;

// 引入BigInteger，精确表示金额或检查无符号ID范围。
import java.math.BigInteger;

/** User-facing portion of a bounded knowledge hybrid retrieval request. */
// 知识混合检索的用户输入，约束查询文本及可选来源、商品标识；活跃版本白名单由应用层提供。
public record KnowledgeHybridSearchQuery(String text, String sourceId, String productId) {
    // 清理查询文本并校验可选来源/商品标识，限制知识检索输入范围。
    public KnowledgeHybridSearchQuery {
        // 规范化查询文本的首尾空白或大小写，后续按固定格式和白名单检查。
        text = text == null ? "" : text.strip();
        // 知识混合查询必须包含1到200字符的有效文本。
        if (text.isBlank() || text.length() > 200) {
            // 拒绝上述非法或不一致状态，保留此步骤的完整性要求。
            throw new IllegalArgumentException("Knowledge hybrid query text must contain 1 to 200 characters.");
        }
        // 取得知识来源标识：清理可选十进制标识并检查格式及数值范围。
        sourceId = normalizeId(sourceId, "sourceId");
        // 取得商品标识：清理可选十进制标识并检查格式及数值范围。
        productId = normalizeId(productId, "productId");
    }

    // 为用户查询补齐已验证活跃版本白名单，生成有界知识BM25请求。
    public KnowledgeSearchQuery keyword(java.util.List<String> activeVersionIds, int limit) {
        // 把同一文本及来源/商品约束与SQL给出的活跃版本白名单组成BM25查询。
        return KnowledgeSearchQuery.keyword(text, sourceId, productId, activeVersionIds, limit);
    }

    // 将模型向量与相同版本范围组成有界知识kNN请求。
    public KnowledgeSearchQuery vector(java.util.List<Double> embedding,
            // 声明或传递activeVersionIds（已验证活跃知识版本白名单）、limit（读取条数上限），保持调用参数与当前业务范围一致。
            java.util.List<String> activeVersionIds, int limit) {
        // 把生成的向量与相同活跃版本白名单、来源/商品条件组成kNN查询。
        return KnowledgeSearchQuery.vector(embedding, sourceId, productId, activeVersionIds, limit);
    }

    // 清理可选十进制标识并检查格式及数值范围。
    private static String normalizeId(String value, String field) {
        // 未提供可选来源或商品ID时不附加该条件。
        if (value == null || value.isBlank()) {
            // 返回未设置值。
            return null;
        }
        // 规范化去除首尾空白后的输入的首尾空白或大小写，后续按固定格式和白名单检查。
        String normalized = value.strip();
        // 仅接受无前导零的正十进制ID，最长20位。
        if (!normalized.matches("[1-9][0-9]{0,19}")) {
            // 拒绝上述非法或不一致状态，保留此步骤的完整性要求。
            throw new IllegalArgumentException(field + " must be an unsigned decimal ID.");
        }
        // 即使格式正确也必须不超过无符号BIGINT上限18446744073709551615。
        if (new BigInteger(normalized).compareTo(new BigInteger("18446744073709551615")) > 0) {
            // 拒绝上述非法或不一致状态，保留此步骤的完整性要求。
            throw new IllegalArgumentException(field + " exceeds the unsigned BIGINT range.");
        }
        // 返回去除首尾空白后的输入。
        return normalized;
    }
}
