package com.example.smartmall.rag.api;

// 引入 Pattern，提供输入字段的格式与长度校验。
import jakarta.validation.constraints.Pattern;
// 引入 Size，提供输入字段的格式与长度校验。
import jakarta.validation.constraints.Size;

// 创建会话的可选关联商品与标题输入。
public record CreateRagSessionRequest(
        @Pattern(regexp = "[1-9]\\d{0,19}", message = "must be a positive product id")
        // 关联商品标识，未限定商品时允许为空。
        String productId,
        @Size(max = 255, message = "must not exceed 255 characters")
        // 展示标题。
        String title) {
}
