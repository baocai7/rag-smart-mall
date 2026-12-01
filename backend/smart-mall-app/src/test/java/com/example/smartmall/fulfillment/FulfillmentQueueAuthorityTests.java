// 本文件属于履约模块的测试或模块根包。
package com.example.smartmall.fulfillment;

// 使用 assertThat 断言业务结果与异常。
import static org.assertj.core.api.Assertions.assertThat;
// 使用 assertThatThrownBy 断言业务结果与异常。
import static org.assertj.core.api.Assertions.assertThatThrownBy;
// 使用 * 配置或验证测试依赖替身。
import static org.mockito.Mockito.*;

// 引入 UserAddressService，供本文件的业务数据访问或测试协作使用。
import com.example.smartmall.auth.application.UserAddressService;
// 引入 FulfillmentManagementAuthorization，用于为普通履约和模拟物流入口分别读取数据库授权与仓库范围，拒绝处理中身份或范围变化。
import com.example.smartmall.fulfillment.application.FulfillmentManagementAuthorization;
// 引入 FulfillmentQueueCriteria，用于封装接口原始履约筛选文本，交给应用服务解析。
import com.example.smartmall.fulfillment.application.FulfillmentQueueCriteria;
// 引入 FulfillmentQueueService，用于查询授权仓库尚待履约的订单分组，解密并脱敏收件信息后返回分页视图。
import com.example.smartmall.fulfillment.application.FulfillmentQueueService;
// 引入 FulfillmentOrderGroup，用于封装队列中的订单仓库分组及剩余预占商品和收件密文。
import com.example.smartmall.fulfillment.domain.FulfillmentOrderGroup;
// 引入 FulfillmentQueuePage，用于封装按仓库范围筛选的待履约分组分页结果。
import com.example.smartmall.fulfillment.domain.FulfillmentQueuePage;
// 引入 FulfillmentQueueQuery，用于封装解析完成的履约队列仓库状态支付时间和分页条件。
import com.example.smartmall.fulfillment.domain.FulfillmentQueueQuery;
// 引入 FulfillmentQueueRepository，用于定义授权仓库待履约分组与商品明细的分页查询的数据访问契约。
import com.example.smartmall.fulfillment.domain.FulfillmentQueueRepository;
// 引入 WarehouseAccessScope，用于表示当前数据库判定的用户编号和是否可访问所有仓库，普通账号仍按仓库分配过滤。
import com.example.smartmall.fulfillment.domain.WarehouseAccessScope;
// 引入 ApiException，用于带业务错误码的异常，用于中止当前流程并交给统一异常处理。
import com.example.smartmall.shared.error.ApiException;
// 引入 ErrorCode，供本文件的业务数据访问或测试协作使用。
import com.example.smartmall.shared.error.ErrorCode;
// 使用 Instant 表示或计算业务时间。
import java.time.Instant;
// 使用 List 保存集合可选结果或处理编码。
import java.util.List;
// 使用 Stream 保存集合可选结果或处理编码。
import java.util.stream.Stream;
// 使用 BeforeEach 声明测试及其执行准备。
import org.junit.jupiter.api.BeforeEach;
// 使用 Test 声明测试及其执行准备。
import org.junit.jupiter.api.Test;
// 使用 ParameterizedTest 声明测试及其执行准备。
import org.junit.jupiter.params.ParameterizedTest;
// 使用 Arguments 声明测试及其执行准备。
import org.junit.jupiter.params.provider.Arguments;
// 使用 MethodSource 声明测试及其执行准备。
import org.junit.jupiter.params.provider.MethodSource;
// 使用 ArgumentCaptor 配置或验证测试依赖替身。
import org.mockito.ArgumentCaptor;
// 引入 DataAccessResourceFailureException，用于数据库资源访问失败异常，验证依赖故障处理。
import org.springframework.dao.DataAccessResourceFailureException;
// 使用 Isolation 声明或控制数据库事务边界。
import org.springframework.transaction.annotation.Isolation;
// 使用 Transactional 声明或控制数据库事务边界。
import org.springframework.transaction.annotation.Transactional;

