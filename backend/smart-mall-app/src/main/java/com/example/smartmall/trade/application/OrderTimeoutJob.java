// 本文件属于交易模块的业务用例编排包。
package com.example.smartmall.trade.application;

// 引入 OrderLifecycleRepository，用于定义订单状态锁定与版本更新、超时扫描、库存预占释放和状态日志的数据访问契约。
import com.example.smartmall.trade.domain.OrderLifecycleRepository;
// 引入 OrderTimeoutProperties，用于绑定订单超时扫描开关保留时长和批量大小，并在构造时校验配置边界。
import com.example.smartmall.trade.infrastructure.OrderTimeoutProperties;
// 引入 OrderPaymentRetentionProvider，供本文件的业务数据访问或测试协作使用。
import com.example.smartmall.shared.model.OrderPaymentRetentionProvider;
// 使用 Clock 表示或计算业务时间。
import java.time.Clock;
// 使用 Instant 表示或计算业务时间。
import java.time.Instant;
// 使用 Logger 记录业务运行和异常日志。
import org.slf4j.Logger;
// 使用 LoggerFactory 记录业务运行和异常日志。
import org.slf4j.LoggerFactory;
// 引入 ConditionalOnProperty，供本文件的业务数据访问或测试协作使用。
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
// 引入 Scheduled，供本文件的业务数据访问或测试协作使用。
import org.springframework.scheduling.annotation.Scheduled;
// 引入 Component，供本文件的业务数据访问或测试协作使用。
import org.springframework.stereotype.Component;

// 将该任务组件注册到 Spring 容器。
@Component
// 仅在订单超时开关配置满足声明值时创建扫描任务。
@ConditionalOnProperty(
        // 准备prefix：固定文本“smart-mall.trade.order-timeout”。
        prefix = "smart-mall.trade.order-timeout",
        // 准备名称：固定文本“enabled”。
        name = "enabled",
        // 准备having原始文本：固定文本“true”。
        havingValue = "true")
// 按本批固定的保留策略扫描超时待支付订单并逐单取消，单笔失败不阻断后续处理。
public class OrderTimeoutJob {

    // 为当前类创建日志记录器，用于记录扫描结果或依赖异常。
    private static final Logger log = LoggerFactory.getLogger(OrderTimeoutJob.class);

    // 保存可注入的时间来源依赖或数据，供本类方法复用。
    private final Clock clock;
    // 保存本模块持久化访问接口依赖或数据，供本类方法复用。
    private final OrderLifecycleRepository repository;
    // 保存订单状态与库存释放服务依赖或数据，供本类方法复用。
    private final OrderLifecycleService lifecycleService;
    // 保存当前模块配置参数依赖或数据，供本类方法复用。
    private final OrderTimeoutProperties properties;
    // 保存当前发布的待支付订单保留策略依赖或数据，供本类方法复用。
    private final OrderPaymentRetentionProvider retention;

    // 通过构造参数准备本类所需依赖；字段保存供后续业务方法使用。
    public OrderTimeoutJob(
            // 声明可注入的时间来源。
            Clock clock,
            // 声明本模块持久化访问接口。
            OrderLifecycleRepository repository,
            // 声明订单状态与库存释放服务。
            OrderLifecycleService lifecycleService,
            // 声明当前模块配置参数。
            OrderTimeoutProperties properties,
            // 声明当前发布的待支付订单保留策略。
            OrderPaymentRetentionProvider retention) {
        // 保存构造注入的可注入的时间来源，供后续业务步骤复用。
        this.clock = clock;
        // 保存构造注入的本模块持久化访问接口，供后续业务步骤复用。
        this.repository = repository;
        // 保存构造注入的订单状态与库存释放服务，供后续业务步骤复用。
        this.lifecycleService = lifecycleService;
        // 保存构造注入的当前模块配置参数，供后续业务步骤复用。
        this.properties = properties;
        // 保存构造注入的当前发布的待支付订单保留策略，供后续业务步骤复用。
        this.retention = retention;
    }

    // 按配置的初始延迟和扫描间隔触发超时订单处理。
    @Scheduled(
            // 准备initialDelayString：固定文本“${smart-mall.trade.order-timeout.initial-delay-ms:60000}”。
            initialDelayString = "${smart-mall.trade.order-timeout.initial-delay-ms:60000}",
            // 准备fixedDelayString：固定文本“${smart-mall.trade.order-timeout.scan-interval-ms:60000}”。
            fixedDelayString = "${smart-mall.trade.order-timeout.scan-interval-ms:60000}")
    // 固定本批超时策略并逐个尝试取消超时未支付订单。
    public void cancelExpiredOrders() {
        // Capture once before selecting any orders; publication only affects the next scan.
        // 每批开始只读取一次已发布保留时长，固定本批所有订单共用的超时截止时间。
        Instant cutoff = clock.instant().minus(retention.current().duration());
        // 准备成功取消的订单数：0 这一固定数值。
        int cancelled = 0;
        // 准备处理失败的订单数：0 这一固定数值。
        int failed = 0;
        // 逐项处理按截止时间读取本批超时未支付订单编号所得结果，每次取出一个订单编号。
        for (Long orderId : repository.findExpiredPendingOrderIds(cutoff, properties.batchSize())) {
            // 在此范围处理可能抛错的依赖访问或业务事务，异常由后续分支统一转换或保留。
            try {
                // 当复验超时待支付订单并取消，释放对应库存预占所得结果时处理此分支。
                if (lifecycleService.expirePending(orderId, cutoff)) {
                    // 更新成功取消的订单数，记录本次已处理的结果或下一顺序号。
                    cancelled++;
                }
            // 捕获 RuntimeException exception，按该业务入口的失败语义处理。
            } catch (RuntimeException exception) {
                // 更新处理失败的订单数，记录本次已处理的结果或下一顺序号。
                failed++;
                // 记录本次业务结果或依赖失败的必要上下文，便于定位问题。
                log.error("order_timeout_cancel_failed orderId={} exceptionType={}",
                        // 按调用顺序传入编号的无符号文本，避免前端直接接收大整数、仅取异常类型名作为日志信息，避免输出底层敏感连接详情所得结果。
                        Long.toUnsignedString(orderId), exception.getClass().getSimpleName());
            }
        }
        // 当成功取消的订单数大于0 这一固定数值，或处理失败的订单数大于0 这一固定数值时处理此分支。
        if (cancelled > 0 || failed > 0) {
            // 记录本次业务结果或依赖失败的必要上下文，便于定位问题。
            log.info("order_timeout_scan_finished cancelled={} failed={} cutoff={}",
                    // 按调用顺序传入成功取消的订单数、处理失败的订单数、本批待支付订单的超时截止时间。
                    cancelled, failed, cutoff);
        }
    }
}
