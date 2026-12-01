// 本文件属于交易模块的测试或模块根包。
package com.example.smartmall.trade;

// 使用 assertThat 断言业务结果与异常。
import static org.assertj.core.api.Assertions.assertThat;
// 使用 assertThatThrownBy 断言业务结果与异常。
import static org.assertj.core.api.Assertions.assertThatThrownBy;
// 对故障注入依赖的当前参数不限定具体值，确保在指定调用边界触发回调。
import static org.mockito.ArgumentMatchers.any;
// 对故障注入依赖的当前参数不限定具体值，确保在指定调用边界触发回调。
import static org.mockito.ArgumentMatchers.anyLong;
// 使用 eq 配置或验证测试依赖替身。
import static org.mockito.ArgumentMatchers.eq;
// 使用 doAnswer 配置或验证测试依赖替身。
import static org.mockito.Mockito.doAnswer;
// 使用 mock 配置或验证测试依赖替身。
import static org.mockito.Mockito.mock;
// 使用 never 配置或验证测试依赖替身。
import static org.mockito.Mockito.never;
// 使用 times 配置或验证测试依赖替身。
import static org.mockito.Mockito.times;
// 使用 verify 配置或验证测试依赖替身。
import static org.mockito.Mockito.verify;
// 使用 verifyNoInteractions 配置或验证测试依赖替身。
import static org.mockito.Mockito.verifyNoInteractions;
// 使用 when 配置或验证测试依赖替身。
import static org.mockito.Mockito.when;

// 引入 ApiException，用于带业务错误码的异常，用于中止当前流程并交给统一异常处理。
import com.example.smartmall.shared.error.ApiException;
// 引入 ErrorCode，供本文件的业务数据访问或测试协作使用。
import com.example.smartmall.shared.error.ErrorCode;
// 引入 CurrentPrincipal，用于测试登录用户编号角色和声明权限。
import com.example.smartmall.shared.security.CurrentPrincipal;
// 引入 CurrentPrincipalProvider，用于提供当前线程登录主体的接口。
import com.example.smartmall.shared.security.CurrentPrincipalProvider;
// 引入 TraceIdGenerator，用于生成符合链路追踪格式的编号。
import com.example.smartmall.shared.trace.TraceIdGenerator;
// 引入 CheckoutPreviewService，用于从勾选购物车生成有时效的结算快照，供下单复验金额商品和地址版本。
import com.example.smartmall.trade.application.CheckoutPreviewService;
// 引入 OrderCreateService，用于用请求摘要和数据库唯一约束实现幂等下单，在事务内保存订单并分仓预占库存。
import com.example.smartmall.trade.application.OrderCreateService;
// 引入 CheckoutAddressRevision，用于封装结算地址版本与密文，供下单发现预览后发生的地址变化。
import com.example.smartmall.trade.domain.CheckoutAddressRevision;
// 引入 CheckoutPreviewSnapshot，用于保存预览时用户地址版本商品价格数量金额及有效期，作为后续下单的比对依据。
import com.example.smartmall.trade.domain.CheckoutPreviewSnapshot;
// 引入 CheckoutPreviewStore，用于结算预览快照的限时保存查找与失效端口。
import com.example.smartmall.trade.domain.CheckoutPreviewStore;
// 引入 OrderAddressCiphers，用于封装订单固化的收货地址密文和摘要，以字节副本保护快照不被外部修改。
import com.example.smartmall.trade.domain.OrderAddressCiphers;
// 引入 OrderRepository，用于定义本人订单读写、下单地址商品复验、库存预占及订单事务消息的数据访问契约。
import com.example.smartmall.trade.domain.OrderRepository;
// 引入 InventoryRow，供本文件的业务数据访问或测试协作使用。
import com.example.smartmall.trade.domain.OrderRepository.InventoryRow;
// 引入 SkuSellableFacts，供本文件的业务数据访问或测试协作使用。
import com.example.smartmall.trade.domain.OrderRepository.SkuSellableFacts;
// 引入 PlacedOrder，用于汇总已下单的主信息商品地址与状态时间线，并保护可变数组和列表。
import com.example.smartmall.trade.domain.PlacedOrder;
// 引入 TradeIdGenerator，用于为交易持久化记录提供全局编号的端口。
import com.example.smartmall.trade.domain.TradeIdGenerator;
// 引入 ObjectMapper，用于将快照事件或测试载荷转换为 JSON 的工具。
import com.fasterxml.jackson.databind.ObjectMapper;
// 引入 BigDecimal，用于精确十进制金额，避免使用浮点数计算价格。
import java.math.BigDecimal;
// 使用 Instant 表示或计算业务时间。
import java.time.Instant;
// 使用 List 保存集合可选结果或处理编码。
import java.util.List;
// 使用 Optional 保存集合可选结果或处理编码。
import java.util.Optional;
// 使用 Set 保存集合可选结果或处理编码。
import java.util.Set;
// 引入 AtomicBoolean，用于在测试回调之间共享可见的布尔状态，模拟写入前后的权限变化。
import java.util.concurrent.atomic.AtomicBoolean;
// 引入 AtomicLong，用于在测试回调之间共享可见的用户编号，模拟处理中切换身份。
import java.util.concurrent.atomic.AtomicLong;
// 使用 BeforeEach 声明测试及其执行准备。
import org.junit.jupiter.api.BeforeEach;
// 使用 Test 声明测试及其执行准备。
import org.junit.jupiter.api.Test;
// 使用 QueryTimeoutException 识别数据库故障或唯一键竞争。
import org.springframework.dao.QueryTimeoutException;
// 使用 StringRedisTemplate 存储预览快照或协调下单锁。
import org.springframework.data.redis.core.StringRedisTemplate;
// 使用 ValueOperations 存储预览快照或协调下单锁。
import org.springframework.data.redis.core.ValueOperations;
// 引入 PlatformTransactionManager，用于测试事务管理器，用提交与回滚回调核验事务行为。
import org.springframework.transaction.PlatformTransactionManager;
// 使用 TransactionStatus 声明或控制数据库事务边界。
import org.springframework.transaction.TransactionStatus;

