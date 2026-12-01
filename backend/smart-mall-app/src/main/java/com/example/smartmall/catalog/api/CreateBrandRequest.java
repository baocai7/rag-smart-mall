// 商品目录模块的HTTP 接口与请求响应包。
package com.example.smartmall.catalog.api;

// 引入Spring 路由、权限或请求字段校验。
import jakarta.validation.constraints.Min;
// 引入Spring 路由、权限或请求字段校验。
import jakarta.validation.constraints.NotBlank;
// 引入Spring 路由、权限或请求字段校验。
import jakarta.validation.constraints.Size;

// 定义品牌请求体；字段上的校验注解约束输入格式，具体业务规则由应用服务继续检查。
public record CreateBrandRequest(
        // 业务编码；不可为空白，长度不超过 64。
        @NotBlank @Size(max = 64) String code,
        // 显示名称；不可为空白，长度不超过 128。
        @NotBlank @Size(max = 128) String name,
        // 描述文本；长度不超过 1000。
        @Size(max = 1000) String description,
        // 排序规则；不得小于 0。
        @Min(0) Integer sort) {
}
