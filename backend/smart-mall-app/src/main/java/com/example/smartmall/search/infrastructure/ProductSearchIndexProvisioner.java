// ES、SQL、Redis适配器和搜索执行配置所在包。
package com.example.smartmall.search.infrastructure;

// 引入DeploymentResourceProperties，提供当前搜索实现需要的DeploymentResourceProperties类型契约。
import com.example.smartmall.bootstrap.config.DeploymentResourceProperties;
// 引入ProductSearchIndexContract，用于商品索引的命名、代际和向量维度契约。
import com.example.smartmall.search.domain.ProductSearchIndexContract;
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
// 引入NativeQuery，访问物理索引、mapping和别名管理能力。
import org.springframework.data.elasticsearch.client.elc.NativeQuery;

/** Creates a versioned product index and switches its read alias only inside its namespace. */
// 注册为Spring应用服务，由容器注入本用例依赖。
@Service
// 创建或核验商品索引代际及mapping，单独维护只读且仅含上架商品的读别名。
public class ProductSearchIndexProvisioner {

    // 保存Spring Data索引管理接口，由当前对象后续步骤读取。
    private final ElasticsearchOperations operations;
    // 保存部署资源命名规则，由当前对象后续步骤读取。
    private final DeploymentResourceProperties deployment;
    // 保存当前功能配置，由当前对象后续步骤读取。
    private final ProductSearchIndexProperties properties;

    // 注入ProductSearchIndexProvisioner所需依赖；外部组件由Spring提供，测试可替换为受控实现。
    public ProductSearchIndexProvisioner(ElasticsearchOperations operations,
            // 声明或传递deployment（部署资源命名规则）、properties（当前功能配置），保持调用参数与当前业务范围一致。
            DeploymentResourceProperties deployment, ProductSearchIndexProperties properties) {
        // 保存Spring Data索引管理接口，供该对象后续业务步骤使用。
        this.operations = operations;
        // 保存部署资源命名规则，供该对象后续业务步骤使用。
        this.deployment = deployment;
        // 保存当前功能配置，供该对象后续业务步骤使用。
        this.properties = properties;
    }

    // 确保物理索引存在且mapping符合当前契约；已有字段不兼容时拒绝原地变更。
    public ProductSearchIndexContract provision() {
        // 返回本步骤结果：确保物理索引存在且mapping符合当前契约；已有字段不兼容时拒绝原地变更。
        return provision(configuredContract());
    }

    /** A rebuild may create a new generation, retaining the configured namespace and dimensions. */
    // 保留当前部署命名空间与维度，为指定的新代际建立并核验索引。
    public ProductSearchIndexContract provisionVersion(int generation) {
        // 只读取当前部署索引契约，查询路径不会因此创建索引或发布别名。
        var configured = configuredContract();
        // 按当前已校验字段构造商品索引的命名、代际和向量维度契约，交给调用方使用。
        return provision(new ProductSearchIndexContract(configured.indexPrefix(), generation,
                // 传递索引向量维度，用于当前结果组装或下一步核验。
                configured.embeddingDimensions()));
    }

    // 确保物理索引存在且mapping符合当前契约；已有字段不兼容时拒绝原地变更。
    private ProductSearchIndexContract provision(ProductSearchIndexContract contract) {
        // 在创建或访问正式商品索引前要求向量维度已经锁定。
        contract.requireProvisionable();
        // 取得本次明确物理索引的管理句柄，用于核验存在性、mapping或读别名。
        var indexOperations = operations.indexOps(IndexCoordinates.of(contract.physicalIndexName()));
        // 商品知识检索允许绑定当前商品的片段或没有商品绑定的通用片段，至少满足其中一种。
        if (!indexOperations.exists()) {
            // 核验当前物理索引管理句柄、当前知识召回策略、索引契约之间的约束，条件不满足时按当前分支拒绝或处理。
            if (!indexOperations.create(settings(), mapping(contract))) {
                // 拒绝上述非法或不一致状态，保留此步骤的完整性要求。
                throw new IllegalStateException("Product index could not be created.");
            }
        }
        // 取得首个mapping不兼容字段路径：递归比较现有mapping与预期契约，返回首个不兼容字段路径。
        String mismatch = contractMismatch(indexOperations.getMapping(), mapping(contract), "mapping");
        // 发现mapping不兼容位置就停止；已有索引不能原地当作符合新契约。
        if (mismatch != null) {
            // 拒绝上述非法或不一致状态，保留此步骤的完整性要求。
            throw new IllegalStateException(
                    "Product index contract mismatch at " + mismatch + "; use a new index version.");
        }
        // 返回索引契约。
        return contract;
    }