// 验证 OrderCreateAuthorityService 对应的正常路径授权边界异常或事务行为；样本均由本测试构造。
class OrderCreateAuthorityServiceTests {
    // 为结算预览服务替身创建 Mockito 替身，隔离真实依赖并可核验调用。
    final CheckoutPreviewService preview = mock(CheckoutPreviewService.class);
    // 为结算预览存储替身创建 Mockito 替身，隔离真实依赖并可核验调用。
    final CheckoutPreviewStore store = mock(CheckoutPreviewStore.class);
    // 为订单访问或状态流转依赖替身创建 Mockito 替身，隔离真实依赖并可核验调用。
    final OrderRepository orders = mock(OrderRepository.class);
    // 为业务编号生成器替身创建 Mockito 替身，隔离真实依赖并可核验调用。
    final TradeIdGenerator ids = mock(TradeIdGenerator.class);
    // 为链路号生成器替身创建 Mockito 替身，隔离真实依赖并可核验调用。
    final TraceIdGenerator traces = mock(TraceIdGenerator.class);
    // 抑制此处已明确的泛型或编译器警告。
    @SuppressWarnings("unchecked")
    // 为Redis 字符串值操作替身创建 Mockito 替身，隔离真实依赖并可核验调用。
    final ValueOperations<String, String> ops = mock(ValueOperations.class);
    // 为 Redis 操作创建测试替身，使本测试可控制下单锁行为。
    final StringRedisTemplate redis = mock(StringRedisTemplate.class);
    // 为事务管理器替身创建 Mockito 替身，隔离真实依赖并可核验调用。
    final PlatformTransactionManager transactions = mock(PlatformTransactionManager.class);
    // 为当前状态创建 Mockito 替身，隔离真实依赖并可核验调用。
    final TransactionStatus status = mock(TransactionStatus.class);
    // 为当前登录主体提供器创建 Mockito 替身，隔离真实依赖并可核验调用。
    final CurrentPrincipalProvider principals = mock(CurrentPrincipalProvider.class);
    // 创建当前被测业务服务：用请求摘要和数据库唯一约束实现幂等下单，在事务内保存订单并分仓预占库存。
    final OrderCreateService service = new OrderCreateService(
            // 按调用顺序传入结算预览服务替身、结算预览存储替身、订单访问或状态流转依赖替身、业务编号生成器替身、链路号生成器替身、Redis 操作替身、将快照事件或测试载荷转换为 JSON 的工具、事务管理器替身、当前登录主体提供器。
            preview, store, orders, ids, traces, redis, new ObjectMapper(), transactions, principals);
    // 准备地址版本测试时间：按 ISO-8601 文本解析的固定 UTC 时刻。
    final Instant addressAt = Instant.parse("2026-11-02T05:00:00Z");
    // 创建收货地址数据：封装结算地址版本与密文，供下单发现预览后发生的地址变化。
    final CheckoutAddressRevision address = new CheckoutAddressRevision(
            // 按调用顺序传入11 这一固定数值、地址版本测试时间、指定内容或长度的固定字节数组、指定内容或长度的固定字节数组、指定内容或长度的固定字节数组。
            11, addressAt, new byte[] {1}, new byte[] {2}, new byte[] {3},
            // 传入本分支使用的固定文本说明或测试载荷片段。
            "110000", "110100", "110105", new byte[] {4});
    // 创建结算预览快照：保存预览时用户地址版本商品价格数量金额及有效期，作为后续下单的比对依据。
    final CheckoutPreviewSnapshot snapshot = new CheckoutPreviewSnapshot(
            // 按调用顺序传入7 这一固定数值、11 这一固定数值、地址版本测试时间。
            7, 11, addressAt,
            // 构造当前测试声明的值或参数组合。
            List.of(new CheckoutPreviewSnapshot.Item(21, 31, 1, new BigDecimal("89.90"))),
            // 在此参数位置构造精确十进制金额，避免使用浮点数计算价格。
            new BigDecimal("89.90"), BigDecimal.ZERO, new BigDecimal("89.90"),
            // 按调用顺序传入按 ISO-8601 文本解析的固定 UTC 时刻、按 ISO-8601 文本解析的固定 UTC 时刻。
            Instant.parse("2026-11-02T06:00:00Z"), Instant.parse("2026-11-02T07:00:00Z"));
    // 创建规格当前可售事实：封装下单复验需要的商品规格价格库存与可售事实。
    final SkuSellableFacts facts = new SkuSellableFacts(
            // 按调用顺序传入21 这一固定数值、31 这一固定数值、固定文本“PNO”、固定文本“SKU”、固定文本“Title”、固定文本“{}”、固定文本“img”、空值。
            21, 31, "PNO", "SKU", "Title", "{}", "img", null,
            // 在此参数位置构造精确十进制金额，避免使用浮点数计算价格。
            new BigDecimal("89.90"), true, true, 10);
    // 创建当前数据库记录：封装按仓库锁定后的库存现存预占和可用数量。
    final InventoryRow row = new InventoryRow(41, 51, 31, 10, 0, 10);
    // 创建已创建订单的测试样本：汇总已下单的主信息商品地址与状态时间线，并保护可变数组和列表。
    final PlacedOrder placed = new PlacedOrder(
            // 按调用顺序传入100 这一固定数值、固定文本“O100”、7 这一固定数值、等待用户支付。
            100, "O100", 7, "PENDING_PAYMENT",
            // 按调用顺序传入按 ISO-8601 文本解析的固定 UTC 时刻、按 ISO-8601 文本解析的固定 UTC 时刻。
            Instant.parse("2026-11-02T06:00:00Z"), Instant.parse("2026-11-02T06:00:00Z"),
            // 按调用顺序传入空值、按指定十进制文本构造的精确金额、零金额、按指定十进制文本构造的精确金额。
            null, new BigDecimal("89.90"), BigDecimal.ZERO, new BigDecimal("89.90"),
            // 传入本分支使用的固定文本说明或测试载荷片段。
            "idem-1", new byte[32],
            // 在此参数位置构造封装订单固化的收货地址密文和摘要，以字节副本保护快照不被外部修改。
            new OrderAddressCiphers(
                    // 在此参数位置构造固定长度字节数组，存放随机凭证原料或测试密文。
                    new byte[] {1}, new byte[] {2}, new byte[] {3},
                    // 传入本分支使用的固定文本说明或测试载荷片段。
                    "110000", "110100", "110105", new byte[] {4}, new byte[32]),
            // 为此样本传入空明细附件或事件列表，保持该测试关注的业务边界。
            List.of(), List.of());

