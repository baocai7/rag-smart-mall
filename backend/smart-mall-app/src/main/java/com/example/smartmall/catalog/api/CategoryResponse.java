// 商品目录模块的HTTP 接口与请求响应包。
package com.example.smartmall.catalog.api;

// 引入包含子节点的目录树数据。
import com.example.smartmall.catalog.domain.CategoryTreeNode;
// 引入有序列表。
import java.util.List;

// 定义对外返回的类目数据结构，转换方法负责将领域结果映射为接口字段。
public record CategoryResponse(
        // 记录标识。
        String id,
        // 业务编码。
        String code,
        // 显示名称。
        String name,
        // 类目层级。
        int level,
        // 子类目节点。
        List<CategoryResponse> children) {

    // 构造记录时复制其中的集合，防止外部修改影响已生成的目录结果。
    public CategoryResponse {
        // 设置子类目节点：保持元素顺序的不可修改集合副本，防止调用方更改快照。
        children = List.copyOf(children);
    }

    // 把领域对象的标识、文本、价格和嵌套集合转换为接口响应字段。
    public static CategoryResponse from(CategoryTreeNode category) {
        // 返回类目接口响应。
        return new CategoryResponse(
                // 向当前命令、记录或响应传入记录标识。
                Long.toUnsignedString(category.id()),
                // 向当前命令、记录或响应传入业务编码。
                category.code(),
                // 向当前命令、记录或响应传入显示名称。
                category.name(),
                // 向当前命令、记录或响应传入类目层级。
                category.level(),
                category.children().stream().map(CategoryResponse::from).toList());
    }
}
