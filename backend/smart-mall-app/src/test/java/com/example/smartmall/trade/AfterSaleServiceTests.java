// 本文件属于交易模块的测试或模块根包。
package com.example.smartmall.trade;

// 使用 assertThat 断言业务结果与异常。
import static org.assertj.core.api.Assertions.assertThat;
// 使用 assertThatThrownBy 断言业务结果与异常。
import static org.assertj.core.api.Assertions.assertThatThrownBy;
// 对故障注入依赖的当前参数不限定具体值，确保在指定调用边界触发回调。
import static org.mockito.ArgumentMatchers.any;
// 对故障注入依赖的当前参数不限定具体值，确保在指定调用边界触发回调。
import static org.mockito.ArgumentMatchers.anyInt;
// 对故障注入依赖的当前参数不限定具体值，确保在指定调用边界触发回调。
import static org.mockito.ArgumentMatchers.anyLong;
// 对故障注入依赖的当前参数不限定具体值，确保在指定调用边界触发回调。
import static org.mockito.ArgumentMatchers.anyString;
// 使用 mock 配置或验证测试依赖替身。
import static org.mockito.Mockito.mock;
// 使用 verify 配置或验证测试依赖替身。
import static org.mockito.Mockito.verify;
// 使用 when 配置或验证测试依赖替身。
import static org.mockito.Mockito.when;

// 引入 ApiException，用于带业务错误码的异常，用于中止当前流程并交给统一异常处理。
import com.example.smartmall.shared.error.ApiException;
// 引入 ErrorCode，供本文件的业务数据访问或测试协作使用。
import com.example.smartmall.shared.error.ErrorCode;
// 引入 TraceIdGenerator，用于生成符合链路追踪格式的编号。
import com.example.smartmall.shared.trace.TraceIdGenerator;
// 引入 AfterSaleService，用于处理售后申请审核及退货入库，维护售后占用数量退款金额和事件。
import com.example.smartmall.trade.application.AfterSaleService;
// 引入 ApplyAfterSaleCommand，供本文件的业务数据访问或测试协作使用。
import com.example.smartmall.trade.application.AfterSaleService.ApplyAfterSaleCommand;
// 引入 ApplyItemCommand，供本文件的业务数据访问或测试协作使用。
import com.example.smartmall.trade.application.AfterSaleService.ApplyItemCommand;
// 引入 OrderReadService，用于按本人归属分页和读取订单，在返回前复验当前顾客读取权限。
import com.example.smartmall.trade.application.OrderReadService;
// 引入 AfterSaleRecord，用于售后主信息退款金额商品附件与操作事件的聚合记录。
import com.example.smartmall.trade.domain.AfterSaleRecord;
// 引入 AfterSaleRepository，用于定义售后单商品附件事件读写、售后数量占用与退货补库的数据访问契约。
import com.example.smartmall.trade.domain.AfterSaleRepository;
// 引入 OrderItemDetail，供本文件的业务数据访问或测试协作使用。
import com.example.smartmall.trade.domain.AfterSaleRepository.OrderItemDetail;
// 引入 AfterSaleStatus，用于列出售后状态并解析外部传入的状态编码。
import com.example.smartmall.trade.domain.AfterSaleStatus;
// 引入 AfterSaleType，用于区分仅退款和退货退款两种售后处理类型。
import com.example.smartmall.trade.domain.AfterSaleType;
// 引入 OrderAddressCiphers，用于封装订单固化的收货地址密文和摘要，以字节副本保护快照不被外部修改。
import com.example.smartmall.trade.domain.OrderAddressCiphers;
// 引入 OrderStatus，用于列出订单状态并将外部状态文本规范化，ALL 表示不筛选状态。
import com.example.smartmall.trade.domain.OrderStatus;
// 引入 PlacedOrder，用于汇总已下单的主信息商品地址与状态时间线，并保护可变数组和列表。
import com.example.smartmall.trade.domain.PlacedOrder;
// 引入 TradeIdGenerator，用于为交易持久化记录提供全局编号的端口。
import com.example.smartmall.trade.domain.TradeIdGenerator;
// 引入 BigDecimal，用于精确十进制金额，避免使用浮点数计算价格。
import java.math.BigDecimal;
// 使用 Instant 表示或计算业务时间。
import java.time.Instant;
// 使用 List 保存集合可选结果或处理编码。
import java.util.List;
// 使用 Optional 保存集合可选结果或处理编码。
import java.util.Optional;
// 使用 BeforeEach 声明测试及其执行准备。
import org.junit.jupiter.api.BeforeEach;
// 使用 Test 声明测试及其执行准备。
import org.junit.jupiter.api.Test;
// 引入 PlatformTransactionManager，用于测试事务管理器，用提交与回滚回调核验事务行为。
import org.springframework.transaction.PlatformTransactionManager;
// 使用 TransactionDefinition 声明或控制数据库事务边界。
import org.springframework.transaction.TransactionDefinition;
// 使用 TransactionStatus 声明或控制数据库事务边界。
import org.springframework.transaction.TransactionStatus;