    // 为当前测试准备登录主体、数据库权限和基础业务返回值。
    @BeforeEach void actor() {
        // 设置当前登录主体替身，为本场景返回声明的用户身份或空身份。
        when(principals.current()).thenReturn(Optional.of(new CurrentPrincipal(
                // 按调用顺序传入7 这一固定数值、构造当前测试声明的值或参数组合所得结果、构造当前测试声明的值或参数组合所得结果。
                7, Set.of("CUSTOMER"), Set.of("order:create"))));
        // 设置测试替身：检查账号当前是否具有顾客下单权限，返回真。
        when(orders.canCreateOwnOrder(7)).thenReturn(true);
        // 设置测试替身：按用户与幂等键查找已创建订单。
        when(orders.findByUserAndIdempotencyKey(eq(7L), any()))
                // 为上方模拟调用设置正常返回值或多次调用的顺序返回值。
                .thenReturn(Optional.empty(), Optional.empty(), Optional.of(placed));
        // 设置测试替身：锁定有效用户记录，协调同一用户的购物车和下单写入，返回真。
        when(orders.lockActiveUser(7)).thenReturn(true);
        // 设置测试替身：锁定本人收货地址并读取其版本及密文快照，返回构造当前测试声明的值或参数组合所得结果。
        when(orders.lockOwnedAddress(7, 11)).thenReturn(Optional.of(address));
        // 设置测试替身：校验预览凭证存在属于当前用户且尚未到期，返回结算预览快照。
        when(preview.requireValid(7, "tok")).thenReturn(snapshot);
        // 设置测试替身：批量读取规格商品价格可售状态与可用库存，返回构造当前测试声明的值或参数组合所得结果。
        when(orders.findSkuSellableFacts(any())).thenReturn(List.of(facts));
        // 设置测试替身：按规格和仓库顺序锁定可分配的库存记录，返回构造当前测试声明的值或参数组合所得结果。
        when(orders.lockInventoryRows(any())).thenReturn(List.of(row));
        // 按调用顺序提供固定业务编号，便于核对本次写入的订单库存和事件关系。
        when(ids.nextId()).thenReturn(100L, 101L, 102L, 103L, 104L, 105L);
        // 提供固定链路追踪编号，使各审计记录可在测试中关联和断言。
        when(traces.next()).thenReturn("01M6DENCPWGNF0W56DXSTXSGG1");
        // 把 Redis 字符串访问绑定到测试替身，避免实际连接 Redis。
        when(redis.opsForValue()).thenReturn(ops);
        // 模拟下单 Redis 锁取得成功，让测试继续核验事务和权限边界。
        when(ops.setIfAbsent(any(), any(), any())).thenReturn(true);
        // 让事务管理器返回可观察的测试事务状态，业务服务仍通过原有事务模板执行。
        when(transactions.getTransaction(any())).thenReturn(status);
    }

