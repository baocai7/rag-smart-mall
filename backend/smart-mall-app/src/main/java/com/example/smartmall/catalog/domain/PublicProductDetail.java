// 商品目录模块的领域数据及访问契约包。
package com.example.smartmall.catalog.domain;

// 引入精确金额和数值处理。
import java.math.BigDecimal;
// 引入有序列表。
import java.util.List;
// 引入键值映射。
import java.util.Map;

// 保存公开上架商品的主体、图片、启用 SKU、属性及规格轴。
public record PublicProductDetail(
        // 记录标识。
        long id,
        // 商品标题。
        String title,
        // 商品副标题。
        String subtitle,
        // 品牌名称或记录。
        String brand,
        // 类目 ID。
        long categoryId,
        // 类目名称。
        String categoryName,
        // 商品卖点。
        List<String> sellingPoints,
        // 描述文本。
        String description,
        // 售后服务说明。
        String servicePolicy,
        // 商品图片文件 ID 列表。
        List<Long> imageFileIds,
        // 属性集合。
        List<PublicProductAttribute> attributes,
        // 商品的 SKU 集合。
        List<PublicProductSku> skus,
        // SKU 规格轴集合。
        List<PublicProductSpecAxis> specAxes) {

    // 定义商品属性的名称与格式化展示值。
    public record PublicProductAttribute(String label, String value) {
    }

    // 定义公开 SKU 的价格、规格和库存提示。
    public record PublicProductSku(
            // 记录标识。
            long id,
            // 业务编码。
            String code,
            // 规格属性和值。
            Map<String, String> specs,
            // 商品或 SKU 的价格。
            BigDecimal price,
            // 启用仓库的可用库存提示。
            long stockHint) {
    }

    // 定义公开规格轴及有序可选值。
    public record PublicProductSpecAxis(String name, List<String> values) {
    }
}
