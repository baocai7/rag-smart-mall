// 商品目录模块的HTTP 接口与请求响应包。
package com.example.smartmall.catalog.api;

// 引入商品分页结果。
import com.example.smartmall.catalog.domain.PublicProductPage;
// 引入商品摘要。
import com.example.smartmall.catalog.domain.PublicProductSummary;
// 引入有序列表。
import java.util.List;

// 定义对外返回的商品数据结构，转换方法负责将领域结果映射为接口字段。
public record PublicProductPageResponse(
        // 当前页数据。
        List<Item> items,
        // 满足条件的总记录数。
        long total,
        // 页码（从 1 开始）。
        int page,
        // 每页条数。
        int size) {

    // 把领域对象的标识、文本、价格和嵌套集合转换为接口响应字段。
    public static PublicProductPageResponse from(PublicProductPage page) {
        // 返回商品接口响应。
        return new PublicProductPageResponse(
                page.items().stream().map(Item::from).toList(),
                // 传入满足条件的总记录数字段。
                page.total(),
                // 传入页码（从 1 开始）字段。
                page.page(),
                // 传入每页条数字段。
                page.size());
    }

    // 定义商品分页中的单条展示摘要。
    public record Item(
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
            // 可购买的默认 SKU ID。
            String defaultSkuId) {

        // 把领域对象的标识、文本、价格和嵌套集合转换为接口响应字段。
        private static Item from(PublicProductSummary summary) {
            // 返回商品分页中的单条展示摘要。
            return new Item(
                    // 向当前命令、记录或响应传入记录标识。
                    Long.toUnsignedString(summary.id()),
                    // 向当前命令、记录或响应传入商品标题。
                    summary.title(),
                    // 向当前命令、记录或响应传入品牌名称或记录。
                    summary.brand(),
                    // 向当前命令、记录或响应传入商品或 SKU 的价格。
                    summary.price().toPlainString(),
                    // 没有封面文件时返回空地址；有文件时在下一部分拼接受控内容访问地址。
                    summary.coverFileId() == null ? ""
                            : "/api/v1/files/" + Long.toUnsignedString(summary.coverFileId())
                                    + "/content",
                    // 传入true。
                    true,
                    // 向当前命令、记录或响应传入类目 ID。
                    Long.toUnsignedString(summary.categoryId()),
                    // 向当前命令、记录或响应传入类目名称。
                    summary.categoryName(),
                    // 向当前命令、记录或响应传入商品副标题。
                    summary.subtitle(),
                    // 没有可购买默认 SKU 时保留 null，否则把 SKU ID 转为字符串。
                    summary.defaultSkuId() == null ? null
                            : Long.toUnsignedString(summary.defaultSkuId()));
        }
    }
}
