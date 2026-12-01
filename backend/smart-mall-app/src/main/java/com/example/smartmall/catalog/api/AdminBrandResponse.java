// 商品目录模块的HTTP 接口与请求响应包。
package com.example.smartmall.catalog.api;

// 引入品牌的标识、名称、描述、启停、引用数量和版本。
import com.example.smartmall.catalog.domain.ManagedBrand;

// 定义对外返回的品牌数据结构，转换方法负责将领域结果映射为接口字段。
public record AdminBrandResponse(
        // 记录标识。
        String id,
        // 业务编码。
        String code,
        // 显示名称。
        String name,
        // 品牌标识图片文件 ID。
        String logoFileId,
        // 描述文本。
        String description,
        // 排序规则。
        int sort,
        // 是否启用。
        boolean enabled,
        // 关联的未删除商品数量。
        long productCount,
        // 记录版本。
        int version) {

    // 把领域对象的标识、文本、价格和嵌套集合转换为接口响应字段。
    public static AdminBrandResponse from(ManagedBrand brand) {
        // 返回品牌接口响应。
        return new AdminBrandResponse(
                Long.toUnsignedString(brand.id()),
                // 传入业务编码字段。
                brand.code(),
                // 传入显示名称字段。
                brand.name(),
                brand.logoFileId() == null ? null : Long.toUnsignedString(brand.logoFileId()),
                // 传入描述文本字段。
                brand.description(),
                // 传入显示排序值字段。
                brand.sortOrder(),
                // 传入是否启用字段。
                brand.enabled(),
                // 传入关联的未删除商品数量字段。
                brand.productCount(),
                // 传入记录版本字段。
                brand.version());
    }
}