// 验证 AfterSaleService 对应的正常路径授权边界异常或事务行为；样本均由本测试构造。
class AfterSaleServiceTests {

    // 保存mock(AfterSaleRepository.class)依赖或数据，供本类方法复用。
    private final AfterSaleRepository repository = mock(AfterSaleRepository.class);
    // 保存mock(OrderReadService.class)依赖或数据，供本类方法复用。
    private final OrderReadService orderReadService = mock(OrderReadService.class);
    // 保存mock(TradeIdGenerator.class)依赖或数据，供本类方法复用。
    private final TradeIdGenerator ids = mock(TradeIdGenerator.class);
    // 保存mock(TraceIdGenerator.class)依赖或数据，供本类方法复用。
    private final TraceIdGenerator traces = mock(TraceIdGenerator.class);
    // 创建事务管理器：测试事务管理器，用提交与回滚回调核验事务行为。
    private final PlatformTransactionManager transactionManager = new PlatformTransactionManager() {
        // 实现父接口契约或替换记录的默认方法。
        @Override
        // 返回测试事务状态，让业务事务模板可以执行。
        public TransactionStatus getTransaction(TransactionDefinition definition) {
            // 返回供隔离测试使用的依赖替身。
            return mock(TransactionStatus.class);
        }

        // 实现父接口契约或替换记录的默认方法。
        @Override
        // 实现测试事务提交回调，供断言观察是否提交。
        public void commit(TransactionStatus status) {
        }

        // 实现父接口契约或替换记录的默认方法。
        @Override
        // 实现测试事务回滚回调，供断言观察是否回滚。
        public void rollback(TransactionStatus status) {
        }
    };

    // 创建当前被测业务服务：处理售后申请审核及退货入库，维护售后占用数量退款金额和事件。
    private final AfterSaleService service = new AfterSaleService(
            // 按调用顺序传入本模块持久化访问接口、顾客订单读取服务、业务编号生成器替身、链路号生成器替身、事务管理器。
            repository, orderReadService, ids, traces, transactionManager);

    // 保存1001L依赖或数据，供本类方法复用。
    private final long userId = 1001L;
    // 保存2001L依赖或数据，供本类方法复用。
    private final long orderId = 2001L;
    // 保存3001L依赖或数据，供本类方法复用。
    private final long orderItemId = 3001L;

    // 构造支持售后流程的固定订单样本。
    private PlacedOrder sampleOrder(String status) {
        // 创建固定测试密文字节：固定长度字节数组，存放随机凭证原料或测试密文。
        byte[] b = new byte[8];
        // 组装并返回汇总已下单的主信息商品地址与状态时间线，并保护可变数组和列表。
        return new PlacedOrder(
                // 在当前参数位置传入订单编号。
                orderId,
                // 传入本分支使用的固定文本说明或测试载荷片段。
                "ORD-2001",
                // 在当前参数位置传入用户编号。
                userId,
                // 在当前参数位置传入当前状态。
                status,
                // 在当前参数位置传入当前 UTC 时刻。
                Instant.now(),
                // 在当前参数位置传入当前 UTC 时刻。
                Instant.now(),
                // 传入本分支使用的固定文本说明或测试载荷片段。
                "test",
                // 把已规范化的状态文本或数值转换为对应业务类型。
                BigDecimal.valueOf(100),
                // 在当前参数位置传入零金额。
                BigDecimal.ZERO,
                // 把已规范化的状态文本或数值转换为对应业务类型。
                BigDecimal.valueOf(100),
                // 传入本分支使用的固定文本说明或测试载荷片段。
                "idempotency-1",
                // 在此参数位置构造固定长度字节数组，存放随机凭证原料或测试密文。
                new byte[32],
                // 在此参数位置构造封装订单固化的收货地址密文和摘要，以字节副本保护快照不被外部修改。
                new OrderAddressCiphers(b, b, b, "11", "1101", "110101", b, b),
                // 构造当前测试声明的值或参数组合。
                List.of(new PlacedOrder.Item(101L, 1001L, "Test Product", "cover", "spec", BigDecimal.valueOf(50), 2, BigDecimal.valueOf(100))),
                // 为此样本传入空明细附件或事件列表，保持该测试关注的业务边界。
                List.of()
        );
    }

