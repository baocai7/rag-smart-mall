// 声明 com.example.smartmall.shared.trace 包，归属请求追踪工具。
package com.example.smartmall.shared.trace;

// 静态引入 assertThat，供下方测试断言、请求构造或辅助调用直接使用。
import static org.assertj.core.api.Assertions.assertThat;

// 引入 Test，用于JUnit 测试生命周期。
import org.junit.jupiter.api.Test;

// 验证 TraceIdGenerator 的实现、边界和失败处理；下方用例给出具体场景。
class TraceIdGeneratorTests {

    // 初始化generator（TraceIdGenerator），保存当前对象需要的状态。
    private final TraceIdGenerator generator = new TraceIdGenerator();

    // 标记一个由 JUnit 执行的测试场景。
    @Test
    // 验证追踪号满足 26 位 Crockford Base32 ULID 格式。
    void generatesCrockfordBase32Ulid() {
        // 计算first（String）：`generator.next()`。
        String first = generator.next();
        // 计算second（String）：`generator.next()`。
        String second = generator.next();

        // 开始校验实际结果 first).matches("[0-9A-HJKMNP-TV-Z]{26}")，后续链式断言给出期望。
        assertThat(first).matches("[0-9A-HJKMNP-TV-Z]{26}");
        // 开始校验实际结果 second).matches("[0-9A-HJKMNP-TV-Z]{26}")，后续链式断言给出期望。
        assertThat(second).matches("[0-9A-HJKMNP-TV-Z]{26}");
        // 开始校验实际结果 second).isNotEqualTo(first)，后续链式断言给出期望。
        assertThat(second).isNotEqualTo(first);
    }
}
