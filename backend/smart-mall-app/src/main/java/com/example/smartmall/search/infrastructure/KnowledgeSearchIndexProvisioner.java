// ES、SQL、Redis适配器和搜索执行配置所在包。
package com.example.smartmall.search.infrastructure;

// 引入DeploymentResourceProperties，提供当前搜索实现需要的DeploymentResourceProperties类型契约。
import com.example.smartmall.bootstrap.config.DeploymentResourceProperties;
// 引入KnowledgeSearchIndexContract，用于约束知识索引命名空间、版本、向量维度与分词器，派生物理索引名和统一读别名。
import com.example.smartmall.search.domain.KnowledgeSearchIndexContract;
// 引入键值映射，用于按标识定位投影或生成结构化字段。
import java.util.Map;
// 引入ElasticsearchOperations，访问物理索引、mapping和别名管理能力。
import org.springframework.data.elasticsearch.core.ElasticsearchOperations;
// 引入Document，访问物理索引、mapping和别名管理能力。
import org.springframework.data.elasticsearch.core.document.Document;
// 引入AliasAction，访问物理索引、mapping和别名管理能力。
import org.springframework.data.elasticsearch.core.index.AliasAction;
// 引入AliasActionParameters，访问物理索引、mapping和别名管理能力。
import org.springframework.data.elasticsearch.core.index.AliasActionParameters;
// 引入AliasActions，访问物理索引、mapping和别名管理能力。
import org.springframework.data.elasticsearch.core.index.AliasActions;
// 引入IndexCoordinates，访问物理索引、mapping和别名管理能力。
import org.springframework.data.elasticsearch.core.mapping.IndexCoordinates;
// 引入Service，把应用服务或适配器注册到Spring容器。
import org.springframework.stereotype.Service;

/** Creates a versioned knowledge index and switches its read alias atomically. */
// 注册为Spring应用服务，由容器注入本用例依赖。
@Service
// 创建并核验知识索引mapping，安全建立或切换知识读别名；已有索引契约不符时要求使用新版本。
public class KnowledgeSearchIndexProvisioner {

    // 保存Spring Data索引管理接口，由当前对象后续步骤读取。
    private final ElasticsearchOperations operations;
    // 保存部署资源命名规则，由当前对象后续步骤读取。
    private final DeploymentResourceProperties deployment;
    // 保存当前功能配置，由当前对象后续步骤读取。
    private final KnowledgeSearchIndexProperties properties;

    // 注入KnowledgeSearchIndexProvisioner所需依赖；外部组件由Spring提供，测试可替换为受控实现。
    public KnowledgeSearchIndexProvisioner(ElasticsearchOperations operations,
            // 声明或传递deployment（部署资源命名规则）、properties（当前功能配置），保持调用参数与当前业务范围一致。
            DeploymentResourceProperties deployment, KnowledgeSearchIndexProperties properties) {
        // 保存Spring Data索引管理接口，供该对象后续业务步骤使用。
        this.operations = operations;
        // 保存部署资源命名规则，供该对象后续业务步骤使用。
        this.deployment = deployment;
        // 保存当前功能配置，供该对象后续业务步骤使用。
        this.properties = properties;
    }

    // 确保物理索引存在且mapping符合当前契约；已有字段不兼容时拒绝原地变更。
    public KnowledgeSearchIndexContract provision() {
        // 只读取当前部署索引契约，查询路径不会因此创建索引或发布别名。
        KnowledgeSearchIndexContract contract = configuredContract();
        // 取得本次明确物理索引的管理句柄，用于核验存在性、mapping或读别名。
        var indexOperations = operations.indexOps(IndexCoordinates.of(contract.physicalIndexName()));
        // 商品知识检索允许绑定当前商品的片段或没有商品绑定的通用片段，至少满足其中一种。
        if (!indexOperations.exists()) {
            // 核验当前物理索引管理句柄、当前知识召回策略、索引契约之间的约束，条件不满足时按当前分支拒绝或处理。
            if (!indexOperations.create(settings(contract), mapping(contract))) {
                // 拒绝上述非法或不一致状态，保留此步骤的完整性要求。
                throw new IllegalStateException("Knowledge index could not be created.");
            }
        }
        // 取得首个mapping不兼容字段路径：递归比较现有mapping与预期契约，返回首个不兼容字段路径。
        String mismatch = contractMismatch(indexOperations.getMapping(), mapping(contract), "mapping");
        // 发现mapping不兼容位置就停止；已有索引不能原地当作符合新契约。
        if (mismatch != null) {
            // 拒绝上述非法或不一致状态，保留此步骤的完整性要求。
            throw new IllegalStateException(
                    "Knowledge index contract mismatch at " + mismatch + "; use a new index version.");
        }
        // 返回索引契约。
        return contract;
    }

