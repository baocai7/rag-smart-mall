// 知识管理模块：HTTP 入口与请求响应模型。
package com.example.smartmall.knowledge.api;

// 引入 ApiException：统一业务错误与对外错误码。
import com.example.smartmall.shared.error.ApiException;
// 引入 ErrorCode：统一业务错误与对外错误码。
import com.example.smartmall.shared.error.ErrorCode;
// 引入 JsonNode：严格 JSON 解析与请求字段校验。
import com.fasterxml.jackson.databind.JsonNode;
// 引入 Min：配置或请求字段的校验约束。
import jakarta.validation.constraints.Min;
// 引入 NotNull：配置或请求字段的校验约束。
import jakarta.validation.constraints.NotNull;

// 后台请求参数结构，承载知识源或版本操作所需字段并交给业务层校验。
public record UpdateKnowledgeSourceProductRequest(
        // 声明或接收 productId：关联商品标识。
        JsonNode productId,
        // 声明 @NotNull @Min 注解所约定的框架绑定或校验行为。
        @NotNull @Min(0) Integer version) {

    // 要求 JSON 明确包含商品字段，区分显式解绑与遗漏。
    public String productIdValue() {
        // 根据关联商品标识判断是否进入本分支（productId == null)）。
        if (productId == null) {
            // 参数格式或边界不符合接口约定。
            throw new ApiException(ErrorCode.VALIDATION_FAILED, "productId is required.");
        }
        // 根据关联商品标识判断是否进入本分支（productId.isNull())）。
        if (productId.isNull()) {
            // 返回空值表示没有可确认的目标或提交结果，调用方必须按缺失分支处理。
            return null;
        }
        // 根据关联商品标识判断是否进入本分支（!productId.isTextual())）。
        if (!productId.isTextual()) {
            // 参数格式或边界不符合接口约定。
            throw new ApiException(ErrorCode.VALIDATION_FAILED,
                    "productId must be a decimal string or null.");
        }
        // 返回productId.textValue()（关联商品标识）。
        return productId.textValue();
    }
}
