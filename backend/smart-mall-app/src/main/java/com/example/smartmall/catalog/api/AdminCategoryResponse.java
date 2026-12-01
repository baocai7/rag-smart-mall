// 商品目录模块的HTTP 接口与请求响应包。
package com.example.smartmall.catalog.api;

// 引入类目的标识、父节点、层级、启停、引用数量和版本。
import com.example.smartmall.catalog.domain.ManagedCategory;

// 定义对外返回的类目数据结构，转换方法负责将领域结果映射为接口字段。
public record AdminCategoryResponse(
        // 记录标识。
        String id,
        // 父类目 ID。
        String parentId,
        // 业务编码。
        String code,
        // 显示名称。
        String name,
        // 类目层级。
        int level,
        // 排序规则。
        int sort,
        // 是否启用。
        boolean enabled,
        // 关联的未删除商品数量。
        long productCount,
        // 记录版本。
        int version) {

    // 把领域对象的标识、文本、价格和嵌套集合转换为接口响应字段。
    public static AdminCategoryResponse from(ManagedCategory category) {
        // 返回类目接口响应。
        return new AdminCategoryResponse(
                // 向当前命令、记录或响应传入记录标识。
                Long.toUnsignedString(category.id()),
                // 向当前命令、记录或响应传入父类目 ID。
                category.parentId() == null ? null : Long.toUnsignedString(category.parentId()),
                // 向当前命令、记录或响应传入业务编码。
                category.code(),
                // 向当前命令、记录或响应传入显示名称。
                category.name(),
                // 向当前命令、记录或响应传入类目层级。
                category.level(),
                // 向当前命令、记录或响应传入显示排序值。
                category.sortOrder(),
                // 向当前命令、记录或响应传入是否启用。
                category.enabled(),
                // 向当前命令、记录或响应传入关联的未删除商品数量。
                category.productCount(),
                // 向当前命令、记录或响应传入记录版本。
                category.version());
    }
}
