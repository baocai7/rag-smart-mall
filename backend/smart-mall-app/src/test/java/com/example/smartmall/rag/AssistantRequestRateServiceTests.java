// 将本组单元测试放入 RAG 包，便于访问同包测试夹具与业务类型。
package com.example.smartmall.rag;

// 引入 AssertJ 流式断言，比较业务字段、异常与集合顺序。
import static org.assertj.core.api.Assertions.*;
// 引入 Mockito 的 *，用于模拟依赖行为或核对调用边界。
import static org.mockito.Mockito.*;

// 引入 AssistantRequestFingerprintService，供当前测试构造依赖、输入或读取结果。
import com.example.smartmall.auth.application.AssistantRequestFingerprintService;
// 引入被测 RAG 协作者或数据模型 AssistantRequestRateService。
import com.example.smartmall.rag.application.AssistantRequestRateService;
// 引入被测 RAG 协作者或数据模型 AssistantRequestRateStore。
import com.example.smartmall.rag.domain.AssistantRequestRateStore;
// 引入共享类型 *，核验身份、业务错误或模型预算。
import com.example.smartmall.shared.error.*;
// 引入共享类型 *，核验身份、业务错误或模型预算。
import com.example.smartmall.shared.model.*;
// 引入共享类型 *，核验身份、业务错误或模型预算。
import com.example.smartmall.shared.security.*;
// 引入集合、UUID 与可选值工具，构造测试数据和缺失状态。
import java.util.*;
// 引入 JUnit 的 BeforeEach，用于声明测试生命周期或参数化场景。
import org.junit.jupiter.api.BeforeEach;
// 引入 JUnit 的 Test，用于声明测试生命周期或参数化场景。
import org.junit.jupiter.api.Test;
// 引入 Mockito 的 ArgumentCaptor，用于模拟依赖行为或核对调用边界。
import org.mockito.ArgumentCaptor;
// 引入 *，供当前测试构造依赖、输入或读取结果。
import org.springframework.transaction.annotation.*;

// 游客与登录用户限流指纹、动态限额及失败关闭行为的测试。
class AssistantRequestRateServiceTests {
    // 模拟动态请求限额提供器，分别提供游客与账号当前上限，隔离外部调用。
    final AssistantRequestRateLimitsProvider limits=mock(AssistantRequestRateLimitsProvider.class);
    // 模拟请求限流计数仓储，按匿名指纹原子消耗额度，隔离外部调用。
    final AssistantRequestRateStore store=mock(AssistantRequestRateStore.class);
    // 模拟当前登录主体提供器，用于模拟缺失身份或执行中换号，隔离外部调用。
    final CurrentPrincipalProvider principals=mock(CurrentPrincipalProvider.class);
    // 模拟请求指纹服务，为账号或可信对端生成隔离的 HMAC 摘要，隔离外部调用。
    final AssistantRequestFingerprintService fingerprints=mock(AssistantRequestFingerprintService.class);
    // 创建助手请求准入限流服务，先读取配置再消耗当前身份额度，注入当前测试的模拟协作者。
    final AssistantRequestRateService service=new AssistantRequestRateService(limits,store,principals,fingerprints);

