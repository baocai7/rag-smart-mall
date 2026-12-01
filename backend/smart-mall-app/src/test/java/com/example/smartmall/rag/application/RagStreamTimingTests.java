// 将本组单元测试放入 RAG 包，便于访问同包测试夹具与业务类型。
package com.example.smartmall.rag.application;

// 引入 assertThat 断言能力，用于比较业务结果与预期。
import static org.assertj.core.api.Assertions.assertThat;

// 引入并发工具 TimeUnit，控制异步任务顺序并观察取消结果。
import java.util.concurrent.TimeUnit;
// 引入并发工具 AtomicLong，控制异步任务顺序并观察取消结果。
import java.util.concurrent.atomic.AtomicLong;
// 引入 JUnit 的 Test，用于声明测试生命周期或参数化场景。
import org.junit.jupiter.api.Test;

// 通过可控纳秒时钟验证首字、生成和总耗时的测试。
class RagStreamTimingTests {
    @Test
    // 验证首字耗时、生成耗时及总耗时分别计量，后续 token 不覆盖首字时间。
    void separatesFirstTokenGenerationAndCompletionAndKeepsFirstToken() {
        // 使用原子状态 now，让模拟回调与测试线程安全地共享执行进度或身份变化。
        AtomicLong now = new AtomicLong();
        // 创建生成耗时计量器，使用测试提供的单调纳秒时钟，注入当前测试的模拟协作者。
        RagStreamTiming timing = new RagStreamTiming(now::get);
        // 把单调时钟推进到代码指定纳秒时刻，使耗时断言不依赖真实等待。
        now.set(TimeUnit.MILLISECONDS.toNanos(10));
        // 记录本轮生成开始的单调时钟时间。
        timing.startGeneration();
        // 把单调时钟推进到代码指定纳秒时刻，使耗时断言不依赖真实等待。
        now.set(TimeUnit.MILLISECONDS.toNanos(60));
        // 只在首次文本到达时记录首字时间。
        timing.recordFirstToken();
        // 把单调时钟推进到代码指定纳秒时刻，使耗时断言不依赖真实等待。
        now.set(TimeUnit.MILLISECONDS.toNanos(150));
        // 只在首次文本到达时记录首字时间。
        timing.recordFirstToken();
        // 固定生成结束时间，使后续总耗时增长不影响生成耗时。
        timing.finishGeneration();
        // 检查首次文本到达耗时应等于 60。
        assertThat(timing.firstTokenMs()).isEqualTo(60);
        // 检查模型生成阶段耗时应等于 140。
        assertThat(timing.generationMs()).isEqualTo(140);
        // 把单调时钟推进到代码指定纳秒时刻，使耗时断言不依赖真实等待。
        now.set(TimeUnit.MILLISECONDS.toNanos(170));
        // 检查完整请求累计耗时应等于 170。
        assertThat(timing.totalMs()).isEqualTo(170);
        // 检查模型生成阶段耗时应等于 140。
        assertThat(timing.generationMs()).isEqualTo(140);
    }

    @Test
    // 验证零毫秒首字也是有效记录，超长耗时被裁剪为整数上限。
    void zeroMillisecondFirstTokenIsNotOverwrittenAndLargeDurationsAreBounded() {
        // 使用原子状态 now，让模拟回调与测试线程安全地共享执行进度或身份变化。
        AtomicLong now = new AtomicLong();
        // 创建生成耗时计量器，使用测试提供的单调纳秒时钟，注入当前测试的模拟协作者。
        RagStreamTiming timing = new RagStreamTiming(now::get);
        // 记录本轮生成开始的单调时钟时间。
        timing.startGeneration();
        // 只在首次文本到达时记录首字时间。
        timing.recordFirstToken();
        // 把单调时钟推进到代码指定纳秒时刻，使耗时断言不依赖真实等待。
        now.set(TimeUnit.MILLISECONDS.toNanos((long) Integer.MAX_VALUE + 100));
        // 只在首次文本到达时记录首字时间。
        timing.recordFirstToken();
        // 固定生成结束时间，使后续总耗时增长不影响生成耗时。
        timing.finishGeneration();
        // 检查首次文本到达耗时应为零。
        assertThat(timing.firstTokenMs()).isZero();
        // 检查模型生成阶段耗时应等于 Integer.MAX_VALUE。
        assertThat(timing.generationMs()).isEqualTo(Integer.MAX_VALUE);
        // 检查完整请求累计耗时应等于 Integer.MAX_VALUE。
        assertThat(timing.totalMs()).isEqualTo(Integer.MAX_VALUE);
    }
}
