// 商品目录模块的HTTP 接口与请求响应包。
package com.example.smartmall.catalog.api;

// 引入管理端属性的编码、名称、类型、单位与选项定义。
import com.example.smartmall.catalog.domain.ManagedAttribute;
// 引入将已校验的选项 JSON 按原生结构输出。
import com.fasterxml.jackson.annotation.JsonRawValue;

// 定义对外返回的属性数据结构，转换方法负责将领域结果映射为接口字段。
public record AdminAttributeResponse(
        // 记录标识。
        String id,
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
        // 是否启用。
        boolean enabled) {

    // 把领域对象的标识、文本、价格和嵌套集合转换为接口响应字段。
    public static AdminAttributeResponse from(ManagedAttribute attribute) {
        // 返回属性接口响应。
        return new AdminAttributeResponse(
                // 向当前命令、记录或响应传入记录标识。
                Long.toUnsignedString(attribute.id()),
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
                // 向当前命令、记录或响应传入是否启用。
                attribute.enabled());
    }
}
