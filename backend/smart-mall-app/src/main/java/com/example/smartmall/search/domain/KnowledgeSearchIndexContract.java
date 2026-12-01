// 搜索领域模型、排序策略和存储端口所在包。
package com.example.smartmall.search.domain;

// 引入Locale，提供集合、白名单、标识或基础数据工具。
import java.util.Locale;
// 引入非空检查和可空值一致性比较工具。
import java.util.Objects;
// 引入Pattern，提供集合、白名单、标识或基础数据工具。
import java.util.regex.Pattern;

/** Immutable naming and dimension contract for versioned knowledge indices. */
// 约束知识索引命名空间、版本、向量维度与分词器，派生物理索引名和统一读别名。
public record KnowledgeSearchIndexContract(String indexPrefix, int version,
        // 声明或传递embeddingDimensions（索引向量维度）、analyzer（分词器），保持调用参数与当前业务范围一致。
        Integer embeddingDimensions, String analyzer) {

    // 限制知识索引前缀的字符集和长度，避免非法索引名。
    private static final Pattern PREFIX = Pattern.compile("[a-z0-9](?:[a-z0-9_-]{0,62})");

    // 固定知识索引前缀、正版本、已锁定向量维度和非空分词器。
    public KnowledgeSearchIndexContract {
        // 要求部署索引命名空间存在；缺失时立即失败，不以默认值伪造必要业务输入。
        Objects.requireNonNull(indexPrefix, "indexPrefix must not be null");
        // 要求分词器存在；缺失时立即失败，不以默认值伪造必要业务输入。
        Objects.requireNonNull(analyzer, "analyzer must not be null");
        // 规范化部署索引命名空间的首尾空白或大小写，后续按固定格式和白名单检查。
        indexPrefix = indexPrefix.trim().toLowerCase(Locale.ROOT);
        // 规范化分词器的首尾空白或大小写，后续按固定格式和白名单检查。
        analyzer = analyzer.trim();
        // 知识索引前缀必须为1到63个小写字母、数字、下划线或连字符。
        if (!PREFIX.matcher(indexPrefix).matches()) {
            // 拒绝上述非法或不一致状态，保留此步骤的完整性要求。
            throw new IllegalArgumentException("indexPrefix must be 1-63 lowercase characters");
        }
        // 索引版本从1开始，禁止生成零或负代际名称。
        if (version < 1) {
            // 拒绝上述非法或不一致状态，保留此步骤的完整性要求。
            throw new IllegalArgumentException("version must be positive");
        }
        // 知识索引创建前必须明确正数向量维度，不能依赖动态推断。
        if (embeddingDimensions == null || embeddingDimensions < 1) {
            // 拒绝上述非法或不一致状态，保留此步骤的完整性要求。
            throw new IllegalArgumentException("embeddingDimensions must be locked before provisioning");
        }
        // 分词器名称不能为空，以免已有mapping与查询分析器不一致。
        if (analyzer.isBlank()) {
            // 拒绝上述非法或不一致状态，保留此步骤的完整性要求。
            throw new IllegalArgumentException("analyzer must not be blank");
        }
    }

    // 按部署前缀和版本号推导物理索引名称。
    public String physicalIndexName() {
        // 返回本步骤结果：按部署前缀和版本号推导物理索引名称。
        return indexPrefix + "_knowledge_chunk_v" + version;
    }

    // 推导此部署命名空间唯一的搜索读别名。
    public String readAlias() {
        // 返回本步骤结果：推导此部署命名空间唯一的搜索读别名。
        return indexPrefix + "_knowledge_active";
    }
}