// 验证 FulfillmentQueueAuthority 对应的正常路径授权边界异常或事务行为；样本均由本测试构造。
class FulfillmentQueueAuthorityTests {
    // 创建SCOPE：表示当前数据库判定的用户编号和是否可访问所有仓库，普通账号仍按仓库分配过滤。
    private static final WarehouseAccessScope SCOPE = new WarehouseAccessScope(958001, false);
    // 准备支付成功等待仓库处理：按 ISO-8601 文本解析的固定 UTC 时刻。
    private static final Instant PAID = Instant.parse("2026-10-28T01:00:00Z");
    // 准备CREATED：比固定支付时间更早的订单创建时间。
    private static final Instant CREATED = PAID.minusSeconds(60);
    // 创建DEFAULTS：封装接口原始履约筛选文本，交给应用服务解析。
    private static final FulfillmentQueueCriteria DEFAULTS = new FulfillmentQueueCriteria(null, null, null, null, null, null);
    // 创建固定脱敏收件地址样本：已解密或脱敏的收件人电话与地址展示字段。
    private static final UserAddressService.OwnedAddressPlaintext MASKED = new UserAddressService.OwnedAddressPlaintext(
            // 传入本分支使用的固定文本说明或测试载荷片段。
            "Synthetic ***", "138****0000", "11", "1101", "110101", "Masked ***");
    // 保存mock(FulfillmentQueueRepository.class)依赖或数据，供本类方法复用。
    private final FulfillmentQueueRepository repository = mock(FulfillmentQueueRepository.class);
    // 保存mock(UserAddressService.class)依赖或数据，供本类方法复用。
    private final UserAddressService addresses = mock(UserAddressService.class);
    // 保存mock(FulfillmentManagementAuthorization.class)依赖或数据，供本类方法复用。
    private final FulfillmentManagementAuthorization authorization = mock(FulfillmentManagementAuthorization.class);
    // 保存authorization)依赖或数据，供本类方法复用。
    private final FulfillmentQueueService service = new FulfillmentQueueService(repository, addresses, authorization);

    // 在每个测试前重新准备身份依赖或数据库样本。
    @BeforeEach
    // 准备入口授权与最终复验均通过的仓库范围。
    void admit() {
        // 设置测试替身：读取当前数据库授权，取得可访问的仓库范围，返回SCOPE。
        when(authorization.requireCurrentScope()).thenReturn(SCOPE);
        // 设置测试替身：重新读取当前身份和权限，阻止权限撤销后返回先前结果，返回SCOPE。
        when(authorization.recheck(SCOPE)).thenReturn(SCOPE);
        // 设置测试替身：按授权仓库筛选仍有待履约预占的订单分组，返回构造当前测试声明的值或参数组合所得结果。
        when(repository.findQueue(eq(SCOPE), any())).thenReturn(new FulfillmentQueuePage(List.of(group()), 42, 2, 10));
        // 设置测试替身：解密地址快照并对收件人电话和地址做脱敏展示，返回固定脱敏收件地址样本。
        when(addresses.revealMaskedAddressSnapshot(any(), any(), any(), any(), any(), any())).thenReturn(MASKED);
    }

