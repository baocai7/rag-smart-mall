// 商品目录模块的业务流程与应用服务包。
package com.example.smartmall.catalog.application;

// 引入精确金额和数值处理。
import java.math.BigDecimal;
// 引入数据库使用的日期时间值。
import java.time.LocalDateTime;
// 引入有序列表。
import java.util.List;
// 引入键值映射。
import java.util.Map;
// 引入无序去重集合。
import java.util.HashSet;

/** Stable catalog application contract consumed by search indexing; no persistence types leak out. */
// 承载可进入商品搜索索引的目录快照，校验标识、类目路径、SKU 与属性，并复制集合以固定读取结果。
public record CatalogProductIndexView(
        // 记录标识。
        long id,
        // 商品编号。
        String productNo,
        // 商品标题。
        String title,
        // 商品副标题。
        String subtitle,
        // 品牌 ID。
        Long brandId,
        // 品牌名称。
        String brandName,
        // 类目 ID。
        long categoryId,
        // 由根到叶的类目 ID 路径。
        List<String> categoryPath,
        // 商品卖点。
        List<String> sellingPoints,
        // 描述文本。
        String description,
        // 属性集合。
        List<Attribute> attributes,
        // 商品的 SKU 集合。
        List<Sku> skus,
        // 状态。
        String status,
        // 记录版本。
        long version,
        // 最近更新时间。
        LocalDateTime updatedAt) {

    // 在记录构造入口校验字段与版本一致性，拒绝无法安全传递的目录数据。
    public CatalogProductIndexView {
        // 检查索引视图身份、目录引用、状态、版本及集合均有效，拒绝不完整快照。
        if (id <= 0 || productNo == null || productNo.isBlank() || title == null || title.isBlank()
                || status == null || version < 0 || version == Long.MAX_VALUE || updatedAt == null
                || categoryId <= 0 || (brandId != null && brandId <= 0)) {
            // 抛出错误：索引视图标识或关键字段不合法。
            throw new IllegalArgumentException("Catalog product index view identity is invalid.");
        }
        // 设置由根到叶的类目 ID 路径：根据是否提供新值或是否为空，在请求值与原值、默认值之间选择。
        categoryPath = categoryPath == null ? List.of() : List.copyOf(categoryPath);
        // 设置商品卖点：根据是否提供新值或是否为空，在请求值与原值、默认值之间选择。
        sellingPoints = sellingPoints == null ? List.of() : List.copyOf(sellingPoints);
        // 设置属性集合：根据是否提供新值或是否为空，在请求值与原值、默认值之间选择。
        attributes = attributes == null ? List.of() : List.copyOf(attributes);
        // 设置商品的 SKU 集合：根据是否提供新值或是否为空，在请求值与原值、默认值之间选择。
        skus = skus == null ? List.of() : List.copyOf(skus);
        // 类目路径必须非空且以商品类目结尾，SKU ID 与归属也必须一致。
        if (categoryPath.isEmpty() || !Long.toString(categoryId).equals(categoryPath.getLast())
                || categoryPath.stream().anyMatch(value -> !value.matches("[1-9][0-9]*"))
                || new HashSet<>(categoryPath).size() != categoryPath.size()
                || new HashSet<>(skus.stream().map(Sku::id).toList()).size() != skus.size()) {
            // 抛出错误：类目路径或 SKU 归属与索引视图不一致。
            throw new IllegalArgumentException("Catalog index hierarchy or SKU identity is invalid.");
        }
        // 设置商品副标题：根据是否提供新值或是否为空，在请求值与原值、默认值之间选择。
        subtitle = subtitle == null ? "" : subtitle;
        // 设置描述文本：根据是否提供新值或是否为空，在请求值与原值、默认值之间选择。
        description = description == null ? "" : description;
        // 设置品牌名称：根据是否提供新值或是否为空，在请求值与原值、默认值之间选择。
        brandName = brandName == null ? "" : brandName;
    }

    // 定义索引使用的属性编码、名称与文本值。
    public record Attribute(String code, String name, String value) {
        // 在记录构造入口校验字段与版本一致性，拒绝无法安全传递的目录数据。
        public Attribute {
            // 索引属性编码和名称必须非空，值必须有效，拒绝不完整属性。
            if (code == null || code.isBlank() || name == null || name.isBlank()
                    || value == null || value.isBlank()) {
                // 抛出错误：索引属性定义不合法。
                throw new IllegalArgumentException("Catalog index attribute is invalid.");
            }
        }
    }

    // 定义SKU 的标识、编码、价格、规格和库存提示。
    public record Sku(long id, String code, BigDecimal price, Map<String, String> specs,
            // 启用仓库的可用库存提示。
            long stockHint) {

        // 在记录构造入口校验字段与版本一致性，拒绝无法安全传递的目录数据。
        public Sku {
            // 检查 SKU 的 ID、编码、非负价格、规格与库存数据有效。
            if (id <= 0 || code == null || code.isBlank() || price == null || price.signum() < 0
                    || price.stripTrailingZeros().scale() > 2 || stockHint < 0) {
                // 抛出错误：索引 SKU 身份、价格或规格不合法。
                throw new IllegalArgumentException("Catalog product index SKU is invalid.");
            }
            // 设置规格属性和值：根据是否提供新值或是否为空，在请求值与原值、默认值之间选择。
            specs = specs == null ? Map.of() : Map.copyOf(specs);
        }
    }
}