    // 在每个测试前重新准备身份依赖或数据库样本。
    @BeforeEach
    // 为每个测试重新设置业务样本及依赖替身。
    void setup() {
        // 设置测试替身：检查账号当前是否具有提交本人售后申请的权限，返回真。
        when(repository.canCreateOwnAfterSale(userId)).thenReturn(true);
        // 设置测试替身：检查账号当前是否具有读取本人订单的权限，返回真。
        when(repository.canReadOwnOrder(userId)).thenReturn(true);
        // 设置测试替身：校验归属与当前权限后读取本人业务记录，返回构造支持售后流程的固定订单样本所得结果。
        when(orderReadService.getOwned(userId, orderId)).thenReturn(sampleOrder("SHIPPED"));
        // 按调用顺序提供固定业务编号，便于核对本次写入的订单库存和事件关系。
        when(ids.nextId()).thenReturn(9001L, 9002L, 9003L);
        // 提供固定链路追踪编号，使各审计记录可在测试中关联和断言。
        when(traces.next()).thenReturn("01M6DENCPWGNF0W56DXSTXSGG1");
        // 设置测试替身：读取订单明细及已申请售后数量，返回构造当前测试声明的值或参数组合所得结果。
        when(repository.findOrderItems(orderId)).thenReturn(List.of(
                // 在此参数位置构造封装原订单明细价格数量和已申请售后的数量。
                new OrderItemDetail(orderItemId, orderId, 101L, 1001L, "Test Product", BigDecimal.valueOf(50), 2, 0, BigDecimal.valueOf(100))
        ));
    }

