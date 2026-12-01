// 商品目录模块的HTTP 接口与请求响应包。
package com.example.smartmall.catalog.api;

// 引入请求体级联校验。
import jakarta.validation.Valid;
// 引入Spring 路由、权限或请求字段校验。
import jakarta.validation.constraints.Min;
// 引入Spring 路由、权限或请求字段校验。
import jakarta.validation.constraints.NotBlank;
// 引入Spring 路由、权限或请求字段校验。
import jakarta.validation.constraints.NotNull;
// 引入Spring 路由、权限或请求字段校验。
import jakarta.validation.constraints.Size;
// 引入有序列表。
import java.util.List;

// 定义SKU请求体；字段上的校验注解约束输入格式，具体业务规则由应用服务继续检查。
public record ReplaceProductSkuRequest(
        // SKU 编码；不可为空白，长度不超过 64。
        @NotBlank @Size(max = 64) String skuCode,
        // SKU 条码；长度不超过 64。
        @Size(max = 64) String barcode,
        // 规格属性和值；执行字段级联校验，必填，长度不超过 20。
        @NotNull @Size(max = 20) List<@Valid ProductSkuSpecRequest> specs,
        // 销售价；不可为空白，长度不超过 32。
        @NotBlank @Size(max = 32) String salePrice,
        // 市场参考价；长度不超过 32。
        @Size(max = 32) String marketPrice,
        // SKU 重量（克）；必填，不得小于 0。
        @NotNull @Min(0) Integer weightGrams,
        // 是否启用；必填。
        @NotNull Boolean enabled,
        // 排序规则；必填，不得小于 0。
        @NotNull @Min(0) Integer sort,
        // 记录版本；必填，不得小于 0。
        @NotNull @Min(0) Long version,
        // 调用方持有的父商品版本；必填，不得小于 0。
        @NotNull @Min(0) Long productVersion) {
}