    // 验证没有登录主体时返回未认证错误且不执行写入。
    @Test void missingPrincipalIsUnauthorizedBeforeWrite() {
        // 设置当前登录主体替身，为本场景返回声明的用户身份或空身份。
        when(principals.current()).thenReturn(Optional.empty());
        // 运行本场景并断言UNAUTHORIZED 业务错误码。
        expect(() -> create(), ErrorCode.UNAUTHORIZED);
        // 核验“按用户与幂等键查找已创建订单”从未发生，确认该分支的实际副作用。
        verify(orders, never()).findByUserAndIdempotencyKey(anyLong(), any());
        // 核验“检查账号当前是否具有顾客下单权限”从未发生，确认该分支的实际副作用。
        verify(orders, never()).canCreateOwnOrder(anyLong());
        // 核验“写入待支付订单主记录及幂等请求摘要”从未发生，确认该分支的实际副作用。
        verify(orders, never()).insertOrder(any());
        // 断言这些依赖完全未被调用，保证拒绝路径不读取或修改业务数据。
        verifyNoInteractions(preview, store);
    }

    // 验证伪造订单权限不能替代数据库当前授权。
    @Test void forgedOrderGrantCannotReplaceFreshDatabaseGrant() {
        // 设置测试替身：检查账号当前是否具有顾客下单权限，返回假。
        when(orders.canCreateOwnOrder(7)).thenReturn(false);
        // 运行本场景并断言ACCESS_DENIED 业务错误码。
        expect(() -> create(), ErrorCode.ACCESS_DENIED);
        // 核验“按用户与幂等键查找已创建订单”从未发生，确认该分支的实际副作用。
        verify(orders, never()).findByUserAndIdempotencyKey(anyLong(), any());
        // 核验“写入待支付订单主记录及幂等请求摘要”从未发生，确认该分支的实际副作用。
        verify(orders, never()).insertOrder(any());
        // 断言这些依赖完全未被调用，保证拒绝路径不读取或修改业务数据。
        verifyNoInteractions(preview, store);
    }

