// 本文件属于交易模块的HTTP 接口与传输对象包。
package com.example.smartmall.trade.api;

// 使用 NotBlank 校验接口入参。
import jakarta.validation.constraints.NotBlank;
// 引入 BigDecimal，用于精确十进制金额，避免使用浮点数计算价格。
import java.math.BigDecimal;

// ReviewAfterSaleRequest：封装接口请求参数；字段约束在参数校验阶段生效。
public record ReviewAfterSaleRequest(
        // 要求文本包含非空白字符。
        @NotBlank String action,
        // 声明审核同意退款金额。
        BigDecimal approvedAmount,
        // 声明售后审核说明。
        String resultText
) {}
