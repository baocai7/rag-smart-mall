// 搜索领域模型、排序策略和存储端口所在包。
package com.example.smartmall.search.domain;

// 引入BigDecimal，精确表示金额或检查无符号ID范围。
import java.math.BigDecimal;
// 引入LocalDateTime，表达UTC业务时间、日期范围或持续时间。
import java.time.LocalDateTime;
// 引入有序列表，保留候选排名或批次顺序。
import java.util.List;
// 引入键值映射，用于按标识定位投影或生成结构化字段。
import java.util.Map;
// 引入哈希集合，用于检查标识去重。
import java.util.HashSet;
// 引入排序规则组合工具，固定相关度及同分顺序。
import java.util.Comparator;

/** Immutable, public-search-only product read model. */
// 公开商品搜索的不可变读模型，包含有效上架商品、SKU/类目摘要、聚合价格、库存提示与向量。
public record ProductIndexDocument(
        // 声明或传递productId（商品标识），保持调用参数与当前业务范围一致。
        String productId,
        // 声明或传递productNo（商品业务编号），保持调用参数与当前业务范围一致。
        String productNo,
        // 声明或传递title（商品标题），保持调用参数与当前业务范围一致。
        String title,
        // 声明或传递subtitle（商品副标题），保持调用参数与当前业务范围一致。
        String subtitle,
        // 声明或传递sellingPoints（商品卖点），保持调用参数与当前业务范围一致。
        List<String> sellingPoints,
        // 声明或传递description（商品描述），保持调用参数与当前业务范围一致。
        String description,
        // 声明或传递brandId（品牌标识），保持调用参数与当前业务范围一致。
        String brandId,
        // 声明或传递brandName（品牌名称），保持调用参数与当前业务范围一致。
        String brandName,
        // 声明或传递categoryId（类目标识），保持调用参数与当前业务范围一致。
        String categoryId,
        // 声明或传递categoryPath（类目祖先路径），保持调用参数与当前业务范围一致。
        List<String> categoryPath,
        // 声明或传递attributes（商品属性），保持调用参数与当前业务范围一致。
        List<ProductAttribute> attributes,
        // 声明或传递skuSummaries（SKU摘要），保持调用参数与当前业务范围一致。
        List<SkuSummary> skuSummaries,
        // 声明或传递priceMin（最低SKU价格），保持调用参数与当前业务范围一致。
        BigDecimal priceMin,
        // 声明或传递priceMax（最高SKU价格），保持调用参数与当前业务范围一致。
        BigDecimal priceMax,
        // 声明或传递stockAvailable（索引库存提示），保持调用参数与当前业务范围一致。
        boolean stockAvailable,
        // 声明或传递status（当前状态），保持调用参数与当前业务范围一致。
        String status,
        // 声明或传递version（商品或索引版本），保持调用参数与当前业务范围一致。
        long version,
        // 声明或传递updatedAt（最后更新时间），保持调用参数与当前业务范围一致。
        LocalDateTime updatedAt,
        // 声明或传递embedding（查询或文档向量），保持调用参数与当前业务范围一致。
        List<Double> embedding) {

    // 构造商品公开搜索文档时校验上架身份、版本、SKU价格、类目路径与向量，并复制集合。
    public ProductIndexDocument {
        // 索引商品必须有规范ID、编号、标题、有效类目和上架状态，业务版本需要为可安全加1的非负值。
        if (productId == null || !productId.matches("[1-9][0-9]*")
                // 商品业务编号和标题都必须非空，不能把缺失主信息的投影写入搜索。
                || productNo == null || productNo.isBlank() || title == null || title.isBlank()
                // 此模型仅表示ON_SALE商品；下架墓碑由写入适配器使用独立最小载荷构造。
                || status == null || !"ON_SALE".equals(status)
                // 业务版本不能为负或Long.MAX_VALUE，更新时间必须存在，保证external版本可用version+1表示。
                || version < 0 || version == Long.MAX_VALUE || updatedAt == null
                // 商品类目必须为正十进制ID。
                || categoryId == null || !categoryId.matches("[1-9][0-9]*")
                // 品牌可选，提供时也必须是正十进制ID。
                || (brandId != null && !brandId.matches("[1-9][0-9]*"))) {
            // 拒绝格式或范围不符合约定的参数，防止非法条件进入存储层。
            throw new IllegalArgumentException("Product index identity or publication state is invalid.");
        }
        // 至少有一个SKU，聚合最低/最高价必须非空、非负且顺序合法。
        if (skuSummaries == null || skuSummaries.isEmpty() || priceMin == null || priceMax == null
                // 校验聚合价格不为负且最低价不高于最高价。
                || priceMin.signum() < 0 || priceMax.signum() < 0 || priceMin.compareTo(priceMax) > 0) {
            // 拒绝格式或范围不符合约定的参数，防止非法条件进入存储层。
            throw new IllegalArgumentException("Product index price and SKU summary are invalid.");
        }
        // 向量必须存在、非空、有限且在float32精度下非零。
        if (embedding == null || embedding.isEmpty()
                || embedding.stream().anyMatch(value -> value == null || !Double.isFinite(value)
                        // 转为float32后也必须有限，防止double可表示但ES无法存储的值。
                        || !Float.isFinite(value.floatValue()))
                || embedding.stream().allMatch(value -> value.floatValue() == 0)) {
            // 拒绝格式或范围不符合约定的参数，防止非法条件进入存储层。
            throw new IllegalArgumentException("Product index embedding is invalid.");
        }
        // 将商品卖点保存为不可变副本，缺省集合按当前规则处理，防止外部修改。
        sellingPoints = sellingPoints == null ? List.of() : List.copyOf(sellingPoints);
        // 将类目祖先路径保存为不可变副本，缺省集合按当前规则处理，防止外部修改。
        categoryPath = categoryPath == null ? List.of() : List.copyOf(categoryPath);
        // 将商品属性保存为不可变副本，缺省集合按当前规则处理，防止外部修改。
        attributes = attributes == null ? List.of() : List.copyOf(attributes);
        // 将SKU摘要保存为不可变副本，缺省集合按当前规则处理，防止外部修改。
        skuSummaries = List.copyOf(skuSummaries);
        // SKU ID不能重复；聚合价格必须来自这些SKU；类目路径必须唯一且以当前类目为末项。
        if (new HashSet<>(skuSummaries.stream().map(SkuSummary::skuId).toList()).size() != skuSummaries.size()
                || priceMin.compareTo(skuSummaries.stream().map(SkuSummary::price)
                        // 最低价必须等于SKU列表实际最小价格，不能使用与SKU摘要不符的提示。
                        .min(Comparator.naturalOrder()).orElseThrow()) != 0
                || priceMax.compareTo(skuSummaries.stream().map(SkuSummary::price)
                        // 最高价必须等于同一SKU列表实际最大价格。
                        .max(Comparator.naturalOrder()).orElseThrow()) != 0
                // 类目路径不得为空，并且末尾必须是当前类目，才能支持按祖先类目筛选。
                || categoryPath.isEmpty() || !categoryId.equals(categoryPath.getLast())
                || categoryPath.stream().anyMatch(id -> !id.matches("[1-9][0-9]*"))
                || new HashSet<>(categoryPath).size() != categoryPath.size()) {
            // 拒绝上述非法或不一致状态，保留此步骤的完整性要求。
            throw new IllegalArgumentException("Product index SKU prices or category hierarchy are inconsistent.");
        }
        // 将查询或文档向量保存为不可变副本，缺省集合按当前规则处理，防止外部修改。
        embedding = List.copyOf(embedding);
        // 计算并保存商品副标题，供当前步骤的后续校验或结果组装使用。
        subtitle = subtitle == null ? "" : subtitle;
        // 计算并保存商品描述，供当前步骤的后续校验或结果组装使用。
        description = description == null ? "" : description;
        // 计算并保存品牌名称，供当前步骤的后续校验或结果组装使用。
        brandName = brandName == null ? "" : brandName;
    }

    // 索引中的商品属性码、显示名称和值。
    public record ProductAttribute(String code, String name, String value) {

        // 每个商品属性都必须有属性码、名称和值，避免生成不可解释的筛选/检索字段。
        public ProductAttribute {
            // 属性码、名称和值均必填且不能只有空白。
            if (code == null || code.isBlank() || name == null || name.isBlank()
                    // 属性值必须是有效非空文本。
                    || value == null || value.isBlank()) {
                // 拒绝格式或范围不符合约定的参数，防止非法条件进入存储层。
                throw new IllegalArgumentException("Product index attribute is invalid.");
            }
        }
    }

    // 索引中的单个SKU标识、编码、价格和规格，支持同SKU过滤。
    public record SkuSummary(String skuId, String code, BigDecimal price,
            // 声明或传递specs（SKU规格条件），保持调用参数与当前业务范围一致。
            Map<String, String> specs) {

        // 构造单SKU摘要时校验标识、编码和精确金额，规格采用不可变副本。
        public SkuSummary {
            // SKU必须有正十进制ID、非空编码和非负价格。
            if (skuId == null || !skuId.matches("[1-9][0-9]*")
                    // 编码与价格缺失或价格为负均拒绝入索引。
                    || code == null || code.isBlank() || price == null || price.signum() < 0
                    // 价格去掉尾零后最多两位小数，与商品金额精度保持一致。
                    || price.stripTrailingZeros().scale() > 2) {
                // 拒绝格式或范围不符合约定的参数，防止非法条件进入存储层。
                throw new IllegalArgumentException("Product index SKU summary is invalid.");
            }
            // 将SKU规格条件保存为不可变副本，缺省集合按当前规则处理，防止外部修改。
            specs = specs == null ? Map.of() : Map.copyOf(specs);
        }
    }
}