    /** Publication verifies an existing built generation; it must never create a missing target. */
    // 只验证已存在的目标代际，不补建缺失的已构建索引。
    public ProductSearchIndexContract verifyVersion(int generation) {
        // 只读取当前部署索引契约，查询路径不会因此创建索引或发布别名。
        var configured=configuredContract();
        // 将商品索引的命名、代际和向量维度契约对象作为索引契约。
        var contract=new ProductSearchIndexContract(configured.indexPrefix(),generation,configured.embeddingDimensions());
        // 在创建或访问正式商品索引前要求向量维度已经锁定。
        contract.requireProvisionable();
        // 取得本次明确物理索引的管理句柄，用于核验存在性、mapping或读别名。
        var index=operations.indexOps(IndexCoordinates.of(contract.physicalIndexName()));
        // 商品知识检索允许绑定当前商品的片段或没有商品绑定的通用片段，至少满足其中一种。
        if(!index.exists()||contractMismatch(index.getMapping(),mapping(contract),"mapping")!=null)
            // 拒绝上述非法或不一致状态，保留此步骤的完整性要求。
            throw new IllegalStateException("Built product index is missing or its contract changed.");
        // 返回索引契约。
        return contract;
    }

    // 只根据部署与索引配置构造契约，不在此方法内创建或发布索引。
    public ProductSearchIndexContract configuredContract() {
        // 返回本步骤结果：只根据部署与索引配置构造契约，不在此方法内创建或发布索引。
        return properties.contract(deployment);
    }

