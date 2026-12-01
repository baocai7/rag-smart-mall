// 声明 com.example.smartmall.mcp 包，归属当前模块的共享类型或启动入口。
package com.example.smartmall.mcp;

// 静态引入 assertThat，供下方测试断言、请求构造或辅助调用直接使用。
import static org.assertj.core.api.Assertions.assertThat;
// 静态引入 assertThatThrownBy，供下方测试断言、请求构造或辅助调用直接使用。
import static org.assertj.core.api.Assertions.assertThatThrownBy;

// 引入 DeliveryEstimateService，用于项目内模块类型。
import com.example.smartmall.mcp.application.DeliveryEstimateService;
// 引入 DeliveryEstimate，用于项目内模块类型。
import com.example.smartmall.mcp.domain.DeliveryEstimate;
// 引入 DeliveryEstimateCommand，用于项目内模块类型。
import com.example.smartmall.mcp.domain.DeliveryEstimateCommand;
// 引入 DeliveryEstimateRepository，用于项目内模块类型。
import com.example.smartmall.mcp.domain.DeliveryEstimateRepository;
// 引入 ApiException，用于项目内模块类型。
import com.example.smartmall.shared.error.ApiException;
// 引入 ErrorCode，用于项目内模块类型。
import com.example.smartmall.shared.error.ErrorCode;
// 引入 Clock，用于时间表示与可替换时钟。
import java.time.Clock;
// 引入 Instant，用于时间表示与可替换时钟。
import java.time.Instant;
// 引入 ZoneOffset，用于时间表示与可替换时钟。
import java.time.ZoneOffset;
// 引入 Test，用于JUnit 测试生命周期。
import org.junit.jupiter.api.Test;

// 验证 DeliveryEstimateService 的实现、边界和失败处理；下方用例给出具体场景。
class DeliveryEstimateServiceTests {

    // 定义 NOW 常量，供当前实现统一引用；具体取值见初始化表达式。
    private static final Instant NOW = Instant.parse("2026-10-08T08:30:00Z");
    // 定义 CLOCK 常量，供当前实现统一引用；具体取值见初始化表达式。
    private static final Clock CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);

    // 标记一个由 JUnit 执行的测试场景。
    @Test
    // 验证有货 SKU 返回有边界的模拟配送窗口和计算时间戳。
    void availableSkuReturnsBoundedMockWindowAndTimestamp() {
        // 计算业务服务（DeliveryEstimateService）：`service((region,skuId)->region.equals("310000") && skuId == 88020001)`。
        DeliveryEstimateService service = service((region, skuId) -> region.equals("310000") && skuId == 88020001);

        // 创建结果（DeliveryEstimate），初始化参数见当前表达式。
        DeliveryEstimate result = service.estimate(new DeliveryEstimateCommand(" 310000 ", 88020001));

        // 开始校验实际结果 result.serviceable()).isTrue()，后续链式断言给出期望。
        assertThat(result.serviceable()).isTrue();
        // 开始校验实际结果 result.earliestDate()).hasToString("2026-10-09")，后续链式断言给出期望。
        assertThat(result.earliestDate()).hasToString("2026-10-09");
        // 开始校验实际结果 result.latestDate()).hasToString("2026-10-11")，后续链式断言给出期望。
        assertThat(result.latestDate()).hasToString("2026-10-11");
        // 开始校验实际结果 result.source()).isEqualTo("MOCK_LOGISTICS")，后续链式断言给出期望。
        assertThat(result.source()).isEqualTo("MOCK_LOGISTICS");
        // 开始校验实际结果 result.timestamp()).isEqualTo(NOW)，后续链式断言给出期望。
        assertThat(result.timestamp()).isEqualTo(NOW);
    }

    // 标记一个由 JUnit 执行的测试场景。
    @Test
    // 验证无货 SKU 不返回猜测的配送日期。
    void unavailableSkuReturnsNoDatesWithoutGuessing() {
        // 计算业务服务（DeliveryEstimateService）：`service((region,skuId)->false)`。
        DeliveryEstimateService service = service((region, skuId) -> false);

        // 创建结果（DeliveryEstimate），初始化参数见当前表达式。
        DeliveryEstimate result = service.estimate(new DeliveryEstimateCommand("310000", 88020003));

        // 开始校验实际结果 result.serviceable()).isFalse()，后续链式断言给出期望。
        assertThat(result.serviceable()).isFalse();
        // 开始校验实际结果 result.earliestDate()).isNull()，后续链式断言给出期望。
        assertThat(result.earliestDate()).isNull();
        // 开始校验实际结果 result.latestDate()).isNull()，后续链式断言给出期望。
        assertThat(result.latestDate()).isNull();
        // 开始校验实际结果 result.source()).isEqualTo("MOCK_LOGISTICS")，后续链式断言给出期望。
        assertThat(result.source()).isEqualTo("MOCK_LOGISTICS");
    }

    // 标记一个由 JUnit 执行的测试场景。
    @Test
    // 验证非法输入在读取数据库前被拒绝。
    void malformedInputIsRejectedBeforeRepositoryCall() {
        // 创建数据访问接口（DeliveryEstimateRepository），初始化参数见当前表达式。
        DeliveryEstimateRepository repository = (region, skuId) -> {
            // 抛出指定异常并终止当前流程，由调用方或统一异常处理器处理。
            throw new AssertionError("repository must not be called");
        };
        // 计算业务服务（DeliveryEstimateService）：`service(repository)`。
        DeliveryEstimateService service = service(repository);

        // 断言下方操作会抛出异常，再检查异常类型或业务错误码。
        assertThatThrownBy(() -> service.estimate(new DeliveryEstimateCommand("310000/../x", 1)))
                // 通过 `.isInstanceOfSatisfying(ApiException.class,` 配置或转换当前链中的结果。
                .isInstanceOfSatisfying(ApiException.class,
                        // 开始校验实际结果 exception.errorCode()).isEqualTo(ErrorCode.VALIDATION_FAILED))，后续链式断言给出期望。
                        exception -> assertThat(exception.errorCode()).isEqualTo(ErrorCode.VALIDATION_FAILED));
        // 断言下方操作会抛出异常，再检查异常类型或业务错误码。
        assertThatThrownBy(() -> service.estimate(new DeliveryEstimateCommand("310000", 0)))
                // 通过 `.isInstanceOfSatisfying(ApiException.class,` 配置或转换当前链中的结果。
                .isInstanceOfSatisfying(ApiException.class,
                        // 开始校验实际结果 exception.errorCode()).isEqualTo(ErrorCode.VALIDATION_FAILED))，后续链式断言给出期望。
                        exception -> assertThat(exception.errorCode()).isEqualTo(ErrorCode.VALIDATION_FAILED));
    }

    // 使用可控时钟及模拟仓库构造配送预估服务。
    private DeliveryEstimateService service(DeliveryEstimateRepository repository) {
        // 创建并返回 DeliveryEstimateService 结果，字段值由当前表达式给出。
        return new DeliveryEstimateService(repository, CLOCK);
    }
}
