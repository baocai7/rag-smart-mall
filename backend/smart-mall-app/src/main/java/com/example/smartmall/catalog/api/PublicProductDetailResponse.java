// 商品目录模块的HTTP 接口与请求响应包。
package com.example.smartmall.catalog.api;

// 引入商品完整详情。
import com.example.smartmall.catalog.domain.PublicProductDetail;
// 引入精确金额和数值处理。
import java.math.BigDecimal;
// 引入有序列表。
import java.util.List;
// 引入键值映射。
import java.util.Map;

// 定义对外返回的商品数据结构，转换方法负责将领域结果映射为接口字段。
public record PublicProductDetailResponse(
        // 记录标识。
        String id,
        // 商品标题。
        String title,
        // 品牌名称或记录。
        String brand,
        // 商品或 SKU 的价格。
        String price,
        // 封面访问地址。
        String cover,
        // SKU 是否启用。
        boolean onSale,
        // 类目 ID。
        String categoryId,
        // 类目名称。
        String categoryName,
        // 商品副标题。
        String subtitle,
        // 商品图片。
        List<String> images,
        // 商品卖点。
        List<String> sellingPoints,
        // 描述文本。
        String description,
        // 商品使用场景摘要。
        String usageSummary,
        // 售后服务说明。
        String servicePolicy,
        // 用于展示的商品属性表。
        List<SpecRow> specsTable,
        // 商品的 SKU 集合。
        List<Sku> skus,
        // SKU 规格轴集合。
        List<SpecAxis> specAxes) {

    // 把领域对象的标识、文本、价格和嵌套集合转换为接口响应字段。
    public static PublicProductDetailResponse from(PublicProductDetail detail) {
        // 设置商品图片：为当前集合建立逐项转换的数据流。
        List<String> images = detail.imageFileIds().stream()
                // 将每条已读取数据转换为所需的商品结果结构。
                .map(fileId -> "/api/v1/files/" + Long.toUnsignedString(fileId) + "/content")
                // 收集转换后的元素，形成不可修改的结果列表。
                .toList();
        // 设置商品的 SKU 集合：把已转换的元素收集为结果列表。
        List<Sku> skus = detail.skus().stream().map(Sku::from).toList();
        // 设置displayPrice：为当前集合建立逐项转换的数据流。
        BigDecimal displayPrice = detail.skus().stream()
                // 将每条已读取数据转换为所需的商品结果结构。
                .map(PublicProductDetail.PublicProductSku::price)
                // 从启用 SKU 的价格中取最低值作为商品展示起价。
                .min(BigDecimal::compareTo)
                // 没有匹配结果时使用此处声明的缺省值。
                .orElse(BigDecimal.ZERO.setScale(2));
        // 返回商品接口响应。
        return new PublicProductDetailResponse(
                // 向当前命令、记录或响应传入记录标识。
                Long.toUnsignedString(detail.id()),
                // 向当前命令、记录或响应传入商品标题。
                detail.title(),
                // 向当前命令、记录或响应传入品牌名称或记录。
                detail.brand(),
                // 传入toPlainString字段。
                displayPrice.toPlainString(),
                images.isEmpty() ? "" : images.getFirst(),
                // 传入true。
                true,
                // 向当前命令、记录或响应传入类目 ID。
                Long.toUnsignedString(detail.categoryId()),
                // 向当前命令、记录或响应传入类目名称。
                detail.categoryName(),
                // 向当前命令、记录或响应传入商品副标题。
                detail.subtitle(),
                // 传入商品图片。
                images,
                // 向当前命令、记录或响应传入商品卖点。
                detail.sellingPoints(),
                // 向当前命令、记录或响应传入描述文本。
                detail.description(),
                "",
                // 向当前命令、记录或响应传入售后服务说明。
                detail.servicePolicy(),
                // 把领域属性列表逐项转成接口中的规格参数行。
                detail.attributes().stream()
                        // 将每条已读取数据转换为所需的商品结果结构。
                        .map(attribute -> new SpecRow(attribute.label(), attribute.value()))
                        // 收集转换后的元素，形成不可修改的结果列表。
                        .toList(),
                // 传入商品的 SKU 集合。
                skus,
                // 把领域规格轴逐项转成接口中的轴名称及可选值列表。
                detail.specAxes().stream()
                        // 将每条已读取数据转换为所需的商品结果结构。
                        .map(axis -> new SpecAxis(axis.name(), axis.values()))
                        // 收集转换后的元素，形成不可修改的结果列表。
                        .toList());
    }

    // 定义商品属性的展示名称和值。
    public record SpecRow(String label, String value) {
    }

    // 定义SKU 的标识、编码、价格、规格和库存提示。
    public record Sku(
            // 记录标识。
            String id,
            // 业务编码。
            String code,
            // 规格属性和值。
            Map<String, String> specs,
            // 商品或 SKU 的价格。
            String price,
            // 启用仓库的可用库存提示。
            long stockHint,
            // SKU 是否启用。
            boolean onSale) {

        // 把领域对象的标识、文本、价格和嵌套集合转换为接口响应字段。
        private static Sku from(PublicProductDetail.PublicProductSku sku) {
            // 返回SKU 的标识、编码、价格、规格和库存提示。
            return new Sku(
                    // 向当前命令、记录或响应传入记录标识。
                    Long.toUnsignedString(sku.id()),
                    // 向当前命令、记录或响应传入业务编码。
                    sku.code(),
                    // 向当前命令、记录或响应传入规格属性和值。
                    sku.specs(),
                    // 向当前命令、记录或响应传入商品或 SKU 的价格。
                    sku.price().toPlainString(),
                    // 向当前命令、记录或响应传入启用仓库的可用库存提示。
                    sku.stockHint(),
                    // 传入true。
                    true);
        }
    }

    // 定义SKU 规格轴名称与可选值列表。
    public record SpecAxis(String name, List<String> values) {
    }
}