    // 声明一项可独立运行的业务行为测试。
    @Test
    // 验证队列保留筛选分页并正确映射脱敏收件信息。
    void preservesQueryFiltersPageAndMaskedRowMapping() {
        // 创建接口传入的查询条件：封装接口原始履约筛选文本，交给应用服务解析。
        var criteria = new FulfillmentQueueCriteria(" 958020 ", " picking ",
                // 传入本分支使用的固定文本说明或测试载荷片段。
                "2026-10-28T00:00:00Z", "2026-10-28T02:00:00Z", "2", "10");
        // 准备本次处理结果：经实时仓库授权查询并脱敏映射后的履约队列分页。
        var result = service.list(criteria);
        // 核验“按授权仓库筛选仍有待履约预占的订单分组”发生预期次数，确认该分支的实际副作用。
        verify(repository).findQueue(SCOPE, new FulfillmentQueueQuery(958020L, "PICKING",
                // 按调用顺序传入按 ISO-8601 文本解析的固定 UTC 时刻、按 ISO-8601 文本解析的固定 UTC 时刻、2 这一固定数值、10 这一固定数值。
                Instant.parse(criteria.paidFrom()), Instant.parse(criteria.paidTo()), 2, 10));
        // 断言本次处理结果中的符合筛选条件的总数符合本场景期望。
        assertThat(result.total()).isEqualTo(42);
        // 断言本次处理结果中的请求页码符合本场景期望。
        assertThat(result.page()).isEqualTo(2);
        // 断言本次处理结果中的每页条数符合本场景期望。
        assertThat(result.size()).isEqualTo(10);
        // 断言本次处理结果中的商品明细集合符合本场景期望。
        assertThat(result.items()).hasSize(1);
        // 准备当前数据库记录：查询结果的第一条匹配记录。
        var row = result.items().getFirst();
        // 断言当前数据库记录中的订单编号符合本场景期望。
        assertThat(row.orderId()).isEqualTo(958010);
        // 断言当前数据库记录中的订单业务号符合本场景期望。
        assertThat(row.orderNo()).isEqualTo("SYNTHETIC-958010");
        // 断言当前数据库记录中的当前状态符合本场景期望。
        assertThat(row.status()).isEqualTo("PICKING");
        // 断言当前数据库记录中的支付成功时间符合本场景期望。
        assertThat(row.paidAt()).isEqualTo(PAID);
        // 断言当前数据库记录中的记录创建时间符合本场景期望。
        assertThat(row.createdAt()).isEqualTo(CREATED);
        // 断言当前数据库记录中的数据版本号符合本场景期望。
        assertThat(row.version()).isEqualTo(8);
        // 断言当前数据库记录中的记录编号符合本场景期望。
        assertThat(row.warehouse().id()).isEqualTo(958020);
        // 断言当前数据库记录中的收货人显示值符合本场景期望。
        assertThat(row.recipient().receiver()).isEqualTo(MASKED.receiver());
        // 断言当前数据库记录中的联系电话显示值符合本场景期望。
        assertThat(row.recipient().phone()).isEqualTo(MASKED.phone());
        // 断言当前数据库记录中的详细地址显示值符合本场景期望。
        assertThat(row.recipient().detail()).isEqualTo(MASKED.detail());
        // 断言当前数据库记录中的规格商品编号符合本场景期望。
        assertThat(row.lines().getFirst().skuId()).isEqualTo(958012);
        // 断言当前数据库记录中的原订购数量符合本场景期望。
        assertThat(row.lines().getFirst().orderedQuantity()).isEqualTo(3);
        // 断言当前数据库记录中的尚未发出的预占数量符合本场景期望。
        assertThat(row.lines().getFirst().remainingQuantity()).isEqualTo(2);
        // 准备订单地址密文快照：指定业务对象类型的参数捕获器。
        var ciphers = ArgumentCaptor.forClass(byte[].class);
        // 核验“解密地址快照并对收件人电话和地址做脱敏展示”发生预期次数，确认该分支的实际副作用。
        verify(addresses).revealMaskedAddressSnapshot(ciphers.capture(), ciphers.capture(), ciphers.capture(),
                // 按调用顺序传入必须与当前样本值精确相等的测试参数匹配条件、必须与当前样本值精确相等的测试参数匹配条件、必须与当前样本值精确相等的测试参数匹配条件。
                eq("11"), eq("1101"), eq("110101"));
        // 断言测试任务结果或当前键对应的业务值符合本场景期望。
        assertThat(ciphers.getAllValues().get(0)).isEqualTo(new byte[] {1, 2});
        // 断言测试任务结果或当前键对应的业务值符合本场景期望。
        assertThat(ciphers.getAllValues().get(1)).isEqualTo(new byte[] {3, 4});
        // 断言测试任务结果或当前键对应的业务值符合本场景期望。
        assertThat(ciphers.getAllValues().get(2)).isEqualTo(new byte[] {5, 6});
    }

    // 声明一项可独立运行的业务行为测试。
    @Test
    // 验证把数据库判定的范围传给仓储且缓存管理员不能扩大访问。
    void forwardsScopedDatabaseDecisionWithoutCachedAdministratorExpansion() {
        // 在当前参数位置传入经实时仓库授权查询并脱敏映射后的履约队列分页。
        service.list(DEFAULTS);
        // 核验“按授权仓库筛选仍有待履约预占的订单分组”发生预期次数，确认该分支的实际副作用。
        verify(repository).findQueue(eq(SCOPE), any());
        // 核验“按授权仓库筛选仍有待履约预占的订单分组”从未发生，确认该分支的实际副作用。
        verify(repository, never()).findQueue(eq(new WarehouseAccessScope(SCOPE.userId(), true)), any());
        // 核验“重新读取当前身份和权限，阻止权限撤销后返回先前结果”发生预期次数，确认该分支的实际副作用。
        verify(authorization).recheck(SCOPE);
    }

