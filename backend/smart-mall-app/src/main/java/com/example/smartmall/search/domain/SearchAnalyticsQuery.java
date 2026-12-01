// 搜索领域模型、排序策略和存储端口所在包。
package com.example.smartmall.search.domain;

// 引入LocalDateTime，表达UTC业务时间、日期范围或持续时间。
import java.time.LocalDateTime;

// 按时间区间、查询指纹、结果类型及检索模式筛选搜索统计日志。
public record SearchAnalyticsQuery(
        // 声明或传递from（区间开始或批次起点），保持调用参数与当前业务范围一致。
        LocalDateTime from,
        // 声明或传递to（区间结束），保持调用参数与当前业务范围一致。
        LocalDateTime to,
        // 声明或传递queryFingerprint（脱敏查询指纹），保持调用参数与当前业务范围一致。
        String queryFingerprint,
        // 声明或传递outcome（本次操作结果），保持调用参数与当前业务范围一致。
        String outcome,
        // 声明或传递mode（实际检索模式），保持调用参数与当前业务范围一致。
        String mode,
        // 声明或传递page（页码或单路结果页），保持调用参数与当前业务范围一致。
        int page,
        // 声明或传递size（每页条数），保持调用参数与当前业务范围一致。
        int size) {
}