    // 准备游客/用户限额和可重复的测试指纹；这些摘要由模拟器生成，不调用真实密钥。 设置读取当前登录主体，以便复核身份是否改变时返回空值，模拟身份、会话或活动提示词缺失。 在为游客可信对端生成不暴露原始地址的请求指纹时执行回调，精确安排状态变化、异步输出或返回结果。 在为账号生成独立于对端地址的请求指纹时执行回调，精确安排状态变化、异步输出或返回结果。
    @BeforeEach void defaults(){when(limits.current()).thenReturn(new AssistantRequestRateLimits(20,100));when(principals.current()).thenReturn(Optional.empty());when(fingerprints.forGuestPeer(anyString())).thenAnswer(i->String.format("%064x",i.<String>getArgument(0).hashCode() & 0xffffffffL));when(fingerprints.forUser(anyLong())).thenAnswer(i->String.format("%064x",i.<Long>getArgument(0)));}
    // 把当前登录主体切换为参数 id 对应的测试账号，用于验证账号限额隔离。 参数：id 表示合成编号或当前要模拟的账号标识。
    void user(long id){when(principals.current()).thenReturn(Optional.of(new CurrentPrincipal(id,Set.of("CUSTOMER"),Set.of())));}
    // 解析或依赖失败时统一验证不可用状态；参数提供待测输入或执行动作。 参数：call 表示应触发依赖失败的执行动作。
    void unavailable(org.assertj.core.api.ThrowableAssert.ThrowingCallable call) {
        // 验证当前代码中的非法输入或失败调用必须抛出异常，且等于 ErrorCode.DEPENDENCY_UNAVAILABLE，并且异常类型为 ApiException.class。
        assertThatThrownBy(call).isInstanceOf(ApiException.class).extracting(e->((ApiException)e).errorCode()).isEqualTo(ErrorCode.DEPENDENCY_UNAVAILABLE);
    }
    // 验证游客按可信对端地址的摘要计数，Redis 键中不能出现原始地址。
    @Test void guestIdentityUsesOnlyThePeerAndHmacDigest() {
        // 读取当次限额并按当前身份消耗请求额度。
        service.check("203.0.113.7");service.check("203.0.113.7");service.check("203.0.113.8");
        // 捕获请求限流实际使用的匿名指纹键。 核对确实按当次限额消耗账号或游客请求额度，且恰好调用 3 次。
        var keys=ArgumentCaptor.forClass(String.class);verify(store,times(3)).consume(keys.capture(),eq(20));
        // 检查所有调用实际传入的参数序列应等于 keys.getAllValues().get(1)，并且不同于 keys.getAllValues().get(2)。
        assertThat(keys.getAllValues().get(0)).isEqualTo(keys.getAllValues().get(1)).isNotEqualTo(keys.getAllValues().get(2));
        // 检查所有调用实际传入的参数序列应不包含 "203.0.113"，并且格式符合 "[a-f0-9]{64}"。
        assertThat(keys.getAllValues()).allSatisfy(k->assertThat(k).matches("[a-f0-9]{64}").doesNotContain("203.0.113"));
        // 核对确实为游客可信对端生成不暴露原始地址的请求指纹，且恰好调用 2 次。
        verify(fingerprints,times(2)).forGuestPeer("203.0.113.7");
    }
    // 验证同账号换地址仍共用限额，不同账号分别计数。
    @Test void sameAccountSharesItsLimitAcrossDifferentPeersAndAccountsRemainSeparate() {
        // 调用本类夹具准备方法，设置当前场景的身份、目录、候选或供应商输出。 读取当次限额并按当前身份消耗请求额度。
        user(7);service.check("203.0.113.7");service.check("203.0.113.8");user(8);service.check("203.0.113.7");
        // 捕获请求限流实际使用的匿名指纹键。 核对确实按当次限额消耗账号或游客请求额度，且恰好调用 3 次。
        var keys=ArgumentCaptor.forClass(String.class);verify(store,times(3)).consume(keys.capture(),eq(100));
        // 检查所有调用实际传入的参数序列应等于 keys.getAllValues().get(1)，并且不同于 keys.getAllValues().get(2)。
        assertThat(keys.getAllValues().get(0)).isEqualTo(keys.getAllValues().get(1)).isNotEqualTo(keys.getAllValues().get(2));
        // 核对确实为账号生成独立于对端地址的请求指纹，且恰好调用 2 次。
        verify(fingerprints,times(2)).forUser(7);
    }
    // 验证游客与登录账号的指纹命名空间彼此隔离。
    @Test void guestAndUserNamespacesDoNotShareACounter() {
        // 读取当次限额并按当前身份消耗请求额度。 调用本类夹具准备方法，设置当前场景的身份、目录、候选或供应商输出。
        service.check("7");user(7);service.check("7");
        // 捕获请求限流实际使用的匿名指纹键。 核对确实按当次限额消耗账号或游客请求额度，使用断言中给定的所有者、状态和业务参数。
        var keys=ArgumentCaptor.forClass(String.class);verify(store).consume(keys.capture(),eq(20));verify(store).consume(keys.capture(),eq(100));
        // 检查所有调用实际传入的参数序列应不同于 keys.getAllValues().get(1)。
        assertThat(keys.getAllValues().get(0)).isNotEqualTo(keys.getAllValues().get(1));
    }
    // 验证每次准入只读取一次当前配置，并按当次限额扣减计数。
    @Test void eachRequestReadsOneCurrentLimitBeforeAdmission() {
        // 设置读取当前发布的游客与账号请求限额时返回 显式构造的 AssistantRequestRateLimits 业务基准。
        when(limits.current()).thenReturn(new AssistantRequestRateLimits(2,3),new AssistantRequestRateLimits(4,5));
        // 读取当次限额并按当前身份消耗请求额度。
        service.check("203.0.113.7");service.check("203.0.113.7");
        // 准备跨依赖调用顺序校验器，用于证明检查先于模型或限流扣减。 核对确实读取当前发布的游客与账号请求限额，使用断言中给定的所有者、状态和业务参数。 核对确实按当次限额消耗账号或游客请求额度，使用断言中给定的所有者、状态和业务参数。
        var order=inOrder(limits,store);order.verify(limits).current();order.verify(store).consume(anyString(),eq(2));order.verify(limits).current();order.verify(store).consume(anyString(),eq(4));
        // 核对确实读取当前发布的游客与账号请求限额，且恰好调用 2 次。
        verify(limits,times(2)).current();
    }
    // 验证限流配置读取失败时直接拒绝，不用默认值继续扣减 Redis。
    @Test void configurationFailureNeverUsesDefaultsOrChargesRedis() {
        // 使读取当前发布的游客与账号请求限额抛出本场景指定异常，观察错误传播与后续调用边界。
        when(limits.current()).thenThrow(new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE,"synthetic"));
        // 验证该损坏或不可信历史只能返回不可用投影，不向客户端展示部分数据。 确认请求限流计数仓储、当前登录主体提供器、请求指纹服务未发生额外交互，证明此路径没有继续下游处理。
        unavailable(()->service.check("203.0.113.7"));verifyNoInteractions(store,principals,fingerprints);
    }
    // 验证空地址、多地址、非法空格与超长地址在生成摘要前即被拒绝。
    @Test void invalidGuestPeerFailsClosedWithoutHashOrLedger() {
        // 对列表中的每个样例重复本用例校验：空地址、多地址、非法空格与超长地址在生成摘要前即被拒绝。
        for(String peer:Arrays.asList(null,"","203.0.113.7,203.0.113.8","bad peer","x".repeat(129)))unavailable(()->service.check(peer));
        // 确认请求限流计数仓储、请求指纹服务未发生额外交互，证明此路径没有继续下游处理。
        verifyNoInteractions(store,fingerprints);
    }
    // 验证非法登录主体必须报未认证，不能转入游客限额通道。
    @Test void anInvalidAuthenticatedPrincipalCannotFallBackToGuest() {
        // 调用本类夹具准备方法，设置当前场景的身份、目录、候选或供应商输出。 验证读取当次限额并按当前身份消耗请求额度必须抛出异常，且等于 ErrorCode.UNAUTHORIZED，并且异常类型为 ApiException.class。
        user(0);assertThatThrownBy(()->service.check("203.0.113.7")).isInstanceOf(ApiException.class).extracting(e->((ApiException)e).errorCode()).isEqualTo(ErrorCode.UNAUTHORIZED);
        // 确认请求限流计数仓储、请求指纹服务未发生额外交互，证明此路径没有继续下游处理。
        verifyNoInteractions(store,fingerprints);
    }
    // 验证空摘要、长度错误和非小写十六进制摘要均不能作为 Redis 键。
    @Test void missingOrIncorrectDigestNeverBecomesARedisKey() {
        // 准备模拟行为：为游客可信对端生成不暴露原始地址的请求指纹，不访问真实外部服务。
        doReturn(null,"a".repeat(63),"A".repeat(64)).when(fingerprints).forGuestPeer(anyString());
        // 对列表中的每个样例重复本用例校验：空摘要、长度错误和非小写十六进制摘要均不能作为 Redis 键。 确认请求限流计数仓储未发生额外交互，证明此路径没有继续下游处理。
        for(int n=0;n<3;n++)unavailable(()->service.check("203.0.113.7"));verifyNoInteractions(store);
    }
    // 验证限流异常原样传播，重试等待秒数不被替换。
    @Test void rateRejectionPreservesTheOriginalRetryAfter() {
        // 准备带指定 Retry-After 的请求限流异常。 使按当次限额消耗账号或游客请求额度抛出本场景指定异常，观察错误传播与后续调用边界。
        var limited=new RateLimitException(173);doThrow(limited).when(store).consume(anyString(),anyInt());
        // 验证读取当次限额并按当前身份消耗请求额度必须抛出异常，且与同一预期实例一致。 检查限流异常原有的重试等待秒数应等于 173。
        assertThatThrownBy(()->service.check("203.0.113.7")).isSameAs(limited);assertThat(limited.retryAfterSeconds()).isEqualTo(173);
    }
    // 验证 Redis 等依赖的内部异常文本不会暴露给接口调用方。
    @Test void unexpectedDependencyErrorsAreMasked() {
        // 使按当次限额消耗账号或游客请求额度抛出本场景指定异常，观察错误传播与后续调用边界。
        doThrow(new IllegalStateException("synthetic-private-redis-address")).when(store).consume(anyString(),anyInt());
        // 验证读取当次限额并按当前身份消耗请求额度必须抛出异常，且异常类型为 ApiException.class，并且错误文本不包含 "synthetic-private-redis-address"。
        assertThatThrownBy(()->service.check("203.0.113.7")).isInstanceOf(ApiException.class).hasMessageNotContaining("synthetic-private-redis-address");
    }
    // 通过反射验证限流入口禁止加入业务事务，避免回滚业务时影响准入计数。
    @Test void rateConsumptionCannotJoinABusinessTransaction()throws Exception {
        // 检查AssistantRequestRateService.class.getMethod("check",String.class).getAnnotation(Transactio…应等于 Propagation.NEVER。
        assertThat(AssistantRequestRateService.class.getMethod("check",String.class).getAnnotation(Transactional.class).propagation()).isEqualTo(Propagation.NEVER);
    }
}
