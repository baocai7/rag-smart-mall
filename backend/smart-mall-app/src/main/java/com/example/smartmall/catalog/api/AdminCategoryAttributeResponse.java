// 商品目录模块的HTTP 接口与请求响应包。
package com.example.smartmall.catalog.api;

// 引入属性定义与类目绑定标记。
import com.example.smartmall.catalog.domain.ManagedCategoryAttribute;
// 引入将已校验的选项 JSON 按原生结构输出。
import com.fasterxml.jackson.annotation.JsonRawValue;

// 定义对外返回的类目属性绑定数据结构，转换方法负责将领域结果映射为接口字段。
public record AdminCategoryAttributeResponse(
        // 属性 ID。
        String attributeId,
        // 业务编码。
        String code,
        // 显示名称。
        String name,
        // 属性值类型。
        String valueType,
        // 数值属性单位。
        String unit,
        // 属性允许选项的 JSON。
        @JsonRawValue String optionJson,
        // 该属性是否必填。
        boolean required,
        // SKU 记录或查询条件。
        boolean sku,
        // 显示排序值。
        int sortOrder) {

    // 把领域对象的标识、文本、价格和嵌套集合转换为接口响应字段。
    public static AdminCategoryAttributeResponse from(ManagedCategoryAttribute attribute) {
        // 返回类目属性绑定接口响应。
        return new AdminCategoryAttributeResponse(
                // 向当前命令、记录或响应传入属性 ID。
                Long.toUnsignedString(attribute.attributeId()),
                // 向当前命令、记录或响应传入业务编码。
                attribute.code(),
                // 向当前命令、记录或响应传入显示名称。
                attribute.name(),
                // 向当前命令、记录或响应传入属性值类型。
                attribute.valueType(),
                // 向当前命令、记录或响应传入数值属性单位。
                attribute.unit(),
                // 向当前命令、记录或响应传入属性允许选项的 JSON。
                attribute.optionJson(),
                // 向当前命令、记录或响应传入该属性是否必填。
                attribute.required(),
                // 向当前命令、记录或响应传入SKU 记录或查询条件。
                attribute.sku(),
                // 向当前命令、记录或响应传入显示排序值。
                attribute.sortOrder());
    }
}
