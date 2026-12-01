// ES、SQL、Redis适配器和搜索执行配置所在包。
package com.example.smartmall.search.infrastructure;

// 引入DeploymentResourceProperties，提供当前搜索实现需要的DeploymentResourceProperties类型契约。
import com.example.smartmall.bootstrap.config.DeploymentResourceProperties;
// 引入ProductSearchIndexContract，用于商品索引的命名、代际和向量维度契约。
import com.example.smartmall.search.domain.ProductSearchIndexContract;
// 引入ConfigurationProperties，绑定配置默认值或根据功能开关注册组件。
import org.springframework.boot.context.properties.ConfigurationProperties;

/** Configuration for the rebuildable product search read model. */
// 把对应配置前缀绑定到强类型参数，启动时统一校验。
@ConfigurationProperties(prefix = "smart-mall.search.product")
// 为配置提供本类声明的默认值，再由完整构造器校验运行开关、容量和时间边界。
public record ProductSearchIndexProperties(
        // 声明或传递version（商品或索引版本），保持调用参数与当前业务范围一致。
        Integer version,
        // 声明或传递embeddingDimensions（索引向量维度），保持调用参数与当前业务范围一致。
        Integer embeddingDimensions,
        // 声明或传递analyzer（分词器），保持调用参数与当前业务范围一致。
        String analyzer) {

    // 创建不可变值对象时规范化输入并校验本模型的不变量，集合使用防御性副本。
    public ProductSearchIndexProperties {
        // 计算并保存商品或索引版本，供当前步骤的后续校验或结果组装使用。
        version = version == null ? 1 : version;
        // 规范化分词器的首尾空白或大小写，后续按固定格式和白名单检查。
        analyzer = analyzer == null || analyzer.isBlank() ? "ik_max_word" : analyzer.trim();
    }

    // 组合当前分词器与模型描述，核验维度已固定且可用于当前索引。
    public ProductSearchIndexContract contract(DeploymentResourceProperties deployment) {
        // 缺少必需数据或值不满足约束时拒绝继续，避免把不完整输入带入后续处理。
        if (deployment == null || deployment.elasticsearchIndexPrefix() == null
                || deployment.elasticsearchIndexPrefix().isBlank()) {
            // 拒绝上述非法或不一致状态，保留此步骤的完整性要求。
            throw new IllegalStateException("Elasticsearch index prefix is not configured.");
        }
        // 返回商品索引的命名、代际和向量维度契约对象。
        return new ProductSearchIndexContract(deployment.elasticsearchIndexPrefix(), version,
                embeddingDimensions);
    }
}
