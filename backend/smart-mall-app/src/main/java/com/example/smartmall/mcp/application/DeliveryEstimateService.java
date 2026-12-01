// 声明 com.example.smartmall.mcp.application 包，归属应用服务层，组织业务流程。
package com.example.smartmall.mcp.application;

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
// 引入 LocalDate，用于时间表示与可替换时钟。
import java.time.LocalDate;
// 引入 Objects，用于集合、空值包装或通用工具。
import java.util.Objects;
// 引入 Pattern，用于集合、空值包装或通用工具。
import java.util.regex.Pattern;
// 引入 Autowired，用于Spring 框架组件与集成接口。
import org.springframework.beans.factory.annotation.Autowired;
// 引入 Service，用于Spring 框架组件与集成接口。
import org.springframework.stereotype.Service;

// 将当前业务服务注册为 Spring 组件。
@Service
// 根据地区和可售 SKU 库存返回模拟配送窗口；有货时为当前日期后 1 至 3 天，非真实物流承诺。
public class DeliveryEstimateService {

    // 定义 REGION_CODE 常量，供当前实现统一引用；具体取值见初始化表达式。
    private static final Pattern REGION_CODE = Pattern.compile("[A-Za-z0-9_-]{1,16}");
    // 定义 SOURCE 常量，供当前实现统一引用；具体取值见初始化表达式。
    private static final String SOURCE = "MOCK_LOGISTICS";

    // 保存数据访问接口（DeliveryEstimateRepository）；由构造器或依赖注入提供。
    private final DeliveryEstimateRepository repository;
    // 保存时钟（Clock）；由构造器或依赖注入提供。
    private final Clock clock;

    // 指定 Spring 使用此构造器注入依赖。
    @Autowired
    // 构造当前对象，保存传入依赖或字段；具体空值检查和默认值处理见方法体。
    public DeliveryEstimateService(DeliveryEstimateRepository repository) {
        // 通过 `this(repository, Clock.systemUTC())` 完成当前依赖调用或数据转换。
        this(repository, Clock.systemUTC());
    }

    // 构造当前对象，保存传入依赖或字段；具体空值检查和默认值处理见方法体。
    public DeliveryEstimateService(DeliveryEstimateRepository repository, Clock clock) {
        // 检查依赖或参数不是 null，避免后续调用出现空指针。
        this.repository = Objects.requireNonNull(repository);
        // 检查依赖或参数不是 null，避免后续调用出现空指针。
        this.clock = Objects.requireNonNull(clock);
    }

    // 校验地区及 SKU，查询本地区可售库存；有货返回当前日期后 1 至 3 天的模拟窗口，无货不猜测日期。
    public DeliveryEstimate estimate(DeliveryEstimateCommand command) {
        // 计算地区编码（String）：`normalizeRegion(command == null ? null : command.regionCode())`。
        String regionCode = normalizeRegion(command == null ? null : command.regionCode());
        // 计算SKU标识（long）：`command == null ? 0 : command.skuId()`。
        long skuId = command == null ? 0 : command.skuId();
        // 检查 `skuId <= 0`；条件满足时拒绝当前输入或状态。
        if (skuId <= 0) {
            // 抛出指定异常并终止当前流程，由调用方或统一异常处理器处理。
            throw validation("skuId must be a positive integer.");
        }

        // 通过配置时钟取得时间戳，保持测试时间可控。
        Instant timestamp = clock.instant();
        // 根据 `!repository.hasAvailableSkuInRegion(regionCode, skuId)` 决定是否执行此分支。
        if (!repository.hasAvailableSkuInRegion(regionCode, skuId)) {
            // 创建并返回 DeliveryEstimate 结果，字段值由当前表达式给出。
            return new DeliveryEstimate(false, null, null, SOURCE, timestamp);
        }
        // 计算today（LocalDate）：`timestamp.atZone(clock.getZone()).toLocalDate()`。
        LocalDate today = timestamp.atZone(clock.getZone()).toLocalDate();
        // 创建并返回 DeliveryEstimate 结果，字段值由当前表达式给出。
        return new DeliveryEstimate(true, today.plusDays(1), today.plusDays(3), SOURCE, timestamp);
    }

    // 校验地区编码非空且由 1 至 16 个字母、数字、下划线或连字符组成。
    private String normalizeRegion(String value) {
        // 检查 值未提供；条件满足时拒绝当前输入或状态。
        if (value == null) {
            // 抛出指定异常并终止当前流程，由调用方或统一异常处理器处理。
            throw validation("regionCode is required.");
        }
        // 计算规范化值（String）：`value.trim()`。
        String normalized = value.trim();
        // 检查 `!REGION_CODE.matcher(normalized).matches()`；条件满足时拒绝当前输入或状态。
        if (!REGION_CODE.matcher(normalized).matches()) {
            // 抛出指定异常并终止当前流程，由调用方或统一异常处理器处理。
            throw validation("regionCode must contain 1-16 letters, digits, '_' or '-'.");
        }
        // 返回 规范化值，作为当前方法的处理结果。
        return normalized;
    }

    // 生成参数校验失败的统一业务异常。
    private ApiException validation(String message) {
        // 创建并返回 ApiException 结果，字段值由当前表达式给出。
        return new ApiException(ErrorCode.VALIDATION_FAILED, message);
    }
}
