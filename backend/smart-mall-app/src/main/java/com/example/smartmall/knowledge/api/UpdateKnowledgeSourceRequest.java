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
// 引入 NotBlank：配置或请求字段的校验约束。
import jakarta.validation.constraints.NotBlank;
// 引入 NotNull：配置或请求字段的校验约束。
import jakarta.validation.constraints.NotNull;
// 引入 Size：配置或请求字段的校验约束。
import jakarta.validation.constraints.Size;

// 后台请求参数结构，承载知识源或版本操作所需字段并交给业务层校验。
public record UpdateKnowledgeSourceRequest(
        // 声明 @NotBlank String sourceType, 注解所约定的框架绑定或校验行为。
        @NotBlank String sourceType,
        // 声明 @NotBlank @Size 注解所约定的框架绑定或校验行为。
        @NotBlank @Size(max = 255) String title,
        // 声明或接收 description：知识源说明。
        JsonNode description,
        // 声明 @NotNull @Min 注解所约定的框架绑定或校验行为。
        @NotNull @Min(0) Integer version) {

    // 要求 JSON 明确包含说明字段，区分主动清空与遗漏。
    public String descriptionValue() {
        // 根据知识源说明判断是否进入本分支（description == null)）。
        if (description == null) {
            // 参数格式或边界不符合接口约定。
            throw new ApiException(ErrorCode.VALIDATION_FAILED,
                    "description is required; use null to clear it.");
        }
        // 根据知识源说明判断是否进入本分支（description.isNull())）。
        if (description.isNull()) {
            // 返回空值表示没有可确认的目标或提交结果，调用方必须按缺失分支处理。
            return null;
        }
        // 根据知识源说明判断是否进入本分支（!description.isTextual())）。
        if (!description.isTextual()) {
            // 参数格式或边界不符合接口约定。
            throw new ApiException(ErrorCode.VALIDATION_FAILED,
                    "description must be a string or null.");
        }
        // 返回description.textValue()（知识源说明）。
        return description.textValue();
    }
}
