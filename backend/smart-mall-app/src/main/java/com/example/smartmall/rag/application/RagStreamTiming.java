// RAG 应用服务所在的包；应用层在此组织业务流程与端口调用。
package com.example.smartmall.rag.application;

// 引入后台执行与调度能力，限制任务期限并处理线程取消。
import java.util.concurrent.TimeUnit;
// 引入原子变量，协调流任务、取消和清理之间的跨线程竞争。
import java.util.concurrent.atomic.AtomicInteger;
// 注入单调时钟函数，便于稳定地计算工作耗时。
import java.util.function.LongSupplier;

/** Monotonic worker timings; transport admission and queue time are measured by the HTTP client. */
// 使用单调时钟测量工作线程内首字、生成与总耗时，不包含 HTTP 准入和排队时间。
final class RagStreamTiming {
    // 保存单调纳秒时钟来源。
    private final LongSupplier nanoTime;
    // 保存当前工作的计时起点。
    private final long started;
    // 保存尚未记录时为负一的首 token 耗时。
    private final AtomicInteger firstToken = new AtomicInteger(-1);
    // 保存模型生成的纳秒起点。
    private long generationStarted;
    // 保存已经计算出的模型生成毫秒耗时。
    private int generation;

    // 通过构造器装配此流程所需依赖，具体责任见各字段说明。
    RagStreamTiming() {
        // 补齐本重载缺省的依赖或可选字段，复用完整构造器。
        this(System::nanoTime);
    }

    // 通过构造器装配此流程所需依赖，具体责任见各字段说明。
    RagStreamTiming(LongSupplier nanoTime) {
        // 装配单调纳秒时钟来源。
        this.nanoTime = nanoTime;
        // 装配当前工作的计时起点。
        this.started = nanoTime.getAsLong();
    }

    // 记录模型生成起点，供生成阶段耗时统计使用。
    void startGeneration() {
        // 读取模型生成的纳秒起点，作为本轮后续校验和返回的依据。
        generationStarted = nanoTime.getAsLong();
    }

    // 用原子比较只记录首个非空 token 到达的总耗时。
    void recordFirstToken() {
        // 以原子比较更新协调版本或一次性标记，避免竞争覆盖。
        firstToken.compareAndSet(-1, totalMs());
    }

    // 计算从生成起点到当前的单调时钟耗时。
    void finishGeneration() {
        // 用单调时钟计算模型生成经过的时间，转为毫秒后保存。
        generation = millis(nanoTime.getAsLong() - generationStarted);
    }

    // 返回非负首 token 耗时，尚未收到 token 时按零处理。
    int firstTokenMs() {
        // 尚无首 token 时返回零，否则返回第一次非空增量到达的耗时。
        return Math.max(0, firstToken.get());
    }

    // 返回已记录的生成阶段耗时。
    int generationMs() {
        // 返回最近一次 finishGeneration 已保存的模型生成毫秒耗时。
        return generation;
    }

    // 计算从工作线程计时器创建到当前的总耗时。
    int totalMs() {
        // 用当前单调时钟减创建时刻，计算工作线程内的总耗时。
        return millis(nanoTime.getAsLong() - started);
    }

    // 把纳秒转换为毫秒，并钳制到非负 int 范围。
    private static int millis(long nanos) {
        // 把纳秒换算为毫秒，再限制为非负 int，防止时差或超长任务导致溢出。
        return (int) Math.min(Integer.MAX_VALUE, Math.max(0, TimeUnit.NANOSECONDS.toMillis(nanos)));
    }
}
