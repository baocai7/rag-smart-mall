// 搜索领域模型、排序策略和存储端口所在包。
package com.example.smartmall.search.domain;

// 引入LocalDate，表达UTC业务时间、日期范围或持续时间。
import java.time.LocalDate;

// 一天的搜索量、无结果量、降级量、不可用量与平均响应耗时。
public record SearchAnalyticsTrendPoint(
        // 声明或传递date（统计日期）、searches（当日搜索次数）、noResults（当日无结果次数）、degraded（当日降级次数或当前是否降级）、unavailable（当日不可用次数）、averageLatencyMs（平均响应耗时毫秒数），保持调用参数与当前业务范围一致。
        LocalDate date, long searches, long noResults, long degraded, long unavailable, double averageLatencyMs) {
}
