// 搜索领域模型、排序策略和存储端口所在包。
package com.example.smartmall.search.domain;

// 引入Locale，提供集合、白名单、标识或基础数据工具。
import java.util.Locale;
// 引入非空检查和可空值一致性比较工具。
import java.util.Objects;
// 引入Pattern，提供集合、白名单、标识或基础数据工具。
import java.util.regex.Pattern;

/**
 * Naming and provisioning guard for the rebuildable product search read model.
 *
 * <p>The embedding dimension is intentionally nullable while OQ-02 is open.
 * A formal index may only be provisioned after the dimension has been locked.
 */
// 商品索引的命名、代际和向量维度契约；维度尚未锁定时允许持有配置，但禁止创建或写入正式索引。
public record ProductSearchIndexContract(
        // 声明或传递indexPrefix（部署索引命名空间），保持调用参数与当前业务范围一致。
        String indexPrefix,
        // 声明或传递version（商品或索引版本），保持调用参数与当前业务范围一致。
        int version,
        // 声明或传递embeddingDimensions（索引向量维度），保持调用参数与当前业务范围一致。
        Integer embeddingDimensions) {

    // 约束部署前缀为小写字母、数字、下划线或连字符，最长63字符。
    private static final Pattern INDEX_PREFIX = Pattern.compile("[a-z0-9](?:[a-z0-9_-]{0,62})");

    // 清理索引前缀，要求正版本；维度可暂未配置，但一旦提供必须为正。
    public ProductSearchIndexContract {
        // 要求部署索引命名空间存在；缺失时立即失败，不以默认值伪造必要业务输入。
        Objects.requireNonNull(indexPrefix, "indexPrefix must not be null");
        // 规范化部署索引命名空间的首尾空白或大小写，后续按固定格式和白名单检查。
        indexPrefix = indexPrefix.trim().toLowerCase(Locale.ROOT);
        // 前缀限定1到63个小写字母、数字、下划线或连字符，避免非法索引名。
        if (!INDEX_PREFIX.matcher(indexPrefix).matches()) {
            // 拒绝上述非法或不一致状态，保留此步骤的完整性要求。
            throw new IllegalArgumentException(
                    // 向调用方说明前缀字符集和长度要求。
                    "indexPrefix must be 1-63 lowercase letters, digits, '_' or '-'.");
        }
        // 代际版本必须从1开始。
        if (version < 1) {
            // 拒绝上述非法或不一致状态，保留此步骤的完整性要求。
            throw new IllegalArgumentException("version must be a positive integer.");
        }
        // 允许配置阶段维度为空；明确给出维度时必须为正数。
        if (embeddingDimensions != null && embeddingDimensions < 1) {
            // 拒绝上述非法或不一致状态，保留此步骤的完整性要求。
            throw new IllegalArgumentException("embeddingDimensions must be positive when supplied.");
        }
    }

    // 按部署前缀和版本号推导物理索引名称。
    public String physicalIndexName() {
        // 返回本步骤结果：按部署前缀和版本号推导物理索引名称。
        return indexPrefix + "_product_v" + version;
    }

    // 推导此部署命名空间唯一的搜索读别名。
    public String readAlias() {
        // 返回本步骤结果：推导此部署命名空间唯一的搜索读别名。
        return indexPrefix + "_product_read";
    }

    // 判断配置中是否已经固定向量维度。
    public boolean embeddingDimensionLocked() {
        // 返回本步骤结果：判断配置中是否已经固定向量维度。
        return embeddingDimensions != null;
    }

    // 在创建或访问正式商品索引前要求向量维度已经锁定。
    public void requireProvisionable() {
        // 正式创建或访问商品索引前必须锁定向量维度。
        if (!embeddingDimensionLocked()) {
            // 拒绝上述非法或不一致状态，保留此步骤的完整性要求。
            throw new IllegalStateException(
                    // 维度尚未锁定时明确拒绝创建索引，避免形成不可兼容的mapping。
                    "Cannot provision product search index before OQ-02 locks embedding dimension.");
        }
    }
}
