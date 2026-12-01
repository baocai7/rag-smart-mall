// 商品目录模块的HTTP 接口与请求响应包。
package com.example.smartmall.catalog.api;

// 引入商品完整详情。
import com.example.smartmall.catalog.domain.ManagedProductDetail;
// 引入有序列表。
import java.util.List;
// 引入键值映射。
import java.util.Map;

// 定义对外返回的商品数据结构，转换方法负责将领域结果映射为接口字段。
public record AdminProductDetailResponse(
        // 记录标识。
        String id,
        // 商品编号。
        String productNo,
        // 商品标题。
        String title,
        // 商品副标题。
        String subtitle,
        // 品牌 ID。
        String brandId,
        // 品牌名称或记录。
        String brand,
        // 类目 ID。
        String categoryId,
        // 类目名称。
        String categoryName,
        // 封面访问地址。
        String cover,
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
        // 状态。
        String status,
        // MySQL 中的商品版本。
        int mysqlVersion,
        // 已确认应用到搜索索引的版本。
        long esVersion,
        // 最近上架时间。
        String publishedAt,
        // 最近更新时间。
        String updatedAt,
        // 商品媒体关联列表。
        List<Media> media,
        // 商品的 SKU 集合。
        List<Sku> skus,
        // SKU 规格轴集合。
        List<SpecAxis> specAxes) {

    // 把领域对象的标识、文本、价格和嵌套集合转换为接口响应字段。
    public static AdminProductDetailResponse from(ManagedProductDetail detail) {
        // 设置商品媒体关联列表：把已转换的元素收集为结果列表。
        List<Media> media = detail.media().stream().map(Media::from).toList();
        // 设置商品图片：商品媒体关联列表的stream。
        List<String> images = media.stream()
                // 只保留满足当前业务条件的元素。
                .filter(item -> "IMAGE".equals(item.type()))
                // 将每条已读取数据转换为所需的商品结果结构。
                .map(Media::url)
                // 收集转换后的元素，形成不可修改的结果列表。
                .toList();
        // 返回商品接口响应。
        return new AdminProductDetailResponse(
                // 向当前命令、记录或响应传入记录标识。
                Long.toUnsignedString(detail.id()),
                // 向当前命令、记录或响应传入商品编号。
                detail.productNo(),
                // 向当前命令、记录或响应传入商品标题。
                detail.title(),
                // 向当前命令、记录或响应传入商品副标题。
                detail.subtitle(),
                // 向当前命令、记录或响应传入品牌 ID。
                detail.brandId() == null ? "" : Long.toUnsignedString(detail.brandId()),
                // 向当前命令、记录或响应传入品牌名称或记录。
                detail.brand(),
                // 向当前命令、记录或响应传入类目 ID。
                Long.toUnsignedString(detail.categoryId()),
                // 向当前命令、记录或响应传入类目名称。
                detail.categoryName(),
                images.isEmpty() ? "" : images.getFirst(),
                // 传入商品图片。
                images,
                // 向当前命令、记录或响应传入商品卖点。
                detail.sellingPoints(),
                // 向当前命令、记录或响应传入描述文本。
                detail.description(),
                "",
                // 向当前命令、记录或响应传入售后服务说明。
                detail.servicePolicy(),
                // 向当前命令、记录或响应传入状态。
                detail.status(),
                // 向当前命令、记录或响应传入MySQL 中的商品版本。
                detail.mysqlVersion(),
                // 向当前命令、记录或响应传入已确认应用到搜索索引的版本。
                detail.esVersion(),
                // 向当前命令、记录或响应传入最近上架时间。
                detail.publishedAt() == null ? "" : detail.publishedAt().toString(),
                // 向当前命令、记录或响应传入最近更新时间。
                detail.updatedAt().toString(),
                // 传入商品媒体关联列表。
                media,
                detail.skus().stream().map(Sku::from).toList(),
                // 把领域规格轴逐项转成接口中的轴名称及可选值列表。
                detail.specAxes().stream()
                        // 将每条已读取数据转换为所需的商品结果结构。
                        .map(axis -> new SpecAxis(axis.name(), axis.values()))
                        // 收集转换后的元素，形成不可修改的结果列表。
                        .toList());
    }

    // 定义媒体文件标识、内容地址、类型、主图与排序说明。
    public record Media(
            // 文件 ID。
            String fileId,
            // 媒体内容访问地址。
            String url,
            // 媒体或属性类型。
            String type,
            // 是否作为商品主图。
            boolean main,
            // 排序规则。
            int sort,
            // 媒体替代说明。
            String altText) {

        // 把领域对象的标识、文本、价格和嵌套集合转换为接口响应字段。
        private static Media from(ManagedProductDetail.ManagedProductMedia media) {
            // 设置文件 ID：把数字 ID 转成字符串，避免前端整数精度损失。
            String fileId = Long.toUnsignedString(media.fileId());
            // 返回媒体文件标识、内容地址、类型、主图与排序说明。
            return new Media(
                    // 传入文件 ID。
                    fileId,
                    "/api/v1/admin/files/" + fileId + "/content",
                    // 传入媒体或属性类型字段。
                    media.type(),
                    // 传入是否作为商品主图字段。
                    media.main(),
                    // 按统一显示顺序排序当前类目列表。
                    media.sort(),
                    // 传入媒体替代说明字段。
                    media.altText());
        }
    }

    // 定义SKU 的标识、编码、价格、规格和库存提示。
    public record Sku(
            // 记录标识。
            String id,
            // 业务编码。
            String code,
            // SKU 条码。
            String barcode,
            // 规格属性和值。
            Map<String, String> specs,
            // 商品或 SKU 的价格。
            String price,
            // 市场参考价。
            String marketPrice,
            // SKU 重量（克）。
            int weightGrams,
            // 启用仓库的可用库存提示。
            long stockHint,
            // SKU 是否启用。
            boolean onSale,
            // 记录版本。
            int version) {

        // 把领域对象的标识、文本、价格和嵌套集合转换为接口响应字段。
        private static Sku from(ManagedProductDetail.ManagedProductSku sku) {
            // 返回SKU 的标识、编码、价格、规格和库存提示。
            return new Sku(
                    // 向当前命令、记录或响应传入记录标识。
                    Long.toUnsignedString(sku.id()),
                    // 向当前命令、记录或响应传入业务编码。
                    sku.code(),
                    // 向当前命令、记录或响应传入SKU 条码。
                    sku.barcode(),
                    // 向当前命令、记录或响应传入规格属性和值。
                    sku.specs(),
                    // 向当前命令、记录或响应传入商品或 SKU 的价格。
                    sku.price().toPlainString(),
                    // 向当前命令、记录或响应传入市场参考价。
                    sku.marketPrice() == null ? "" : sku.marketPrice().toPlainString(),
                    // 向当前命令、记录或响应传入SKU 重量（克）。
                    sku.weightGrams(),
                    // 向当前命令、记录或响应传入启用仓库的可用库存提示。
                    sku.stockHint(),
                    // 向当前命令、记录或响应传入SKU 是否启用。
                    sku.onSale(),
                    // 向当前命令、记录或响应传入记录版本。
                    sku.version());
        }
    }

    // 定义SKU 规格轴名称与可选值列表。
    public record SpecAxis(String name, List<String> values) {
    }
}