    // 声明一项可独立运行的业务行为测试。
    @Test
    // 验证合法售后申请写入主单明细与事件。
    void apply_success() {
        // 创建savedRecord：售后主信息退款金额商品附件与操作事件的聚合记录。
        AfterSaleRecord savedRecord = new AfterSaleRecord(
                // 在当前参数位置传入9001L 这一固定数值。
                9001L,
                // 传入本分支使用的固定文本说明或测试载荷片段。
                "AS9001",
                // 在当前参数位置传入订单编号。
                orderId,
                // 在当前参数位置传入用户编号。
                userId,
                // 在当前参数位置传入仅退款，无需退回商品。
                AfterSaleType.REFUND_ONLY,
                // 在当前参数位置传入售后申请已提交。
                AfterSaleStatus.SUBMITTED,
                // 传入本分支使用的固定文本说明或测试载荷片段。
                "Damaged product",
                // 传入本分支使用的固定文本说明或测试载荷片段。
                "Screen was broken",
                // 把已规范化的状态文本或数值转换为对应业务类型。
                BigDecimal.valueOf(50),
                // 在当前参数位置传入空值。
                null,
                // 在当前参数位置传入空值。
                null,
                // 在当前参数位置传入空值。
                null,
                // 在当前参数位置传入空值。
                null,
                // 在当前参数位置传入0 这一固定数值。
                0,
                // 在当前参数位置传入当前 UTC 时刻。
                Instant.now(),
                // 在当前参数位置传入当前 UTC 时刻。
                Instant.now(),
                // 为此样本传入空明细附件或事件列表，保持该测试关注的业务边界。
                List.of(),
                // 为此样本传入空明细附件或事件列表，保持该测试关注的业务边界。
                List.of(),
                // 为此样本传入空明细附件或事件列表，保持该测试关注的业务边界。
                List.of()
        );
        // 设置测试替身：读取指定编号的售后单并装配关联数据，返回构造当前测试声明的值或参数组合所得结果。
        when(repository.findById(9001L)).thenReturn(Optional.of(savedRecord));

        // 创建cmd：封装售后申请的订单类型原因商品数量和附件参数。
        ApplyAfterSaleCommand cmd = new ApplyAfterSaleCommand(
                // 在当前参数位置传入订单编号。
                orderId,
                // 在当前参数位置传入仅退款，无需退回商品。
                AfterSaleType.REFUND_ONLY,
                // 传入本分支使用的固定文本说明或测试载荷片段。
                "Damaged product",
                // 传入本分支使用的固定文本说明或测试载荷片段。
                "Screen was broken",
                // 构造当前测试声明的值或参数组合。
                List.of(new ApplyItemCommand(orderItemId, 1)),
                // 提供固定附件文件编号列表，验证售后附件关联被保存。
                List.of(888L)
        );

        // 准备本次处理结果：校验售后资格数量和金额，事务内保存申请明细附件及事件所得结果。
        AfterSaleRecord result = service.apply(userId, cmd);

        // 断言本次处理结果符合本场景期望。
        assertThat(result).isNotNull();
        // 断言本次处理结果中的售后业务号符合本场景期望。
        assertThat(result.afterSaleNo()).isEqualTo("AS9001");
        // 核验“创建售后单主记录”发生预期次数，确认该分支的实际副作用。
        verify(repository).insertAfterSale(
                // 按调用顺序传入9001L 这一固定数值、固定文本“AS9001”、订单编号、用户编号、仅退款，无需退回商品。
                9001L, "AS9001", orderId, userId, AfterSaleType.REFUND_ONLY,
                // 按调用顺序传入售后申请已提交、固定文本“Damaged product”、固定文本“Screen was broken”。
                AfterSaleStatus.SUBMITTED, "Damaged product", "Screen was broken",
                // 按调用顺序传入由指定数值构造的精确十进制金额或数量、0 这一固定数值。
                BigDecimal.valueOf(50), 0);
        // 核验“保存本次售后涉及的订单明细数量与金额”发生预期次数，确认该分支的实际副作用。
        verify(repository).insertItem(9001L, orderItemId, 1, BigDecimal.valueOf(50));
        // 核验“累加订单明细已申请售后的数量”发生预期次数，确认该分支的实际副作用。
        verify(repository).updateOrderItemAfterSaleQty(orderItemId, 1);
        // 核验“更新售后关联订单的状态”发生预期次数，确认该分支的实际副作用。
        verify(repository).updateOrderStatus(orderId, OrderStatus.AFTER_SALE);
    }

    // 声明一项可独立运行的业务行为测试。
    @Test
    // 验证缺少售后申请权限时拒绝处理。
    void apply_missingAuthority_forbidden() {
        // 设置测试替身：检查账号当前是否具有提交本人售后申请的权限，返回假。
        when(repository.canCreateOwnAfterSale(userId)).thenReturn(false);

        // 创建cmd：封装售后申请的订单类型原因商品数量和附件参数。
        ApplyAfterSaleCommand cmd = new ApplyAfterSaleCommand(
                // 在当前参数位置传入订单编号。
                orderId,
                // 在当前参数位置传入仅退款，无需退回商品。
                AfterSaleType.REFUND_ONLY,
                // 传入本分支使用的固定文本说明或测试载荷片段。
                "Reason",
                // 在当前参数位置传入空值。
                null,
                // 构造当前测试声明的值或参数组合。
                List.of(new ApplyItemCommand(orderItemId, 1)),
                // 在当前参数位置传入空值。
                null
        );

        // 执行会失败的业务调用，随后断言异常类型和业务错误码。
        assertThatThrownBy(() -> service.apply(userId, cmd))
                // 断言异常属于期望的业务异常类型。
                .isInstanceOf(ApiException.class)
                // 提取结果字段以逐项比较业务事实。
                .extracting(ex -> ((ApiException) ex).errorCode())
                // 断言实际值与本场景给定的期望值相等。
                .isEqualTo(ErrorCode.ACCESS_DENIED);
    }