    // 声明一项可独立运行的业务行为测试。
    @Test
    // 验证数据库当前管理员可使用全仓范围。
    void currentDatabaseAdministratorCanUseGlobalWarehouseScope() {
        // 创建administrator：表示当前数据库判定的用户编号和是否可访问所有仓库，普通账号仍按仓库分配过滤。
        var administrator = new WarehouseAccessScope(SCOPE.userId(), true);
        // 设置测试替身：读取当前数据库授权，取得可访问的仓库范围，返回administrator。
        when(authorization.requireCurrentScope()).thenReturn(administrator);
        // 设置测试替身：重新读取当前身份和权限，阻止权限撤销后返回先前结果，返回administrator。
        when(authorization.recheck(administrator)).thenReturn(administrator);
        // 设置测试替身：按授权仓库筛选仍有待履约预占的订单分组，返回构造当前测试声明的值或参数组合所得结果。
        when(repository.findQueue(eq(administrator), any())).thenReturn(new FulfillmentQueuePage(List.of(), 0, 1, 20));
        // 断言经实时仓库授权查询并脱敏映射后的履约队列分页符合本场景期望。
        assertThat(service.list(DEFAULTS).items()).isEmpty();
        // 核验“按授权仓库筛选仍有待履约预占的订单分组”发生预期次数，确认该分支的实际副作用。
        verify(repository).findQueue(eq(administrator), any());
        // 核验“重新读取当前身份和权限，阻止权限撤销后返回先前结果”发生预期次数，确认该分支的实际副作用。
        verify(authorization).recheck(administrator);
        // 断言这些依赖完全未被调用，保证拒绝路径不读取或修改业务数据。
        verifyNoInteractions(addresses);
    }

    // 声明一项可独立运行的业务行为测试。
    @Test
    // 验证缺省状态和 ALL 状态筛选保持兼容。
    void defaultAndAllStatusParametersRemainCompatible() {
        // 在当前参数位置传入经实时仓库授权查询并脱敏映射后的履约队列分页。
        service.list(DEFAULTS);
        // 核验“按授权仓库筛选仍有待履约预占的订单分组”发生预期次数，确认该分支的实际副作用。
        verify(repository).findQueue(SCOPE, new FulfillmentQueueQuery(null, null, null, null, 1, 20));
        // 清空测试替身先前的调用记录以便核验当前场景。
        clearInvocations(repository);
        // 在当前参数位置传入经实时仓库授权查询并脱敏映射后的履约队列分页。
        service.list(new FulfillmentQueueCriteria(" ", " all ", " ", " ", " ", " "));
        // 核验“按授权仓库筛选仍有待履约预占的订单分组”发生预期次数，确认该分支的实际副作用。
        verify(repository).findQueue(SCOPE, new FulfillmentQueueQuery(null, null, null, null, 1, 20));
    }

    // 声明一项可独立运行的业务行为测试。
    @Test
    // 验证每页最大条数及相等时间边界仍被接受。
    void maximumPageSizeAndEqualTimeBoundsRemainAccepted() {
        // 在当前参数位置传入该业务时刻或字段按接口格式序列化后的文本。
        service.list(new FulfillmentQueueCriteria("958020", "paid", PAID.toString(), PAID.toString(), "10000", "100"));
        // 核验“按授权仓库筛选仍有待履约预占的订单分组”发生预期次数，确认该分支的实际副作用。
        verify(repository).findQueue(SCOPE, new FulfillmentQueueQuery(958020L, "PAID", PAID, PAID, 10000, 100));
    }

    // 声明一项可独立运行的业务行为测试。
    @Test
    // 验证入口拒绝时不查询仓储或解密地址。
    void entryDenialDoesNotReadRepositoryOrRevealAddresses() {
        // 设置测试替身：读取当前数据库授权，取得可访问的仓库范围，模拟依赖抛出异常。
        when(authorization.requireCurrentScope()).thenThrow(denied());
        // 运行本场景并断言ACCESS_DENIED 业务错误码。
        assertCode(() -> service.list(DEFAULTS), ErrorCode.ACCESS_DENIED);
        // 断言这些依赖完全未被调用，保证拒绝路径不读取或修改业务数据。
        verifyNoInteractions(repository, addresses);
    }