    // 只根据部署与索引配置构造契约，不在此方法内创建或发布索引。
    public KnowledgeSearchIndexContract configuredContract() {
        // 返回本步骤结果：只根据部署与索引配置构造契约，不在此方法内创建或发布索引。
        return properties.contract(deployment);
    }

    /** Per-document jobs may initialize the alias but must never replace another generation. */
    // 检查或建立读别名，使经过验证的物理索引成为可读入口。
    public KnowledgeSearchIndexContract ensureReadAlias(String verifiedPhysicalIndex) {
        // 只读取当前部署索引契约，查询路径不会因此创建索引或发布别名。
        var contract = configuredContract();
        // 核验索引契约之间的约束，条件不满足时按当前分支拒绝或处理。
        if (!contract.physicalIndexName().equals(verifiedPhysicalIndex)) {
            // 拒绝上述非法或不一致状态，保留此步骤的完整性要求。
            throw new IllegalStateException("Verified knowledge index differs from the configured generation.");
        }
        // 取得本次明确物理索引的管理句柄，用于核验存在性、mapping或读别名。
        var indexOperations = operations.indexOps(IndexCoordinates.of(contract.physicalIndexName()));
        // 保存当前读别名绑定，由当前对象后续步骤读取。
        Map<String, java.util.Set<org.springframework.data.elasticsearch.core.index.AliasData>> aliases;
        // 将此阶段依赖访问纳入错误边界，只允许完整成功的结果继续流转。
        try {
            // 读取当前读别名的真实绑定，检查唯一指向及发布状态。
            aliases = indexOperations.getAliases(contract.readAlias());
        // 索引或别名缺失时按当前步骤的缺失规则处理，不误当作已经发布。
        } catch (org.springframework.data.elasticsearch.ResourceNotFoundException exception) {
            // 将空的不可变集合作为当前读别名绑定。
            aliases = Map.of();
        }
        // 当前读别名绑定缺失时按当前约定返回空值或拒绝，不能当作有效记录继续处理。
        if (aliases == null) {
            // 拒绝上述非法或不一致状态，保留此步骤的完整性要求。
            throw new IllegalStateException("Knowledge alias state could not be read.");
        }
        // 处理没有可用记录的情况，不从空集合读取首项或伪造已有业务记录。
        if (!aliases.isEmpty() && !aliases.keySet().equals(java.util.Set.of(verifiedPhysicalIndex))) {
            // 拒绝上述非法或不一致状态，保留此步骤的完整性要求。
            throw new IllegalStateException("Knowledge alias points to another generation; a full rebuild is required.");
        }
        // 处理没有可用记录的情况，不从空集合读取首项或伪造已有业务记录。
        if (aliases.isEmpty()) {
            // 按服务端枚举选择固定策略，避免用户输入直接成为排序或执行表达式。
            switchReadAlias(null);
        }
        // 读取当前读别名的真实绑定，检查唯一指向及发布状态。
        var confirmed = indexOperations.getAliases(contract.readAlias());
        // 缺少必需数据或值不满足约束时拒绝继续，避免把不完整输入带入后续处理。
        if (confirmed == null || !confirmed.keySet().equals(java.util.Set.of(verifiedPhysicalIndex))) {
            // 拒绝上述非法或不一致状态，保留此步骤的完整性要求。
            throw new IllegalStateException("Knowledge read alias could not be confirmed.");
        }
        // 返回索引契约。
        return contract;
    }

