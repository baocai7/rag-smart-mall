// 搜索用例编排、后台索引任务及跨模块应用边界所在包。
package com.example.smartmall.search.application;

// 引入CatalogProductIndexView，读取商品目录当前事实，核验搜索投影是否仍可展示。
import com.example.smartmall.catalog.application.CatalogProductIndexView;
// 引入EmbeddingClient，调用文本向量服务或读取当前模型契约。
import com.example.smartmall.embedding.domain.EmbeddingClient;
// 引入EmbeddingVector，调用文本向量服务或读取当前模型契约。
import com.example.smartmall.embedding.domain.EmbeddingVector;
// 引入ProductIndexDocument，用于公开商品搜索的不可变读模型，包含有效上架商品、SKU/类目摘要、聚合价格、库存提示与向量。
import com.example.smartmall.search.domain.ProductIndexDocument;
// 引入BigDecimal，精确表示金额或检查无符号ID范围。
import java.math.BigDecimal;
// 引入排序规则组合工具，固定相关度及同分顺序。
import java.util.Comparator;
// 引入有序列表，保留候选排名或批次顺序。
import java.util.List;
// 引入非空检查和可空值一致性比较工具。
import java.util.Objects;
// 引入流收集器，将命中转换为按标识索引的映射。
import java.util.stream.Collectors;
// 引入Component，把应用服务或适配器注册到Spring容器。
import org.springframework.stereotype.Component;

/** Converts the catalog's stable read DTO into the public product search document. */
// 注册为Spring组件，供搜索用例复用。
@Component
// 从商品目录快照构建搜索文档，汇总SKU价格和库存提示，并生成或复用满足索引维度契约的向量。
public final class ProductIndexAssembler {

    // 保存文本向量生成客户端，由当前对象后续步骤读取。
    private final EmbeddingClient embeddingClient;

    // 注入ProductIndexAssembler所需依赖；外部组件由Spring提供，测试可替换为受控实现。
    public ProductIndexAssembler(EmbeddingClient embeddingClient) {
        // 保存文本向量生成客户端，供该对象后续业务步骤使用。
        this.embeddingClient = Objects.requireNonNull(embeddingClient, "embeddingClient must not be null");
    }

    // 从可搜索商品目录投影生成一次文本向量，再汇总为满足契约的搜索文档。
    public ProductIndexDocument assemble(CatalogProductIndexView product, int expectedDimensions) {
        // 要求product存在；缺失时立即失败，不以默认值伪造必要业务输入。
        Objects.requireNonNull(product, "product must not be null");
        // 核验要求的向量维度之间的约束，条件不满足时按当前分支拒绝或处理。
        if (expectedDimensions < 1) {
            // 拒绝上述非法或不一致状态，保留此步骤的完整性要求。
            throw new IllegalArgumentException("expectedDimensions must be positive.");
        }
        // 按持久化状态判断当前阶段是否允许操作，防止越过任务生命周期约束。
        if (!"ON_SALE".equals(product.status())) {
            // 拒绝上述非法或不一致状态，保留此步骤的完整性要求。
            throw new IllegalArgumentException("Only ON_SALE products can be indexed.");
        }
        // 处理没有可用记录的情况，不从空集合读取首项或伪造已有业务记录。
        if (product.skus().isEmpty()) {
            // 拒绝上述非法或不一致状态，保留此步骤的完整性要求。
            throw new IllegalArgumentException("An indexed product requires at least one SKU.");
        }

        // 把标题、副标题、卖点和描述拼成模型输入，忽略空文本并用换行保留字段边界。
        String embeddingText = List.of(product.title(), product.subtitle(),
                // 按当前业务规则转换并收集候选，保持排名和窗口边界。
                String.join(" ", product.sellingPoints()), product.description()).stream()
                // 把当前集合逐项转换为当前步骤所需的结果投影，保持输入顺序。
                .filter(Objects::nonNull).map(String::trim).filter(value -> !value.isBlank())
                // 按当前业务规则转换并收集候选，保持排名和窗口边界。
                .collect(Collectors.joining("\n"));
        // 调用向量服务生成文本表示；随后核对批次数量、序号和索引维度。
        List<EmbeddingVector> vectors = embeddingClient.embed(List.of(embeddingText));
        // 检查向量批次、位置或维度是否符合当前索引契约，拒绝不匹配的模型或索引数据。
        if (vectors == null || vectors.size() != 1 || vectors.getFirst() == null || vectors.getFirst().index() != 0
                || vectors.getFirst().values().size() != expectedDimensions) {
            // 拒绝上述非法或不一致状态，保留此步骤的完整性要求。
            throw new IllegalStateException("Product embedding batch does not match the index contract.");
        }

        // 返回本步骤结果：从可搜索商品目录投影生成一次文本向量，再汇总为满足契约的搜索文档。
        return assembleWithVector(product,expectedDimensions,vectors.getFirst().values());
    }