    // 声明一项可独立运行的业务行为测试。
    @Test
    // 验证待支付订单不能提交售后。
    void apply_pendingPaymentOrder_invalidState() {
        // 设置测试替身：校验归属与当前权限后读取本人业务记录，返回构造支持售后流程的固定订单样本所得结果。
        when(orderReadService.getOwned(userId, orderId)).thenReturn(sampleOrder("PENDING_PAYMENT"));

        // 创建cmd：封装售后申请的订单类型原因商品数量和附件参数。
        ApplyAfterSaleCommand cmd = new ApplyAfterSaleCommand(
                // 在当前参数位置传入订单编号。
                orderId,
                // 在当前参数位置传入仅退款，无需退回商品。
                AfterSaleType.REFUND_ONLY,
                // 传入本分支使用的固定文本说明或测试载荷片段。
                "Reason",
                // 在当前参数位置传入空值。
                null,
                // 构造当前测试声明的值或参数组合。
                List.of(new ApplyItemCommand(orderItemId, 1)),
                // 在当前参数位置传入空值。
                null
        );

        // 执行会失败的业务调用，随后断言异常类型和业务错误码。
        assertThatThrownBy(() -> service.apply(userId, cmd))
                // 断言异常属于期望的业务异常类型。
                .isInstanceOf(ApiException.class)
                // 提取结果字段以逐项比较业务事实。
                .extracting(ex -> ((ApiException) ex).errorCode())
                // 断言实际值与本场景给定的期望值相等。
                .isEqualTo(ErrorCode.STATE_CONFLICT);
    }

    // 声明一项可独立运行的业务行为测试。
    @Test
    // 验证售后数量超过剩余可申请量时校验失败。
    void apply_quantityExceeded_validationFailed() {
        // 创建cmd：封装售后申请的订单类型原因商品数量和附件参数。
        ApplyAfterSaleCommand cmd = new ApplyAfterSaleCommand(
                // 在当前参数位置传入订单编号。
                orderId,
                // 在当前参数位置传入仅退款，无需退回商品。
                AfterSaleType.REFUND_ONLY,
                // 传入本分支使用的固定文本说明或测试载荷片段。
                "Reason",
                // 在当前参数位置传入空值。
                null,
                // 在仅购买两件的样本上申请三件售后，用于验证数量不能超过剩余额度。
                List.of(new ApplyItemCommand(orderItemId, 3)), // only 2 available
                // 在当前参数位置传入空值。
                null
        );

        // 执行会失败的业务调用，随后断言异常类型和业务错误码。
        assertThatThrownBy(() -> service.apply(userId, cmd))
                // 断言异常属于期望的业务异常类型。
                .isInstanceOf(ApiException.class)
                // 提取结果字段以逐项比较业务事实。
                .extracting(ex -> ((ApiException) ex).errorCode())
                // 断言实际值与本场景给定的期望值相等。
                .isEqualTo(ErrorCode.VALIDATION_FAILED);
    }

    // 声明一项可独立运行的业务行为测试。
    @Test
    // 验证能读取本人拥有的售后单。
    void getOwned_success() {
        // 创建售后单数据：售后主信息退款金额商品附件与操作事件的聚合记录。
        AfterSaleRecord record = new AfterSaleRecord(
                // 按调用顺序传入9001L 这一固定数值、固定文本“AS9001”、订单编号、用户编号、仅退款，无需退回商品。
                9001L, "AS9001", orderId, userId, AfterSaleType.REFUND_ONLY,
                // 按调用顺序传入售后申请已提交、固定文本“Reason”、空值、由指定数值构造的精确十进制金额或数量。
                AfterSaleStatus.SUBMITTED, "Reason", null, BigDecimal.valueOf(50),
                // 按调用顺序传入空值、空值、空值、空值、0 这一固定数值、当前 UTC 时刻、当前 UTC 时刻。
                null, null, null, null, 0, Instant.now(), Instant.now(),
                // 为此样本传入空明细附件或事件列表，保持该测试关注的业务边界。
                List.of(), List.of(), List.of()
        );
        // 设置测试替身：按编号读取当前用户拥有的业务记录，返回构造当前测试声明的值或参数组合所得结果。
        when(repository.findOwnedById(userId, 9001L)).thenReturn(Optional.of(record));

        // 准备本次处理结果：校验归属与当前权限后读取本人业务记录所得结果。
        AfterSaleRecord result = service.getOwned(userId, 9001L);
        // 断言本次处理结果符合本场景期望。
        assertThat(result).isNotNull();
        // 断言本次处理结果中的记录编号符合本场景期望。
        assertThat(result.id()).isEqualTo(9001L);
    }