    /** Publish is intentionally a separate call; callers must verify a complete snapshot first. */
    // 在同一次别名更新中移除旧索引并加入新索引，调用前必须完成内容验证。
    public ProductSearchIndexContract switchReadAlias(String previousPhysicalIndex) {
        // 取得索引契约：确保物理索引存在且mapping符合当前契约；已有字段不兼容时拒绝原地变更。
        ProductSearchIndexContract contract = provision();
        // 确认旧索引属于当前部署和对应资源类型，禁止跨命名空间切换。
        validatePreviousIndex(contract, previousPhysicalIndex);
        // 将AliasActions对象作为actions。
        AliasActions actions = new AliasActions(new AliasAction.Add(AliasActionParameters.builder()
                // 绑定当前契约推导的索引和读别名，保持操作在本部署命名空间。
                .withIndices(contract.physicalIndexName()).withAliases(contract.readAlias())
                // 给公开商品读别名固定上架状态过滤，防止墓碑进入搜索结果。
                .withFilterQuery(NativeQuery.builder().withQuery(query -> query
                        // 完成已设置边界与字段的请求或线程池配置，交由当前操作执行。
                        .term(term -> term.field("status").value("ON_SALE"))).build())
                // 把搜索别名明确设为只读入口，写入仍指向具体物理代际。
                .withIsWriteIndex(false).build()));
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
            throw new IllegalStateException("Product read alias could not be switched.");
        }
        // 返回索引契约。
        return contract;
    }

    // 检查或建立读别名，使经过验证的物理索引成为可读入口。
    public ProductSearchIndexContract ensureReadAlias() {
        // 只读取当前部署索引契约，查询路径不会因此创建索引或发布别名。
        var contract = configuredContract();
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
        // 处理没有可用记录的情况，不从空集合读取首项或伪造已有业务记录。
        if (aliases == null || aliases.isEmpty()) {
            // 按服务端枚举选择固定策略，避免用户输入直接成为排序或执行表达式。
            switchReadAlias(null);
        }
        // 返回索引契约。
        return contract;
    }

    // 确认旧索引属于当前部署和对应资源类型，禁止跨命名空间切换。
    private void validatePreviousIndex(ProductSearchIndexContract contract, String previousPhysicalIndex) {
        // 缺少必需数据或值不满足约束时拒绝继续，避免把不完整输入带入后续处理。
        if (previousPhysicalIndex == null || previousPhysicalIndex.isBlank()
                || previousPhysicalIndex.equals(contract.physicalIndexName())) {
            // 本分支已经完成或不再具备继续条件，停止当前方法并执行外围finally。
            return;
        }
        // 构造当前部署此资源类型的唯一物理索引前缀，用于拒绝跨类型或跨环境别名切换。
        String prefix = contract.indexPrefix() + "_product_v";
        // 按服务端固定格式校验输入，禁止非规范标识或无效值进入后续查询。
        if (!previousPhysicalIndex.startsWith(prefix)
                || !previousPhysicalIndex.substring(prefix.length()).matches("[1-9][0-9]*")) {
            // 拒绝上述非法或不一致状态，保留此步骤的完整性要求。
            throw new IllegalArgumentException("Previous product index is outside the configured index namespace.");
        }
    }

    // 传递当前知识召回策略，用于当前结果组装或下一步核验。
    private Map<String, Object> settings() {
        // 返回本步骤结果：确认旧索引属于当前部署和对应资源类型，禁止跨命名空间切换。
        return Map.of("number_of_shards", 1, "number_of_replicas", 0);
    }

    // 生成严格字段mapping，固定文本分词、精确字段、金额及向量维度和相似度。
    private Document mapping(ProductSearchIndexContract contract) {
        // 计算并保存索引字段mapping集合，供当前步骤的后续校验或结果组装使用。
        Document fields = Document.create();
        // 为商品标识声明精确匹配类型keyword，固定此字段的检索或存储语义。
        fields.put("productId", keyword());
        // 为商品业务编号声明精确匹配类型keyword，固定此字段的检索或存储语义。
        fields.put("productNo", keyword());
        // 为商品标题声明带配置分词器的全文检索类型text，固定此字段的检索或存储语义。
        fields.put("title", text(properties.analyzer()));
        // 为商品副标题声明带配置分词器的全文检索类型text，固定此字段的检索或存储语义。
        fields.put("subtitle", text(properties.analyzer()));
        // 为商品卖点声明带配置分词器的全文检索类型text，固定此字段的检索或存储语义。
        fields.put("sellingPoints", text(properties.analyzer()));
        // 为商品描述声明带配置分词器的全文检索类型text，固定此字段的检索或存储语义。
        fields.put("description", text(properties.analyzer()));
        // 为品牌标识声明精确匹配类型keyword，固定此字段的检索或存储语义。
        fields.put("brandId", keyword());
        // 为品牌名称声明精确匹配类型keyword，固定此字段的检索或存储语义。
        fields.put("brandName", keyword());
        // 为类目标识声明精确匹配类型keyword，固定此字段的检索或存储语义。
        fields.put("categoryId", keyword());
        // 为类目祖先路径声明精确匹配类型keyword，固定此字段的检索或存储语义。
        fields.put("categoryPath", keyword());
        // 为商品属性声明独立嵌套对象类型nested，避免不同SKU或属性串联匹配，固定此字段的检索或存储语义。
        fields.put("attributes", nested(Map.of(
                "code", keyword(), "name", keyword(), "value", text(properties.analyzer()))));
        // 为SKU摘要声明独立嵌套对象类型nested，避免不同SKU或属性串联匹配，固定此字段的检索或存储语义。
        fields.put("skuSummaries", nested(Map.of(
                "skuId", keyword(), "code", keyword(), "price", scaledFloat(), "specs", flattened())));
        // 为最低SKU价格声明以100为缩放因子的金额类型scaled_float，固定此字段的检索或存储语义。
        fields.put("priceMin", scaledFloat());
        // 为最高SKU价格声明以100为缩放因子的金额类型scaled_float，固定此字段的检索或存储语义。
        fields.put("priceMax", scaledFloat());
        // 为索引库存提示声明布尔类型，固定此字段的检索或存储语义。
        fields.put("stockAvailable", Map.of("type", "boolean"));
        // 为当前状态声明精确匹配类型keyword，固定此字段的检索或存储语义。
        fields.put("status", keyword());
        // 为商品或索引版本声明长整数版本类型，固定此字段的检索或存储语义。
        fields.put("version", Map.of("type", "long"));
        // Keep ES's default strict_date_optional_time||epoch_millis format so the
        // contract remains compatible with both ISO-8601 and epoch-millis writers.
        // 为最后更新时间声明兼容ISO时间与epoch毫秒的日期类型，固定此字段的检索或存储语义。
        fields.put("updatedAt", Map.of("type", "date"));
        // 为查询或文档向量声明固定维度、cosine相似度及HNSW索引的向量类型，固定此字段的检索或存储语义。
        fields.put("embedding", Map.of("type", "dense_vector", "dims",
                // 传递索引向量维度，用于当前结果组装或下一步核验。
                contract.embeddingDimensions(), "index", true, "similarity", "cosine",
                "index_options", Map.of("type", "hnsw", "m", 16, "ef_construction", 100)));
        // 创建索引顶层mapping，随后固定dynamic=strict并挂接全部字段定义。
        Document mapping = Document.create();
        // 将dynamic写入mapping的dynamic字段，保持输出结构与既定契约一致。
        mapping.put("dynamic", "strict");
        // 将当前功能配置写入mapping的properties字段，保持输出结构与既定契约一致。
        mapping.put("properties", fields);
        // 返回mapping。
        return mapping;
    }

    // 声明商品全文字段分词器；索引端用ik_max_word时搜索端选择ik_smart，其余沿用配置。
    private Map<String, Object> text(String analyzer) {
        // 返回本步骤结果：生成严格字段mapping，固定文本分词、精确字段、金额及向量维度和相似度。
        return Map.of("type", "text", "analyzer", analyzer, "search_analyzer",
                "ik_max_word".equals(analyzer) ? "ik_smart" : analyzer);
    }

    // 声明或传递properties（当前功能配置），保持调用参数与当前业务范围一致。
    private Map<String, Object> nested(Map<String, Object> properties) {
        // 返回本步骤结果：生成严格字段mapping，固定文本分词、精确字段、金额及向量维度和相似度。
        return Map.of("type", "nested", "dynamic", "strict", "properties", properties);
    }

    // 声明不分词的keyword字段，用于标识、状态和名称的精确匹配。
    private Map<String, Object> keyword() {
        // 返回本步骤结果：生成严格字段mapping，固定文本分词、精确字段、金额及向量维度和相似度。
        return Map.of("type", "keyword");
    }

    // 声明金额字段采用scaled_float并以100为缩放因子，保留两位小数。
    private Map<String, Object> scaledFloat() {
        // 返回本步骤结果：生成严格字段mapping，固定文本分词、精确字段、金额及向量维度和相似度。
        return Map.of("type", "scaled_float", "scaling_factor", 100);
    }

    // 声明SKU规格键值为flattened，支持动态规格码的精确值过滤。
    private Map<String, Object> flattened() {
        // 返回本步骤结果：生成严格字段mapping，固定文本分词、精确字段、金额及向量维度和相似度。
        return Map.of("type", "flattened");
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
            // Elasticsearch may omit search_analyzer when it inherits analyzer.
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
            } else if (!valuesEqual(expectedValue, actualValue)) {
                // 返回本步骤结果：递归比较现有mapping与预期契约，返回首个不兼容字段路径。
                return path + "." + entry.getKey();
            }
        }
        // 返回未设置值。
        return null;
    }

    // 比较mapping标量，数值按数值比较以兼容不同数字包装类型。
    private boolean valuesEqual(Object expected, Object actual) {
        // 核验预期字段值或文档、实际读回字段值或文档之间的约束，条件不满足时按当前分支拒绝或处理。
        if (expected instanceof Number expectedNumber && actual instanceof Number actualNumber) {
            // 返回本步骤结果：比较mapping标量，数值按数值比较以兼容不同数字包装类型。
            return Double.compare(expectedNumber.doubleValue(), actualNumber.doubleValue()) == 0;
        }
        // 返回本步骤结果：比较mapping标量，数值按数值比较以兼容不同数字包装类型。
        return expected == null ? actual == null : expected.equals(actual);
    }
}