    // 递归比较现有mapping与预期契约，返回首个不兼容字段路径。
    private String contractMismatch(Map<?, ?> actual, Map<?, ?> expected, String path) {
        // 实际读回字段值或文档缺失时按当前约定返回空值或拒绝，不能当作有效记录继续处理。
        if (actual == null) {
            // 返回path。
            return path;
        }
        // 逐个检查预期契约字段，定位已有mapping与要求不兼容的位置。
        for (var entry : expected.entrySet()) {
            // 计算并保存mapping实际字段值，供当前步骤的后续校验或结果组装使用。
            Object actualValue = actual.get(entry.getKey());
            // 计算并保存mapping预期字段值，供当前步骤的后续校验或结果组装使用。
            Object expectedValue = entry.getValue();
            // ES omits search_analyzer when it inherits analyzer.
            // ES可能省略继承analyzer的search_analyzer字段，此时按实际analyzer比较，避免误报兼容mapping。
            if ("search_analyzer".equals(entry.getKey()) && actualValue == null) {
                // 按ES继承规则以analyzer补足省略的search_analyzer实际值，再继续契约比较。
                actualValue = actual.get("analyzer");
            }
            // 预期字段为嵌套mapping时递归比较其全部子字段。
            if (expectedValue instanceof Map<?, ?> expectedMap) {
                // 预期为对象但实际不是对象时，返回当前字段作为契约不兼容路径。
                if (!(actualValue instanceof Map<?, ?> actualMap)) {
                    // 返回本步骤结果：递归比较现有mapping与预期契约，返回首个不兼容字段路径。
                    return path + "." + entry.getKey();
                }
                // 取得首个mapping不兼容字段路径：递归比较现有mapping与预期契约，返回首个不兼容字段路径。
                String mismatch = contractMismatch(actualMap, expectedMap, path + "." + entry.getKey());
                // 发现mapping不兼容位置就停止；已有索引不能原地当作符合新契约。
                if (mismatch != null) {
                    // 返回首个mapping不兼容字段路径。
                    return mismatch;
                }
            // 当前条件未命中时转入另一条明确业务路径，沿用相同范围与结果校验。
            } else if (!expectedValue.equals(actualValue)) {
                // 返回本步骤结果：递归比较现有mapping与预期契约，返回首个不兼容字段路径。
                return path + "." + entry.getKey();
            }
        }
        // 返回未设置值。
        return null;
    }

    // 在同一次别名更新中移除旧索引并加入新索引，调用前必须完成内容验证。
    public KnowledgeSearchIndexContract switchReadAlias(String previousPhysicalIndex) {
        // 取得索引契约：确保物理索引存在且mapping符合当前契约；已有字段不兼容时拒绝原地变更。
        KnowledgeSearchIndexContract contract = provision();
        // 确认旧索引属于当前部署和对应资源类型，禁止跨命名空间切换。
        validatePreviousIndex(contract, previousPhysicalIndex);
        // 创建明确目标物理索引与读别名的新增动作，准备与旧别名移除一起提交。
        AliasActionParameters.Builder addParameters = AliasActionParameters.builder()
                // 绑定当前契约推导的索引和读别名，保持操作在本部署命名空间。
                .withIndices(contract.physicalIndexName()).withAliases(contract.readAlias())
                // 把搜索别名明确设为只读入口，写入仍指向具体物理代际。
                .withIsWriteIndex(false);
        // 将AliasActions对象作为actions。
        AliasActions actions = new AliasActions(new AliasAction.Add(addParameters.build()));
        // 核验索引契约之间的约束，条件不满足时按当前分支拒绝或处理。
        if (previousPhysicalIndex != null && !previousPhysicalIndex.isBlank()
                && !previousPhysicalIndex.equals(contract.physicalIndexName())) {
            // 把一条渠道内的排名折算为倒数排名贡献，累加到同一文档。
            actions.add(new AliasAction.Remove(AliasActionParameters.builder()
                    // 绑定当前契约推导的索引和读别名，保持操作在本部署命名空间。
                    .withIndices(previousPhysicalIndex).withAliases(contract.readAlias()).build()));
        }
        // 核验Spring Data索引管理接口、索引契约之间的约束，条件不满足时按当前分支拒绝或处理。
        if (!operations.indexOps(IndexCoordinates.of(contract.physicalIndexName())).alias(actions)) {
            // 拒绝上述非法或不一致状态，保留此步骤的完整性要求。
            throw new IllegalStateException("Knowledge read alias could not be switched.");
        }
        // 返回索引契约。
        return contract;
    }

