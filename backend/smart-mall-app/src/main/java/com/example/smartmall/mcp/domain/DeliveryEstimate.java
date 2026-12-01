// 声明 com.example.smartmall.mcp.domain 包，归属领域契约层，描述数据与接口。
package com.example.smartmall.mcp.domain;

// 引入 Instant，用于时间表示与可替换时钟。
import java.time.Instant;
// 引入 LocalDate，用于时间表示与可替换时钟。
import java.time.LocalDate;

// 携带是否可配送、模拟日期范围、来源及计算时刻的结果。
public record DeliveryEstimate(
        // 定义记录字段 serviceable（serviceable），类型为 boolean。
        boolean serviceable,
        // 定义记录字段 earliestDate（earliestDate），类型为 LocalDate。
        LocalDate earliestDate,
        // 定义记录字段 latestDate（latestDate），类型为 LocalDate。
        LocalDate latestDate,
        // 定义记录字段 source（来源），类型为 String。
        String source,
        // 定义记录字段 timestamp（时间戳），类型为 Instant。
        Instant timestamp) {
}
