// 声明 com.example.smartmall.shared.model 包，归属模型调用配置与额度管理。
package com.example.smartmall.shared.model;

// 引入 Instant，用于时间表示与可替换时钟。
import java.time.Instant;

// 提供两类模型的上限、已用次数和下一次额度重置时刻。
public record ModelCallBudgetSnapshot(int chatLimit, int chatUsed, int embeddingLimit,
        // 定义记录字段 embeddingUsed（embeddingUsed），类型为 int。
        int embeddingUsed, Instant resetsAt) { }