    // 声明一项可独立运行的业务行为测试。
    @Test
    // 验证鉴权依赖不可用时不查询或解密地址。
    void entryDependencyUnavailableDoesNotReadOrRevealAddresses() {
        // 设置测试替身：读取当前数据库授权，取得可访问的仓库范围，模拟依赖抛出异常。
        when(authorization.requireCurrentScope()).thenThrow(
                // 在此参数位置构造带业务错误码的异常，用于中止当前流程并交给统一异常处理。
                new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE, "Fulfillment authorization unavailable."));
        // 运行本场景并断言DEPENDENCY_UNAVAILABLE 业务错误码。
        assertCode(() -> service.list(DEFAULTS), ErrorCode.DEPENDENCY_UNAVAILABLE);
        // 断言这些依赖完全未被调用，保证拒绝路径不读取或修改业务数据。
        verifyNoInteractions(repository, addresses);
    }

    // 声明一项可独立运行的业务行为测试。
    @Test
    // 验证查询后已提交撤权阻止返回已映射数据。
    void revocationCommittedAfterQueryPreventsReturningMappedRows() {
        // 设置测试替身：按授权仓库筛选仍有待履约预占的订单分组。
        when(repository.findQueue(eq(SCOPE), any())).thenAnswer(invocation -> {
            // 设置测试替身：重新读取当前身份和权限，阻止权限撤销后返回先前结果，模拟依赖抛出异常。
            when(authorization.recheck(SCOPE)).thenThrow(denied());
            // 组装并返回按仓库范围筛选的待履约分组分页结果。
            return new FulfillmentQueuePage(List.of(group()), 1, 1, 20);
        });
        // 运行本场景并断言ACCESS_DENIED 业务错误码。
        assertCode(() -> service.list(DEFAULTS), ErrorCode.ACCESS_DENIED);
        // 核验“重新读取当前身份和权限，阻止权限撤销后返回先前结果”发生预期次数，确认该分支的实际副作用。
        verify(authorization).recheck(SCOPE);
        // A direct unit invocation proves no view is returned, not SQL or TCP behavior.
    }

    // 声明一项可独立运行的业务行为测试。
    @Test
    // 验证地址脱敏后撤权仍阻止结果返回。
    void revocationAfterMaskMappingStillPreventsAnyResultReturn() {
        // 设置测试替身：解密地址快照并对收件人电话和地址做脱敏展示。
        when(addresses.revealMaskedAddressSnapshot(any(), any(), any(), any(), any(), any()))
                // 为上方模拟调用设置动态响应，用于模拟处理中身份或权限变化。
                .thenAnswer(invocation -> {
                    // 设置测试替身：重新读取当前身份和权限，阻止权限撤销后返回先前结果，模拟依赖抛出异常。
                    when(authorization.recheck(SCOPE)).thenThrow(denied());
                    // 返回固定脱敏收件地址样本。
                    return MASKED;
                });
        // 运行本场景并断言ACCESS_DENIED 业务错误码。
        assertCode(() -> service.list(DEFAULTS), ErrorCode.ACCESS_DENIED);
        // 准备sequence：创建调用顺序核验器，断言授权读写与最终复验的先后边界所得结果。
        var sequence = inOrder(authorization, repository, addresses);
        // 核验依赖调用及次数符合本场景预期。
        sequence.verify(authorization).requireCurrentScope();
        // 核验依赖调用及次数符合本场景预期。
        sequence.verify(repository).findQueue(eq(SCOPE), any());
        // 核验依赖调用及次数符合本场景预期。
        sequence.verify(addresses).revealMaskedAddressSnapshot(any(), any(), any(), any(), any(), any());
        // 核验依赖调用及次数符合本场景预期。
        sequence.verify(authorization).recheck(SCOPE);
    }

    // 声明一项可独立运行的业务行为测试。
    @Test
    // 验证最终复验发现管理员范围变化时不返回旧的全仓数据。
    void changedAdministratorScopeAtFinalGuardDoesNotReturnPriorGlobalRows() {
        // 创建administrator：表示当前数据库判定的用户编号和是否可访问所有仓库，普通账号仍按仓库分配过滤。
        var administrator = new WarehouseAccessScope(SCOPE.userId(), true);
        // 设置测试替身：读取当前数据库授权，取得可访问的仓库范围，返回administrator。
        when(authorization.requireCurrentScope()).thenReturn(administrator);
        // 设置测试替身：按授权仓库筛选仍有待履约预占的订单分组。
        when(repository.findQueue(eq(administrator), any()))
                // 为上方模拟调用设置正常返回值或多次调用的顺序返回值。
                .thenReturn(new FulfillmentQueuePage(List.of(group()), 1, 1, 20));
        // 设置测试替身：重新读取当前身份和权限，阻止权限撤销后返回先前结果，模拟依赖抛出异常。
        when(authorization.recheck(administrator)).thenThrow(denied());
        // 运行本场景并断言ACCESS_DENIED 业务错误码。
        assertCode(() -> service.list(DEFAULTS), ErrorCode.ACCESS_DENIED);
    }

    // 声明一项可独立运行的业务行为测试。
    @Test
    // 验证空分页仍复验权限且不触发地址转换。
    void emptyPageStillRechecksAuthorityWithoutAddressMapping() {
        // 设置测试替身：按授权仓库筛选仍有待履约预占的订单分组，返回构造当前测试声明的值或参数组合所得结果。
        when(repository.findQueue(eq(SCOPE), any())).thenReturn(new FulfillmentQueuePage(List.of(), 0, 1, 20));
        // 断言经实时仓库授权查询并脱敏映射后的履约队列分页符合本场景期望。
        assertThat(service.list(DEFAULTS).items()).isEmpty();
        // 核验“重新读取当前身份和权限，阻止权限撤销后返回先前结果”发生预期次数，确认该分支的实际副作用。
        verify(authorization).recheck(SCOPE);
        // 断言这些依赖完全未被调用，保证拒绝路径不读取或修改业务数据。
        verifyNoInteractions(addresses);
    }

    // 声明一项可独立运行的业务行为测试。
    @Test
    // 验证仓储依赖异常沿用全局处理。
    void repositoryDependencyExceptionRetainsExistingGlobalErrorHandling() {
        // 创建捕获的底层异常：数据库资源访问失败异常，验证依赖故障处理。
        var failure = new DataAccessResourceFailureException("synthetic database unavailable");
        // 设置测试替身：按授权仓库筛选仍有待履约预占的订单分组，模拟依赖抛出异常。
        when(repository.findQueue(eq(SCOPE), any())).thenThrow(failure);
        // 执行会失败的业务调用，随后断言异常类型和业务错误码。
        assertThatThrownBy(() -> service.list(DEFAULTS)).isSameAs(failure);
        // 断言这些依赖完全未被调用，保证拒绝路径不读取或修改业务数据。
        verifyNoInteractions(addresses);
        // 核验“重新读取当前身份和权限，阻止权限撤销后返回先前结果”从未发生，确认该分支的实际副作用。
        verify(authorization, never()).recheck(any());
    }

    // 声明一项可独立运行的业务行为测试。
    @Test
    // 验证地址转换失败时不返回部分分页数据。
    void addressFailureDoesNotReturnPartialPage() {
        // 创建捕获的底层异常：内部状态不符合预期的异常，模拟依赖或数据一致性失败。
        var failure = new IllegalStateException("synthetic address unavailable");
        // 设置测试替身：解密地址快照并对收件人电话和地址做脱敏展示，模拟依赖抛出异常。
        when(addresses.revealMaskedAddressSnapshot(any(), any(), any(), any(), any(), any())).thenThrow(failure);
        // 执行会失败的业务调用，随后断言异常类型和业务错误码。
        assertThatThrownBy(() -> service.list(DEFAULTS)).isSameAs(failure);
        // 核验“重新读取当前身份和权限，阻止权限撤销后返回先前结果”从未发生，确认该分支的实际副作用。
        verify(authorization, never()).recheck(any());
    }

    // 用不同输入重复验证同一业务约束。
    @ParameterizedTest(name = "reject original invalid input: {0}")
    // 通过指定工厂提供多组边界测试输入。
    @MethodSource("invalidCriteria")
    // 验证原有非法参数仍按校验规则被拒绝。
    void originalInvalidParametersRemainRejected(String name, FulfillmentQueueCriteria criteria) {
        // 运行本场景并断言VALIDATION_FAILED 业务错误码。
        assertCode(() -> service.list(criteria), ErrorCode.VALIDATION_FAILED);
        // 断言这些依赖完全未被调用，保证拒绝路径不读取或修改业务数据。
        verifyNoInteractions(repository, addresses);
    }

    // 提供不合规则的分页时间状态或编号参数组。
    static Stream<Arguments> invalidCriteria() {
        // 返回构造当前测试声明的值或参数组合所得结果。
        return Stream.of(
                // 构造当前测试声明的值或参数组合。
                Arguments.of("zero warehouse", new FulfillmentQueueCriteria("0", null, null, null, null, null)),
                // 构造当前测试声明的值或参数组合。
                Arguments.of("overflow warehouse", new FulfillmentQueueCriteria("9223372036854775808", null, null, null, null, null)),
                // 构造当前测试声明的值或参数组合。
                Arguments.of("unknown status", new FulfillmentQueueCriteria(null, "SHIPPED", null, null, null, null)),
                // 构造当前测试声明的值或参数组合。
                Arguments.of("malformed instant", new FulfillmentQueueCriteria(null, null, "yesterday", null, null, null)),
                // 构造当前测试声明的值或参数组合。
                Arguments.of("reversed range", new FulfillmentQueueCriteria(null, null, "2026-10-29T00:00:00Z", "2026-10-28T00:00:00Z", null, null)),
                // 构造当前测试声明的值或参数组合。
                Arguments.of("zero page", new FulfillmentQueueCriteria(null, null, null, null, "0", null)),
                // 构造当前测试声明的值或参数组合。
                Arguments.of("excessive page", new FulfillmentQueueCriteria(null, null, null, null, "10001", null)),
                // 构造当前测试声明的值或参数组合。
                Arguments.of("noninteger page", new FulfillmentQueueCriteria(null, null, null, null, "1.5", null)),
                // 构造当前测试声明的值或参数组合。
                Arguments.of("zero size", new FulfillmentQueueCriteria(null, null, null, null, null, "0")),
                // 构造当前测试声明的值或参数组合。
                Arguments.of("excessive size", new FulfillmentQueueCriteria(null, null, null, null, null, "101")));
    }

    // 声明一项可独立运行的业务行为测试。
    @Test
    // 验证队列读取采用短时读已提交只读事务。
    void queueReadUsesShortReadCommittedReadOnlyTransaction() throws Exception {
        // 准备测试读取的方法事务注解：通过反射找到的待核验业务方法。
        var transaction = FulfillmentQueueService.class.getMethod("list", FulfillmentQueueCriteria.class)
                // 读取目标方法的事务注解，以断言其只读传播隔离级别和超时。
                .getAnnotation(Transactional.class);
        // 断言测试读取的方法事务注解符合本场景期望。
        assertThat(transaction).isNotNull();
        // 断言事务注解中的只读传播隔离级别或超时设置与本业务约定一致。
        assertThat(transaction.readOnly()).isTrue();
        // 断言事务注解中的只读传播隔离级别或超时设置与本业务约定一致。
        assertThat(transaction.isolation()).isEqualTo(Isolation.READ_COMMITTED);
        // 断言事务注解中的只读传播隔离级别或超时设置与本业务约定一致。
        assertThat(transaction.timeout()).isEqualTo(5);
    }

    // 构造履约队列的订单仓库分组及地址商品样本。
    private static FulfillmentOrderGroup group() {
        // 组装并返回队列中的订单仓库分组及剩余预占商品和收件密文。
        return new FulfillmentOrderGroup(958010, "SYNTHETIC-958010", "PICKING", PAID, CREATED, 8,
                // 按调用顺序传入958020 这一固定数值、固定文本“SYNTHETIC-WH”、固定文本“Synthetic warehouse”、指定内容或长度的固定字节数组、指定内容或长度的固定字节数组。
                958020, "SYNTHETIC-WH", "Synthetic warehouse", new byte[] {1, 2}, new byte[] {3, 4},
                // 传入本分支使用的固定文本说明或测试载荷片段。
                "11", "1101", "110101", new byte[] {5, 6},
                // 构造当前测试声明的值或参数组合。
                List.of(new FulfillmentOrderGroup.Line(958011, 958012, "SKU-958012", "Synthetic item", "{}", 3, 2)));
    }

    // 构造供授权替身返回的拒绝访问异常。
    private static ApiException denied() {
        // 构造本测试期望的业务异常，供依赖替身在指定边界抛出。
        return new ApiException(ErrorCode.ACCESS_DENIED, "Current fulfillment management permission is required.");
    }

    // 断言指定调用返回预期业务异常及错误码。
    private void assertCode(Runnable action, ErrorCode code) {
        // 执行会失败的业务调用，随后断言异常类型和业务错误码。
        assertThatThrownBy(action::run).isInstanceOfSatisfying(ApiException.class,
                // 断言当前业务值符合场景预期。
                exception -> assertThat(exception.errorCode()).isEqualTo(code));
    }
}