    /** Reuses an already verified same-contract vector; this method cannot call the model. */
    // 使用已核验的同契约向量重新组装当前商品文档，不调用模型。
    public ProductIndexDocument assembleWithVector(CatalogProductIndexView product,int expectedDimensions,List<Double> values){
        // 要求product存在；缺失时立即失败，不以默认值伪造必要业务输入。
        Objects.requireNonNull(product,"product must not be null");
        // 按持久化状态判断当前阶段是否允许操作，防止越过任务生命周期约束。
        if(expectedDimensions<1||values==null||values.size()!=expectedDimensions||!"ON_SALE".equals(product.status())||product.skus().isEmpty())
            // 拒绝上述非法或不一致状态，保留此步骤的完整性要求。
            throw new IllegalArgumentException("Product/vector copy does not match its contract.");
        // 计算skus：按当前业务规则转换并收集候选，保持排名和窗口边界。
        List<CatalogProductIndexView.Sku> skus = product.skus().stream()
                // 组合确定性的排序规则，同分时使用业务标识保证重复查询顺序稳定。
                .sorted(Comparator.comparingLong(CatalogProductIndexView.Sku::id)).toList();
        // 计算最低SKU价格：把当前集合逐项转换为当前步骤所需的结果投影，保持输入顺序。
        BigDecimal priceMin = skus.stream().map(CatalogProductIndexView.Sku::price)
                // 从当前有效SKU求最小价格，供搜索过滤和价格提示使用。
                .min(Comparator.naturalOrder()).orElseThrow();
        // 计算最高SKU价格：把当前集合逐项转换为当前步骤所需的结果投影，保持输入顺序。
        BigDecimal priceMax = skus.stream().map(CatalogProductIndexView.Sku::price)
                // 从同一批SKU求最大价格，避免与最低价来自不同快照。
                .max(Comparator.naturalOrder()).orElseThrow();
        // 计算SKU摘要：按当前业务规则转换并收集候选，保持排名和窗口边界。
        List<ProductIndexDocument.SkuSummary> skuSummaries = skus.stream()
                // 从当前候选提取业务标识、固定错误码或规格码并转换为下一步需要的模型。
                .map(sku -> new ProductIndexDocument.SkuSummary(Long.toUnsignedString(sku.id()), sku.code(),
                        // 解析非负且最多两位小数的价格输入，空白表示未设置价格边界。
                        sku.price(), sku.specs()))
                // 收集当前有序转换结果为列表，交给后续校验或响应组装。
                .toList();
        // 计算商品属性：按当前业务规则转换并收集候选，保持排名和窗口边界。
        List<ProductIndexDocument.ProductAttribute> attributes = product.attributes().stream()
                // 从当前候选提取固定错误码或规格码并转换为下一步需要的模型。
                .map(attribute -> new ProductIndexDocument.ProductAttribute(attribute.code(),
                        // 传递JSON字段名、待校验值，用于当前结果组装或下一步核验。
                        attribute.name(), attribute.value())).toList();
        // 返回公开商品搜索的不可变读模型对象。
        return new ProductIndexDocument(
                // 传递业务标识、商品业务编号、商品标题、商品副标题，用于当前结果组装或下一步核验。
                Long.toUnsignedString(product.id()), product.productNo(), product.title(), product.subtitle(),
                // 传递商品卖点、商品描述、品牌标识，用于当前结果组装或下一步核验。
                product.sellingPoints(), product.description(), product.brandId() == null
                        ? null : Long.toUnsignedString(product.brandId()), product.brandName(),
                // 传递类目标识、类目祖先路径，用于当前结果组装或下一步核验。
                Long.toUnsignedString(product.categoryId()), product.categoryPath(),
                // 把已转换属性、SKU摘要和聚合价格作为同一商品文档的结构化部分。
                attributes, skuSummaries, priceMin, priceMax,
                // 按当前业务规则转换并收集候选，保持排名和窗口边界。
                skus.stream().anyMatch(sku -> sku.stockHint() > 0), product.status(), product.version(),
                // 传递最后更新时间，用于当前结果组装或下一步核验。
                product.updatedAt(), values);
    }
}
