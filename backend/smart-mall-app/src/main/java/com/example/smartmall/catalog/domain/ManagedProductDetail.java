// 商品目录模块的领域数据及访问契约包。
package com.example.smartmall.catalog.domain;

// 引入精确金额和数值处理。
import java.math.BigDecimal;
// 引入数据库使用的日期时间值。
import java.time.LocalDateTime;
// 引入集合复制、包装与占位符辅助。
import java.util.Collections;
// 引入保持插入顺序的映射。
import java.util.LinkedHashMap;
// 引入有序列表。
import java.util.List;
// 引入键值映射。
import java.util.Map;

// 保存管理端商品主体、所有未删除 SKU、有效媒体、版本与规格轴。
public record ManagedProductDetail(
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
        // 状态。
        String status,
        // MySQL 中的商品版本。
        int mysqlVersion,
        // 已确认应用到搜索索引的版本。
        long esVersion,
        // 最近上架时间。
        LocalDateTime publishedAt,
        // 最近更新时间。
        LocalDateTime updatedAt,
        // 商品媒体关联列表。
        List<ManagedProductMedia> media,
        // 商品的 SKU 集合。
        List<ManagedProductSku> skus,
        // SKU 规格轴集合。
        List<ManagedProductSpecAxis> specAxes) {

    // 构造记录时复制其中的集合，防止外部修改影响已生成的目录结果。
    public ManagedProductDetail {
        // 设置商品卖点：保持元素顺序的不可修改集合副本，防止调用方更改快照。
        sellingPoints = List.copyOf(sellingPoints);
        // 设置商品媒体关联列表：保持元素顺序的不可修改集合副本，防止调用方更改快照。
        media = List.copyOf(media);
        // 设置商品的 SKU 集合：保持元素顺序的不可修改集合副本，防止调用方更改快照。
        skus = List.copyOf(skus);
        // 设置SKU 规格轴集合：保持元素顺序的不可修改集合副本，防止调用方更改快照。
        specAxes = List.copyOf(specAxes);
    }

    // 定义管理端媒体文件及主图、排序说明。
    public record ManagedProductMedia(
            // 文件 ID。
            long fileId,
            // 媒体或属性类型。
            String type,
            // 是否作为商品主图。
            boolean main,
            // 排序规则。
            int sort,
            // 媒体替代说明。
            String altText) {
    }

    // 定义管理端 SKU、价格、规格、库存提示及版本。
    public record ManagedProductSku(
            // 记录标识。
            long id,
            // 业务编码。
            String code,
            // SKU 条码。
            String barcode,
            // 规格属性和值。
            Map<String, String> specs,
            // 商品或 SKU 的价格。
            BigDecimal price,
            // 市场参考价。
            BigDecimal marketPrice,
            // SKU 重量（克）。
            int weightGrams,
            // 启用仓库的可用库存提示。
            long stockHint,
            // SKU 是否启用。
            boolean onSale,
            // 记录版本。
            int version) {

        // 构造记录时复制其中的集合，防止外部修改影响已生成的目录结果。
        public ManagedProductSku {
            // 设置规格属性和值：保持元素顺序的不可修改集合副本，防止调用方更改快照。
            specs = Collections.unmodifiableMap(new LinkedHashMap<>(specs));
        }
    }

    // 定义管理端规格轴及有序可选值。
    public record ManagedProductSpecAxis(String name, List<String> values) {

        // 构造记录时复制其中的集合，防止外部修改影响已生成的目录结果。
        public ManagedProductSpecAxis {
            // 设置属性值集合：保持元素顺序的不可修改集合副本，防止调用方更改快照。
            values = List.copyOf(values);
        }
    }
}
