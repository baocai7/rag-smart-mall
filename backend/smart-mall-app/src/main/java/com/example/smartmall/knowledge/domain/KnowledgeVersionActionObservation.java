// 知识管理模块：领域数据、业务策略与持久化端口。
package com.example.smartmall.knowledge.domain;

// 引入 LocalDateTime：UTC 时间、时长和租约截止时间计算。
import java.time.LocalDateTime;

/** A historical commit receipt and a separately observed current state. */
// 历史提交回执及另外观测到的当前源版本和内容状态。
public record KnowledgeVersionActionObservation(String observation, Receipt receipt,
        // 声明或接收 observedVersionStatus：当前观测到的版本状态；observedSourceVersion：当前观测到的知识源版本。
        String observedVersionStatus, int observedSourceVersion) {
    // 精确操作的持久回执或对外确认结果。
    public record Receipt(long auditId, LocalDateTime recordedAt, KnowledgeVersionActionResult result) {
    }
}