    // 验证传入用户与当前身份不符时拒绝访问且不执行写入。
    @Test void actorMismatchIsDeniedBeforeWrite() {
        // 运行本场景并断言ACCESS_DENIED 业务错误码。
        expect(() -> service.create(8, "idem-1", "tok", 11, null), ErrorCode.ACCESS_DENIED);
        // 核验“按用户与幂等键查找已创建订单”从未发生，确认该分支的实际副作用。
        verify(orders, never()).findByUserAndIdempotencyKey(anyLong(), any());
        // 核验“写入待支付订单主记录及幂等请求摘要”从未发生，确认该分支的实际副作用。
        verify(orders, never()).insertOrder(any());
        // 断言这些依赖完全未被调用，保证拒绝路径不读取或修改业务数据。
        verifyNoInteractions(preview, store);
    }

    // 验证当前授权仍有效时创建记录成功。
    @Test void stillGrantedCreateSucceeds() {
        // 断言结果的幂等重放标记符合本场景预期，区分首次写入和原结果复用。
        assertThat(service.create(7, "idem-1", "tok", 11, null).replayed()).isFalse();
        // 核验“检查账号当前是否具有顾客下单权限”发生预期次数，确认该分支的实际副作用。
        verify(orders, times(3)).canCreateOwnOrder(7);
        // 核验“写入待支付订单主记录及幂等请求摘要”发生预期次数，确认该分支的实际副作用。
        verify(orders).insertOrder(any());
        // 核验“按规格和仓库顺序锁定可分配的库存记录”发生预期次数，确认该分支的实际副作用。
        verify(orders).lockInventoryRows(any());
        // 核验“按凭证删除已消费的结算预览快照”发生预期次数，确认该分支的实际副作用。
        verify(store).delete("tok");
    }

    // 验证写入业务记录后实时授权撤销时拒绝操作。
    @Test void insertThenCurrentGrantRevocationIsDenied() {
        // 创建依赖调用后是否发生状态变化的测试标记：在测试回调之间共享可见的布尔状态，模拟写入前后的权限变化。
        var after = new AtomicBoolean();
        // 设置测试替身：检查账号当前是否具有顾客下单权限。
        when(orders.canCreateOwnOrder(7)).thenAnswer(invocation -> !after.get());
        // 通过测试回调在指定依赖调用发生时改变授权身份或计数，模拟业务处理中发生变化。
        doAnswer(invocation -> {
            // 更新测试中跨调用可见的状态，以模拟身份权限或故障发生变化。
            after.set(true);
            // 该输入或查询没有可返回的有效值，返回空值。
            return null;
        // 设置测试依赖的返回结果或抛错行为。
        }).when(orders).insertOrder(any());
        // 运行本场景并断言ACCESS_DENIED 业务错误码。
        expect(() -> create(), ErrorCode.ACCESS_DENIED);
        // 核验“写入待支付订单主记录及幂等请求摘要”发生预期次数，确认该分支的实际副作用。
        verify(orders).insertOrder(any());
        // 核验“按规格和仓库顺序锁定可分配的库存记录”从未发生，确认该分支的实际副作用。
        verify(orders, never()).lockInventoryRows(any());
        // 断言这些依赖完全未被调用，保证拒绝路径不读取或修改业务数据。
        verifyNoInteractions(store);
    }

    // 验证写入业务记录后登录身份变化时拒绝操作。
    @Test void insertThenIdentityChangeIsDenied() {
        // 创建记录编号：在测试回调之间共享可见的用户编号，模拟处理中切换身份。
        var id = new AtomicLong(7);
        // 设置当前登录主体替身，为本场景返回声明的用户身份或空身份。
        when(principals.current()).thenAnswer(invocation -> Optional.of(new CurrentPrincipal(
                // 按调用顺序传入测试任务结果或当前键对应的业务值、构造当前测试声明的值或参数组合所得结果、构造当前测试声明的值或参数组合所得结果。
                id.get(), Set.of("CUSTOMER"), Set.of("order:create"))));
        // 设置测试替身：检查账号当前是否具有顾客下单权限，返回真。
        when(orders.canCreateOwnOrder(anyLong())).thenReturn(true);
        // 通过测试回调在指定依赖调用发生时改变授权身份或计数，模拟业务处理中发生变化。
        doAnswer(invocation -> {
            // 更新测试中跨调用可见的状态，以模拟身份权限或故障发生变化。
            id.set(8);
            // 该输入或查询没有可返回的有效值，返回空值。
            return null;
        // 设置测试依赖的返回结果或抛错行为。
        }).when(orders).insertOrder(any());
        // 运行本场景并断言ACCESS_DENIED 业务错误码。
        expect(() -> create(), ErrorCode.ACCESS_DENIED);
        // 核验“写入待支付订单主记录及幂等请求摘要”发生预期次数，确认该分支的实际副作用。
        verify(orders).insertOrder(any());
        // 核验“按规格和仓库顺序锁定可分配的库存记录”从未发生，确认该分支的实际副作用。
        verify(orders, never()).lockInventoryRows(any());
    }

