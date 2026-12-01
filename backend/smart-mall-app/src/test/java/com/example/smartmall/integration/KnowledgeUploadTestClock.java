package com.example.smartmall.integration;

// 使用时间类型表达 UTC 时间、超时、TTL 与租约期限。
import java.time.*;
// 引入 AtomicReference，为本场景提供所需的运行或测试能力。
import java.util.concurrent.atomic.AtomicReference;

/** Shared mutable UTC clock for knowledge upload registration/cleanup HTTP ITs. */
// 知识上传测试用可推进 UTC 时钟，为登记和孤儿清理场景精确控制到期时间。
final class KnowledgeUploadTestClock extends Clock {
    // 保存可由测试推进的 UTC 时间点，使清理过期判断不依赖真实等待。
    final AtomicReference<Instant> value=new AtomicReference<>(Instant.now());
    // 把测试时钟向前推进指定时长，验证到期条件而无需等待真实时间。
    void advance(Duration duration){value.updateAndGet(i -> i.plus(duration));}
    // 返回测试时钟的 UTC 时区，保证到期判断使用同一时间基准。
    @Override public ZoneId getZone(){return ZoneOffset.UTC;}
    // 保持可控测试时钟实例，供需要 Clock 时区接口的调用使用。
    @Override public Clock withZone(ZoneId zone){return this;}
    // 返回当前当前计算值，供清理期限与过期判定。
    @Override public Instant instant(){return value.get();}
}