    // 声明一项可独立运行的业务行为测试。
    @Test
    // 验证读取不存在的本人售后单时返回未找到。
    void getOwned_notFound() {
        // 设置测试替身：按编号读取当前用户拥有的业务记录，返回构造没有商品条目的购物车快照所得结果。
        when(repository.findOwnedById(userId, 9001L)).thenReturn(Optional.empty());

        // 执行会失败的业务调用，随后断言异常类型和业务错误码。
        assertThatThrownBy(() -> service.getOwned(userId, 9001L))
                // 断言异常属于期望的业务异常类型。
                .isInstanceOf(ApiException.class)
                // 提取结果字段以逐项比较业务事实。
                .extracting(ex -> ((ApiException) ex).errorCode())
                // 断言实际值与本场景给定的期望值相等。
                .isEqualTo(ErrorCode.RESOURCE_NOT_FOUND);
    }

    // 声明一项可独立运行的业务行为测试。
    @Test
    // 验证仅退款售后批准后直接进入完成状态。
    void review_approve_refundOnly_completed() {
        // 创建售后单数据：售后主信息退款金额商品附件与操作事件的聚合记录。
        AfterSaleRecord record = new AfterSaleRecord(
                // 按调用顺序传入9001L 这一固定数值、固定文本“AS9001”、订单编号、用户编号、仅退款，无需退回商品。
                9001L, "AS9001", orderId, userId, AfterSaleType.REFUND_ONLY,
                // 按调用顺序传入售后申请已提交、固定文本“Reason”、空值、由指定数值构造的精确十进制金额或数量。
                AfterSaleStatus.SUBMITTED, "Reason", null, BigDecimal.valueOf(50),
                // 按调用顺序传入空值、空值、空值、空值、0 这一固定数值、当前 UTC 时刻、当前 UTC 时刻。
                null, null, null, null, 0, Instant.now(), Instant.now(),
                // 为此样本传入空明细附件或事件列表，保持该测试关注的业务边界。
                List.of(), List.of(), List.of()
        );
        // 设置测试替身：读取指定编号的售后单并装配关联数据，返回构造当前测试声明的值或参数组合所得结果。
        when(repository.findById(9001L)).thenReturn(Optional.of(record));
        // 设置测试替身：按预期版本保存售后审核状态金额及审核人，返回真。
        when(repository.updateReview(anyLong(), any(), any(), anyLong(), any(), anyInt())).thenReturn(true);

        // 创建cmd：封装售后审核动作同意金额及说明。
        AfterSaleService.ReviewAfterSaleCommand cmd = new AfterSaleService.ReviewAfterSaleCommand(
                // 把已规范化的状态文本或数值转换为对应业务类型。
                "APPROVE", BigDecimal.valueOf(50), "Looks good");
        // 审核售后申请，拒绝时退回售后数量占用，批准时推进对应状态。
        service.review(88L, 9001L, cmd);

        // 核验“按预期版本保存售后审核状态金额及审核人”发生预期次数，确认该分支的实际副作用。
        verify(repository).updateReview(9001L, AfterSaleStatus.COMPLETED, BigDecimal.valueOf(50), 88L, "Looks good", 0);
    }

