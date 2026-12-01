// 搜索领域模型、排序策略和存储端口所在包。
package com.example.smartmall.search.domain;

// 引入LocalDateTime，表达UTC业务时间、日期范围或持续时间。
import java.time.LocalDateTime;

/** A fencing token identifies this lease acquisition, even if a worker name is reused. */
// 商品增量事件领取凭据，随机租约令牌区分同名worker的不同领取批次，防止过期持有者确认结果。
public record ProductOutboxClaim(long outboxId, String eventId, long jobId,
        // 声明或传递productId（商品标识）、aggregateVersion（事件产生时商品版本）、eventType（商品变更事件类型）、retryCount（累计重试次数），保持调用参数与当前业务范围一致。
        long productId, long aggregateVersion, String eventType, int retryCount,
        // 声明或传递leaseToken（本次领取的随机隔离令牌）、leaseUntil（租约到期时间），保持调用参数与当前业务范围一致。
        String leaseToken, LocalDateTime leaseUntil) {
}
