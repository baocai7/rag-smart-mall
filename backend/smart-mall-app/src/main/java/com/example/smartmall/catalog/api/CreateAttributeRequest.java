// 商品目录模块的HTTP 接口与请求响应包。
package com.example.smartmall.catalog.api;

// 引入Spring 路由、权限或请求字段校验。
import jakarta.validation.constraints.NotBlank;
// 引入Spring 路由、权限或请求字段校验。
import jakarta.validation.constraints.Size;
// 引入有序列表。
import java.util.List;

// 定义属性请求体；字段上的校验注解约束输入格式，具体业务规则由应用服务继续检查。
public record CreateAttributeRequest(
        // 业务编码；不可为空白，长度不超过 64。
        @NotBlank @Size(max = 64) String code,
        // 显示名称；不可为空白，长度不超过 128。
        @NotBlank @Size(max = 128) String name,
        // 属性值类型；不可为空白，长度不超过 16。
        @NotBlank @Size(max = 16) String valueType,
        // 数值属性单位；长度不超过 32。
        @Size(max = 32) String unit,
        // 允许的属性选项；不可为空白，长度不超过 100。
        @Size(max = 100) List<@NotBlank @Size(max = 64) String> options) {
}