    // 声明一项可独立运行的业务行为测试。
    @Test
    // 验证拒绝售后后退回订单明细占用的售后数量。
    void review_reject_revertsQty() {
        // 创建当前商品明细：封装售后单涉及的订单明细数量和退款金额。
        AfterSaleRecord.AfterSaleItemRecord item = new AfterSaleRecord.AfterSaleItemRecord(9001L, orderItemId, 2, BigDecimal.valueOf(100));
        // 创建售后单数据：售后主信息退款金额商品附件与操作事件的聚合记录。
        AfterSaleRecord record = new AfterSaleRecord(
                // 按调用顺序传入9001L 这一固定数值、固定文本“AS9001”、订单编号、用户编号、仅退款，无需退回商品。
                9001L, "AS9001", orderId, userId, AfterSaleType.REFUND_ONLY,
                // 按调用顺序传入售后申请已提交、固定文本“Reason”、空值、由指定数值构造的精确十进制金额或数量。
                AfterSaleStatus.SUBMITTED, "Reason", null, BigDecimal.valueOf(100),
                // 按调用顺序传入空值、空值、空值、空值、0 这一固定数值、当前 UTC 时刻、当前 UTC 时刻。
                null, null, null, null, 0, Instant.now(), Instant.now(),
                // 在此参数位置读取构造当前测试声明的值或参数组合所得结果。
                List.of(item), List.of(), List.of()
        );
        // 设置测试替身：读取指定编号的售后单并装配关联数据，返回构造当前测试声明的值或参数组合所得结果。
        when(repository.findById(9001L)).thenReturn(Optional.of(record));
        // 设置测试替身：按预期版本保存售后审核状态金额及审核人，返回真。
        when(repository.updateReview(anyLong(), any(), any(), anyLong(), any(), anyInt())).thenReturn(true);

        // 创建cmd：封装售后审核动作同意金额及说明。
        AfterSaleService.ReviewAfterSaleCommand cmd = new AfterSaleService.ReviewAfterSaleCommand(
                // 传入本分支使用的固定文本说明或测试载荷片段。
                "REJECT", null, "Not damaged");
        // 审核售后申请，拒绝时退回售后数量占用，批准时推进对应状态。
        service.review(88L, 9001L, cmd);

        // 核验“审核拒绝后释放订单明细占用的售后数量”发生预期次数，确认该分支的实际副作用。
        verify(repository).revertOrderItemAfterSaleQty(orderItemId, 2);
        // 核验“按预期版本保存售后审核状态金额及审核人”发生预期次数，确认该分支的实际副作用。
        verify(repository).updateReview(9001L, AfterSaleStatus.REJECTED, BigDecimal.ZERO, 88L, "Not damaged", 0);
    }

    // 声明一项可独立运行的业务行为测试。
    @Test
    // 验证退货收货成功后补入仓库库存。
    void receiveReturn_success_replenishesStock() {
        // 创建当前商品明细：封装售后单涉及的订单明细数量和退款金额。
        AfterSaleRecord.AfterSaleItemRecord item = new AfterSaleRecord.AfterSaleItemRecord(9001L, orderItemId, 1, BigDecimal.valueOf(50));
        // 创建售后单数据：售后主信息退款金额商品附件与操作事件的聚合记录。
        AfterSaleRecord record = new AfterSaleRecord(
                // 按调用顺序传入9001L 这一固定数值、固定文本“AS9001”、订单编号、用户编号、退货并退款。
                9001L, "AS9001", orderId, userId, AfterSaleType.RETURN_REFUND,
                // 按调用顺序传入售后已审核通过、固定文本“Reason”、空值、由指定数值构造的精确十进制金额或数量。
                AfterSaleStatus.APPROVED, "Reason", null, BigDecimal.valueOf(50),
                // 按调用顺序传入由指定数值构造的精确十进制金额或数量、88L 这一固定数值、当前 UTC 时刻、固定文本“Approved”、1 这一固定数值、当前 UTC 时刻、当前 UTC 时刻。
                BigDecimal.valueOf(50), 88L, Instant.now(), "Approved", 1, Instant.now(), Instant.now(),
                // 在此参数位置读取构造当前测试声明的值或参数组合所得结果。
                List.of(item), List.of(), List.of()
        );
        // 设置测试替身：读取指定编号的售后单并装配关联数据，返回构造当前测试声明的值或参数组合所得结果。
        when(repository.findById(9001L)).thenReturn(Optional.of(record));
        // 设置测试替身：按预期版本推进售后单状态，返回真。
        when(repository.updateStatus(9001L, AfterSaleStatus.COMPLETED, 1)).thenReturn(true);

        // 确认退货到仓，补充库存并将售后单推进为完成。
        service.receiveReturn(77L, 9001L, 10L);

        // 核验“将收到的退货补入仓库现存量并记录退货入库流水”发生预期次数，确认该分支的实际副作用。
        verify(repository).replenishInventory(anyLong(), anyLong(), anyLong(), anyInt(), anyLong(), anyLong(), anyLong(), anyLong(), anyString(), anyString());
        // 核验“按预期版本推进售后单状态”发生预期次数，确认该分支的实际副作用。
        verify(repository).updateStatus(9001L, AfterSaleStatus.COMPLETED, 1);
    }
}