    // 确认旧索引属于当前部署和对应资源类型，禁止跨命名空间切换。
    private void validatePreviousIndex(KnowledgeSearchIndexContract contract, String previousPhysicalIndex) {
        // 缺少必需数据或值不满足约束时拒绝继续，避免把不完整输入带入后续处理。
        if (previousPhysicalIndex == null || previousPhysicalIndex.isBlank()
                || previousPhysicalIndex.equals(contract.physicalIndexName())) {
            // 本分支已经完成或不再具备继续条件，停止当前方法并执行外围finally。
            return;
        }
        // 构造当前部署此资源类型的唯一物理索引前缀，用于拒绝跨类型或跨环境别名切换。
        String prefix = contract.indexPrefix() + "_knowledge_chunk_v";
        // 按服务端固定格式校验输入，禁止非规范标识或无效值进入后续查询。
        if (!previousPhysicalIndex.startsWith(prefix)
                || !previousPhysicalIndex.substring(prefix.length()).matches("[1-9][0-9]*")) {
            // 拒绝上述非法或不一致状态，保留此步骤的完整性要求。
            throw new IllegalArgumentException("Previous knowledge index is outside the configured index namespace.");
        }
    }

    // 声明或传递contract（索引契约），保持调用参数与当前业务范围一致。
    private Map<String, Object> settings(KnowledgeSearchIndexContract contract) {
        // 返回本步骤结果：确认旧索引属于当前部署和对应资源类型，禁止跨命名空间切换。
        return Map.of(
                "number_of_shards", 1,
                "number_of_replicas", 0);
    }

    // 生成严格字段mapping，固定文本分词、精确字段、金额及向量维度和相似度。
    private Document mapping(KnowledgeSearchIndexContract contract) {
        // 计算并保存当前功能配置，供当前步骤的后续校验或结果组装使用。
        Document properties = Document.create();
        // 将知识分块文档标识写入当前功能配置的chunkId字段，保持输出结构与既定契约一致。
        properties.put("chunkId", keyword());
        // 将知识来源标识写入当前功能配置的sourceId字段，保持输出结构与既定契约一致。
        properties.put("sourceId", keyword());
        // 将知识版本标识写入当前功能配置的versionId字段，保持输出结构与既定契约一致。
        properties.put("versionId", keyword());
        // 将商品标识写入当前功能配置的productId字段，保持输出结构与既定契约一致。
        properties.put("productId", keyword());
        // 将正文SHA-256哈希写入当前功能配置的contentHash字段，保持输出结构与既定契约一致。
        properties.put("contentHash", keyword());
        // 将来源起始页码写入当前功能配置的pageFrom字段，保持输出结构与既定契约一致。
        properties.put("pageFrom", integer());
        // 将来源终止页码写入当前功能配置的pageTo字段，保持输出结构与既定契约一致。
        properties.put("pageTo", integer());
        // 将知识正文写入当前功能配置的content字段，保持输出结构与既定契约一致。
        properties.put("content", Map.of("type", "text", "analyzer", contract.analyzer(),
                "search_analyzer", contract.analyzer()));
        // 将查询或文档向量写入当前功能配置的embedding字段，保持输出结构与既定契约一致。
        properties.put("embedding", Map.of("type", "dense_vector", "dims",
                // 传递索引向量维度，用于当前结果组装或下一步核验。
                contract.embeddingDimensions(), "index", true, "similarity", "cosine",
                "index_options", Map.of("type", "hnsw", "m", 16, "ef_construction", 100)));
        // 创建索引顶层mapping，随后固定dynamic=strict并挂接全部字段定义。
        Document mapping = Document.create();
        // 将dynamic写入mapping的dynamic字段，保持输出结构与既定契约一致。
        mapping.put("dynamic", "strict");
        // 将当前功能配置写入mapping的properties字段，保持输出结构与既定契约一致。
        mapping.put("properties", properties);
        // 返回mapping。
        return mapping;
    }

    // 声明知识元数据为keyword字段，以来源和版本标识精确过滤。
    private Map<String, Object> keyword() {
        // 返回本步骤结果：生成严格字段mapping，固定文本分词、精确字段、金额及向量维度和相似度。
        return Map.of("type", "keyword");
    }

    // 声明知识分块页码使用整数mapping，保持页码类型可核验。
    private Map<String, Object> integer() {
        // 返回本步骤结果：生成严格字段mapping，固定文本分词、精确字段、金额及向量维度和相似度。
        return Map.of("type", "integer");
    }
}