    // 验证用户不存在后撤权时优先返回拒绝访问。
    @Test void missingUserThenRevocationIsDeniedNotNotFound() {
        // 设置测试替身：锁定有效用户记录，协调同一用户的购物车和下单写入，返回假。
        when(orders.lockActiveUser(7)).thenReturn(false);
        // 设置测试替身：检查账号当前是否具有顾客下单权限，返回按声明顺序提供的真、真、假。
        when(orders.canCreateOwnOrder(7)).thenReturn(true, true, false);
        // 运行本场景并断言ACCESS_DENIED 业务错误码。
        expect(() -> create(), ErrorCode.ACCESS_DENIED);
        // 核验“写入待支付订单主记录及幂等请求摘要”从未发生，确认该分支的实际副作用。
        verify(orders, never()).insertOrder(any());
    }

    // 验证地址不存在后撤权时优先返回拒绝访问。
    @Test void missingAddressThenRevocationIsDeniedNotNotFound() {
        // 设置测试替身：锁定本人收货地址并读取其版本及密文快照，返回构造没有商品条目的购物车快照所得结果。
        when(orders.lockOwnedAddress(7, 11)).thenReturn(Optional.empty());
        // 设置测试替身：检查账号当前是否具有顾客下单权限，返回按声明顺序提供的真、真、假。
        when(orders.canCreateOwnOrder(7)).thenReturn(true, true, false);
        // 运行本场景并断言ACCESS_DENIED 业务错误码。
        expect(() -> create(), ErrorCode.ACCESS_DENIED);
        // 核验“写入待支付订单主记录及幂等请求摘要”从未发生，确认该分支的实际副作用。
        verify(orders, never()).insertOrder(any());
    }

    // 验证当前授权仍有效时地址缺失则返回未找到。
    @Test void stillGrantedMissingAddressIsNotFound() {
        // 设置测试替身：锁定本人收货地址并读取其版本及密文快照，返回构造没有商品条目的购物车快照所得结果。
        when(orders.lockOwnedAddress(7, 11)).thenReturn(Optional.empty());
        // 运行本场景并断言RESOURCE_NOT_FOUND 业务错误码。
        expect(() -> create(), ErrorCode.RESOURCE_NOT_FOUND);
        // 核验“写入待支付订单主记录及幂等请求摘要”从未发生，确认该分支的实际副作用。
        verify(orders, never()).insertOrder(any());
    }

    // 验证鉴权数据库失败时返回依赖不可用。
    @Test void authorizationDatabaseFailureIsUnavailable() {
        // 设置测试替身：检查账号当前是否具有顾客下单权限，模拟依赖抛出异常。
        when(orders.canCreateOwnOrder(7)).thenThrow(new QueryTimeoutException("synthetic"));
        // 运行本场景并断言DEPENDENCY_UNAVAILABLE 业务错误码。
        expect(() -> create(), ErrorCode.DEPENDENCY_UNAVAILABLE);
        // 核验“写入待支付订单主记录及幂等请求摘要”从未发生，确认该分支的实际副作用。
        verify(orders, never()).insertOrder(any());
        // 断言这些依赖完全未被调用，保证拒绝路径不读取或修改业务数据。
        verifyNoInteractions(preview, store);
    }

    // 验证创建业务记录。
    void create() {
        // 在当前参数位置传入验证创建业务记录所得结果。
        service.create(7, "idem-1", "tok", 11, null);
    }

    // 执行传入操作并断言抛出的业务错误码。
    void expect(Runnable action, ErrorCode code) {
        // 执行会失败的业务调用，随后断言异常类型和业务错误码。
        assertThatThrownBy(action::run).isInstanceOf(ApiException.class)
                // 进一步断言异常或结果中的业务属性。
                .satisfies(thrown -> assertThat(((ApiException) thrown).errorCode()).isEqualTo(code));
    }
}
