// 商品目录模块的HTTP 接口与请求响应包。
package com.example.smartmall.catalog.api;

// 引入商品分页结果。
import com.example.smartmall.catalog.domain.ManagedProductPage;
// 引入商品摘要。
import com.example.smartmall.catalog.domain.ManagedProductSummary;
// 引入有序列表。
import java.util.List;

// 定义对外返回的商品数据结构，转换方法负责将领域结果映射为接口字段。
public record AdminProductPageResponse(
        // 当前页数据。
        List<Item> items,
        // 满足条件的总记录数。
        long total,
        // 页码（从 1 开始）。
        int page,
        // 每页条数。
        int size) {

    // 把领域对象的标识、文本、价格和嵌套集合转换为接口响应字段。
    public static AdminProductPageResponse from(ManagedProductPage page) {
        // 返回商品接口响应。
        return new AdminProductPageResponse(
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
            // 商品编号。
            String productNo,
            // 商品标题。
            String title,
            // 品牌名称或记录。
            String brand,
            // 封面访问地址。
            String cover,
            // 类目 ID。
            String categoryId,
            // 类目名称。
            String categoryName,
            // SKU 数量。
            long skuCount,
            // 状态。
            String status,
            // MySQL 中的商品版本。
            int mysqlVersion,
            // 已确认应用到搜索索引的版本。
            long esVersion,
            // 最近更新时间。
            String updatedAt,
            // 商品或 SKU 的价格。
            String price) {

        // 把领域对象的标识、文本、价格和嵌套集合转换为接口响应字段。
        private static Item from(ManagedProductSummary summary) {
            // 返回商品分页中的单条展示摘要。
            return new Item(
                    // 向当前命令、记录或响应传入记录标识。
                    Long.toUnsignedString(summary.id()),
                    // 向当前命令、记录或响应传入商品编号。
                    summary.productNo(),
                    // 向当前命令、记录或响应传入商品标题。
                    summary.title(),
                    // 向当前命令、记录或响应传入品牌名称或记录。
                    summary.brand(),
                    // 没有封面文件时返回空地址；有文件时在下一部分拼接受控内容访问地址。
                    summary.coverFileId() == null ? ""
                            : "/api/v1/admin/files/" + Long.toUnsignedString(summary.coverFileId())
                                    + "/content",
                    // 向当前命令、记录或响应传入类目 ID。
                    Long.toUnsignedString(summary.categoryId()),
                    // 向当前命令、记录或响应传入类目名称。
                    summary.categoryName(),
                    // 向当前命令、记录或响应传入SKU 数量。
                    summary.skuCount(),
                    // 向当前命令、记录或响应传入状态。
                    summary.status(),
                    // 向当前命令、记录或响应传入MySQL 中的商品版本。
                    summary.mysqlVersion(),
                    // 向当前命令、记录或响应传入已确认应用到搜索索引的版本。
                    summary.esVersion(),
                    // 向当前命令、记录或响应传入最近更新时间。
                    summary.updatedAt().toString(),
                    // 向当前命令、记录或响应传入商品或 SKU 的价格。
                    summary.price().toPlainString());
        }
    }
}
