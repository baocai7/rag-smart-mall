// 商品目录模块的HTTP 接口与请求响应包。
package com.example.smartmall.catalog.api;

// 引入Spring 路由、权限或请求字段校验。
import jakarta.validation.constraints.Min;
// 引入Spring 路由、权限或请求字段校验。
import jakarta.validation.constraints.NotBlank;
// 引入Spring 路由、权限或请求字段校验。
import jakarta.validation.constraints.NotNull;
// 引入Spring 路由、权限或请求字段校验。
import jakarta.validation.constraints.Size;

// 定义商品媒体请求体；字段上的校验注解约束输入格式，具体业务规则由应用服务继续检查。
public record CreateProductMediaRequest(
        // 文件 ID；不可为空白。
        @NotBlank String fileId,
        // 媒体类型；不可为空白，长度不超过 16。
        @NotBlank @Size(max = 16) String mediaType,
        // 是否作为商品主图；必填。
        @NotNull Boolean main,
        // 排序规则；必填，不得小于 0。
        @NotNull @Min(0) Integer sort,
        // 媒体替代说明；长度不超过 255。
        @Size(max = 255) String altText,
        // 调用方持有的父商品版本；必填，不得小于 0。
        @NotNull @Min(0) Long productVersion) {
}
