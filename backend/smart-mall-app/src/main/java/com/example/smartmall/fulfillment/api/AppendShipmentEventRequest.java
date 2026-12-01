// 本文件属于履约模块的HTTP 接口与传输对象包。
package com.example.smartmall.fulfillment.api;

// 使用 NotBlank 校验接口入参。
import jakarta.validation.constraints.NotBlank;
// 使用 NotNull 校验接口入参。
import jakarta.validation.constraints.NotNull;
// 使用 Pattern 校验接口入参。
import jakarta.validation.constraints.Pattern;
// 使用 Size 校验接口入参。
import jakarta.validation.constraints.Size;
// 使用 Instant 表示或计算业务时间。
import java.time.Instant;

// AppendShipmentEventRequest：封装接口请求参数；字段约束在参数校验阶段生效。
public record AppendShipmentEventRequest(
        // 要求文本包含非空白字符。
        @NotBlank
        // 要求文本符合声明的格式。
        @Pattern(regexp = "PICKED|SHIPPED|TRANSIT|DELIVERED|EXCEPTION")
        // 声明物流事件类型。
        String eventType,
        // 要求字段必须提供非空值。
        @NotNull Instant eventTime,
        // 接收并校验物流事件发生地点。
        @Size(max = 255) String location,
        // 接收并校验业务补充说明。
        @NotBlank @Size(max = 500) String description,
        // 要求字段必须提供非空值。
        @NotNull Boolean visibleToUser) {
}
