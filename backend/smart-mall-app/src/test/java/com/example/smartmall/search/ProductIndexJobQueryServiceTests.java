// 声明搜索模块的测试包，便于直接组织检索、索引任务和 ES 适配器测试。
package com.example.smartmall.search;

// 引入 AssertJ 的 assertThat，用于流式结果断言。
import static org.assertj.core.api.Assertions.assertThat;
// 引入 AssertJ 的 assertThatThrownBy，用于流式结果断言。
import static org.assertj.core.api.Assertions.assertThatThrownBy;
// 引入 Mockito 的 any，用于模拟依赖或核对交互。
import static org.mockito.ArgumentMatchers.any;
// 引入 Mockito 的 anyInt，用于模拟依赖或核对交互。
import static org.mockito.ArgumentMatchers.anyInt;
// 引入 Mockito 的 anyLong，用于模拟依赖或核对交互。
import static org.mockito.ArgumentMatchers.anyLong;
// 引入 Mockito 的 eq，用于模拟依赖或核对交互。
import static org.mockito.ArgumentMatchers.eq;
// 引入 Mockito 的 mock，用于模拟依赖或核对交互。
import static org.mockito.Mockito.mock;
// 引入 Mockito 的 never，用于模拟依赖或核对交互。
import static org.mockito.Mockito.never;
// 引入 Mockito 的 verify，用于模拟依赖或核对交互。
import static org.mockito.Mockito.verify;
// 引入 Mockito 的 when，用于模拟依赖或核对交互。
import static org.mockito.Mockito.when;

// 引入 ProductIndexJobQueryService，作为本测试使用的业务类型或辅助工具。
import com.example.smartmall.search.application.ProductIndexJobQueryService;
// 引入索引后台任务分页结果。
import com.example.smartmall.search.domain.ProductIndexJobPage;
// 引入商品、类型、状态、阶段及分页过滤。
import com.example.smartmall.search.domain.ProductIndexJobQuery;
// 引入索引任务查询、重试条件更新和审计仓储。
import com.example.smartmall.search.domain.ProductIndexJobRepository;
// 引入任务失败状态、重试次数/上限及关联 Outbox 状态。
import com.example.smartmall.search.domain.ProductIndexJobRetryState;
// 引入 ProductIndexJobSummary，作为本测试使用的业务类型或辅助工具。
import com.example.smartmall.search.domain.ProductIndexJobSummary;
// 引入 ApiException，模拟或核对失败分支的异常语义。
import com.example.smartmall.shared.error.ApiException;
// 引入 ErrorCode，作为本测试使用的业务类型或辅助工具。
import com.example.smartmall.shared.error.ErrorCode;
// 引入当前身份与授权类型。
import com.example.smartmall.shared.security.*;
// 引入审计或遥测的安全追踪 ID 生成器。
import com.example.smartmall.shared.trace.TraceIdGenerator;
// 引入固定时钟、日期和租约期限类型。
import java.time.*;
// 引入集合或可选值工具 Optional，组织候选、查询条件和测试数据。
import java.util.Optional;
// 引入集合或可选值工具 Set，组织候选、查询条件和测试数据。
import java.util.Set;
// 引入集合或可选值工具 List，组织候选、查询条件和测试数据。
import java.util.List;
// 引入跨线程或回调间共享的状态切换标记。
import java.util.concurrent.atomic.AtomicBoolean;
// 引入用于模拟请求中途身份切换的原子用户 ID。
import java.util.concurrent.atomic.AtomicLong;
// 引入 JUnit 的 BeforeEach，用于注册测试或表达预期结果。
import org.junit.jupiter.api.BeforeEach;
// 引入 JUnit 的 Test，用于注册测试或表达预期结果。
import org.junit.jupiter.api.Test;
// 引入 AssertJ 的 ThrowableAssert，用于流式结果断言。
import org.assertj.core.api.ThrowableAssert;

// 校验索引任务查询、受预算限制的失败重试、原子状态变更及审计授权。
class ProductIndexJobQueryServiceTests {

    // 把 repository 设为 Mockito 替身，独立控制索引任务查询、重试条件更新和审计仓储的返回、故障和调用次数。
    private final ProductIndexJobRepository repository = mock(ProductIndexJobRepository.class);
    // 把 principals 设为 Mockito 替身，独立控制当前登录身份提供器的返回、故障和调用次数。
    private final CurrentPrincipalProvider principals = mock(CurrentPrincipalProvider.class);
    // 保存 now：Instant，来自调用 Instant.parse("2026-10-28T09:00:00Z")。
    private final Instant now = Instant.parse("2026-10-28T09:00:00Z");
    // 声明 service，由用例初始化为ProductIndexJobQueryService。
    private ProductIndexJobQueryService service;

    // 每个用例执行前重新准备合法桩状态，防止相互污染。
    @BeforeEach
    // 在每个用例前建立独立桩配置和合法默认状态，后续测试只覆盖需要变化的条件。
    void setUp() {
        // 初始化 service 为ProductIndexJobQueryService，仅连接本测试的受控依赖。
        service = new ProductIndexJobQueryService(repository,principals,new TraceIdGenerator(),Clock.fixed(now,ZoneOffset.UTC));
        // 预设读取当前身份或配置快照返回 Optional.of(new CurrentPrincipal(7,Set.of(),Set.of()))，使本例进入指定业务状态。
        when(principals.current()).thenReturn(Optional.of(new CurrentPrincipal(7,Set.of(),Set.of())));
        // 预设查询数据库当前维护/管理权限返回 true，使本例进入指定业务状态。
        when(repository.mayManage(7)).thenReturn(true);
        // 预设读取有界筛选分页返回 new ProductIndexJobPage(List.of(), 0, 1, 20)，使本例进入指定业务状态。
        when(repository.findPage(any())).thenReturn(new ProductIndexJobPage(List.of(), 0, 1, 20));
    }

    // 注册独立测试用例，验证下述业务约束。
    @Test
    // 通过反射校验独立 REQUIRES_NEW、READ_COMMITTED 写事务及 5 秒超时，避免把远程调用或长等待包在数据库事务内。
    void retryUsesShortReadCommittedWriteTransaction() throws Exception {
        // 反射读取 transaction 的实际事务/权限注解，下面逐项核对传播、隔离与超时。
        var transaction = ProductIndexJobQueryService.class.getMethod("retry", String.class)
                .getAnnotation(org.springframework.transaction.annotation.Transactional.class);
        // 断言transaction：不为空。
        assertThat(transaction).isNotNull();
        // 断言只读事务标记（transaction.readOnly()）：为假。
        assertThat(transaction.readOnly()).isFalse();
        // 断言事务传播级别（transaction.propagation()）：等于 org.springframework.transaction.annotation.Propagation.REQUIRES_NEW。
        assertThat(transaction.propagation())
                .isEqualTo(org.springframework.transaction.annotation.Propagation.REQUIRES_NEW);
        // 断言事务隔离级别（transaction.isolation()）：等于 org.springframework.transaction.annotation.Isolation.READ_COMMITTED。
        assertThat(transaction.isolation())
                .isEqualTo(org.springframework.transaction.annotation.Isolation.READ_COMMITTED);
        // 断言事务超时秒数（transaction.timeout()）：等于 5。
        assertThat(transaction.timeout()).isEqualTo(5);
    }

    // 注册独立测试用例，验证下述业务约束。
    @Test
    // 任务类型、状态和阶段统一去空格并转大写，缺省分页限制为第 1 页每页 20 条。
    void normalizesFiltersAndAppliesSafePaginationDefaults() {
        // 触发读取有界历史分页，随后用真实返回值或依赖交互核对本用例规则。
        service.list("88142002", " product_upsert ", " failed ", " write_es ", null, null);

        // 确认发生读取有界筛选分页。
        verify(repository).findPage(new ProductIndexJobQuery(
                88142002L, "PRODUCT_UPSERT", "FAILED", "WRITE_ES", 1, 20));
    }

    // 注册独立测试用例，验证下述业务约束。
    @Test
    // 合法显式页码和页大小被准确传给任务仓储。
    void acceptsExplicitPaginationWithinBounds() {
        // 触发读取有界历史分页，随后用真实返回值或依赖交互核对本用例规则。
        service.list(null, null, null, null, "3", "100");

        // 确认发生读取有界筛选分页。
        verify(repository).findPage(new ProductIndexJobQuery(null, null, null, null, 3, 100));
    }

    // 注册独立测试用例，验证下述业务约束。
    @Test
    // 拒绝未知任务过滤值、非法 ID 与分页边界，并在授权和数据库查询前失败。
    void rejectsInvalidFiltersIdsAndPagination() {
        // 执行读取有界历史分页并核对约定的安全异常。
        assertValidation(() -> service.list(null, "KNOWLEDGE_INDEX", null, null, null, null));
        // 执行读取有界历史分页并核对约定的安全异常。
        assertValidation(() -> service.list(null, null, "INDEXING", null, null, null));
        // 执行读取有界历史分页并核对约定的安全异常。
        assertValidation(() -> service.list(null, null, null, "UNKNOWN", null, null));
        // 执行读取有界历史分页并核对约定的安全异常。
        assertValidation(() -> service.list(null, null, null, null, "0", null));
        // 执行读取有界历史分页并核对约定的安全异常。
        assertValidation(() -> service.list(null, null, null, null, null, "101"));
        // 执行读取有界历史分页并核对约定的安全异常。
        assertValidation(() -> service.list("not-a-number", null, null, null, null, null));
        // 执行读取有界历史分页并核对约定的安全异常。
        assertValidation(() -> service.list("9223372036854775808", null, null, null, null, null));
        // 执行调用 service.detail("0"));并核对约定的安全异常。
        assertValidation(() -> service.detail("0"));
        // 执行调用 service.detail("18446744073709551615"));并核对约定的安全异常。
        assertValidation(() -> service.detail("18446744073709551615"));
        // 执行调用 service.detail(null));并核对约定的安全异常。
        assertValidation(() -> service.detail(null));
        // 确认没有发生查询数据库当前维护/管理权限。
        verify(repository, never()).mayManage(anyLong());
        // 确认没有发生读取有界筛选分页。
        verify(repository, never()).findPage(any());
        // 确认没有发生读取索引任务详情。
        verify(repository, never()).findDetail(anyLong());
    }

    // 非法任务类型先报输入校验失败，不能先查身份权限或读取业务数据。
    @Test void invalidJobTypeIsRejectedBeforeAuthorization() {
        // 复用测试准备步骤：以非法过滤条件调用列表入口，并核对校验失败发生在授权和仓储读取之前。
        invalidList(null, "KNOWLEDGE_INDEX", null, null, null, null);
    }
    // 非法任务状态先报输入校验失败，不能先查身份权限或读取业务数据。
    @Test void invalidStatusIsRejectedBeforeAuthorization() {
        // 复用测试准备步骤：以非法过滤条件调用列表入口，并核对校验失败发生在授权和仓储读取之前。
        invalidList(null, null, "INDEXING", null, null, null);
    }
    // 非法执行阶段先报输入校验失败，不能先查身份权限或读取业务数据。
    @Test void invalidStageIsRejectedBeforeAuthorization() {
        // 复用测试准备步骤：以非法过滤条件调用列表入口，并核对校验失败发生在授权和仓储读取之前。
        invalidList(null, null, null, "UNKNOWN", null, null);
    }
    // 非法页码先报输入校验失败，不能先查身份权限或读取业务数据。
    @Test void invalidPageIsRejectedBeforeAuthorization() {
        // 复用测试准备步骤：以非法过滤条件调用列表入口，并核对校验失败发生在授权和仓储读取之前。
        invalidList(null, null, null, null, "0", null);
    }
    // 非法页大小先报输入校验失败，不能先查身份权限或读取业务数据。
    @Test void invalidSizeIsRejectedBeforeAuthorization() {
        // 复用测试准备步骤：以非法过滤条件调用列表入口，并核对校验失败发生在授权和仓储读取之前。
        invalidList(null, null, null, null, null, "101");
    }
    // 非法商品 ID先报输入校验失败，不能先查身份权限或读取业务数据。
    @Test void invalidProductIdIsRejectedBeforeAuthorization() {
        // 复用测试准备步骤：以非法过滤条件调用列表入口，并核对校验失败发生在授权和仓储读取之前。
        invalidList("0", null, null, null, null, null);
    }
    // 非法任务 ID先报输入校验失败，不能先查身份权限或读取业务数据。
    @Test void invalidJobIdIsRejectedBeforeAuthorization() {
        // 执行调用 service.detail("0"));并核对约定的安全异常。
        assertValidation(() -> service.detail("0"));
        // 执行调用 service.retry("0"));并核对约定的安全异常。
        assertValidation(() -> service.retry("0"));
        // 确认没有发生查询数据库当前维护/管理权限。
        verify(repository, never()).mayManage(anyLong());
        // 确认没有发生读取索引任务详情。
        verify(repository, never()).findDetail(anyLong());
        // 确认没有发生读取失败任务与 Outbox 重试状态。
        verify(repository, never()).findRetryState(anyLong());
    }
    // 以非法过滤条件调用列表入口，并核对校验失败发生在授权和仓储读取之前。
    private void invalidList(String productId, String jobType, String status, String stage, String page, String size) {
        // 执行读取有界历史分页并核对约定的安全异常。
        assertValidation(() -> service.list(productId, jobType, status, stage, page, size));
        // 确认没有发生查询数据库当前维护/管理权限。
        verify(repository, never()).mayManage(anyLong());
        // 确认没有发生读取有界筛选分页。
        verify(repository, never()).findPage(any());
    }

    // 注册独立测试用例，验证下述业务约束。
    @Test
    // 仅失败且 Outbox 已死信并仍有预算的商品任务可重试，计算下一次重试时间并写审计。
    void retriesOnlyFailedProductJobWithDeadOutboxAndRemainingBudget() {
        // 预设读取失败任务与 Outbox 重试状态返回 new ProductIndexJobRetryState("FAILED", 1, 3, "DEAD")，使本例进入指定业务状态。
        when(repository.findRetryState(88146004L)).thenReturn(
                new ProductIndexJobRetryState("FAILED", 1, 3, "DEAD"));
        // 预设执行带版本条件的重试排队更新返回 true，使本例进入指定业务状态。
        when(repository.scheduleRetry(eq(88146004L), eq(1), any())).thenReturn(true);

        // 执行调用 service.retry("88146004")并保存 result，后续核对实际结果而不是预设数据。
        var result = service.retry("88146004");

        // 断言索引任务 ID（result.jobId()）：等于 88146004L。
        assertThat(result.jobId()).isEqualTo(88146004L);
        // 断言任务或商品状态（result.status()）：等于 "RETRY_WAIT"。
        assertThat(result.status()).isEqualTo("RETRY_WAIT");
        // 断言下次重试时间（result.nextRetryAt()）：不为空。
        assertThat(result.nextRetryAt()).isNotNull();
        // 断言下次重试时间（result.nextRetryAt()）：等于 LocalDateTime.ofInstant(now,ZoneOffset.UTC).plusSeconds(60)。
        assertThat(result.nextRetryAt()).isEqualTo(LocalDateTime.ofInstant(now,ZoneOffset.UTC).plusSeconds(60));
        // 确认发生执行带版本条件的重试排队更新。
        verify(repository).scheduleRetry(eq(88146004L), eq(1), any());
        // 确认发生写入手工重试审计。
        verify(repository).auditRetry(eq(7L),org.mockito.ArgumentMatchers.matches("[0-9A-HJKMNP-TV-Z]{26}"),eq(88146004L),eq(2),eq(result.nextRetryAt()));
    }

    // 注册独立测试用例，验证下述业务约束。
    @Test
    // 运行中、Outbox 非死信或重试预算耗尽均不得重新排队。
    void rejectsRetryWhenStateIsNotEligible() {
        // 遍历 ProductIndexJobRetryState state : List.of( new ProductIndexJobRetryState("RUNNING", 1, 3, "DEAD"), new ProductIndexJobRetryState("FAILED", 1, 3,…，逐项覆盖边界输入或构造有界候选，不扩展成无界数据。
        for (ProductIndexJobRetryState state : List.of(
                new ProductIndexJobRetryState("RUNNING", 1, 3, "DEAD"),
                new ProductIndexJobRetryState("FAILED", 1, 3, "RETRY_WAIT"),
                new ProductIndexJobRetryState("FAILED", 3, 3, "DEAD"))) {
            // 预设读取失败任务与 Outbox 重试状态返回 state，使本例进入指定业务状态。
            when(repository.findRetryState(88146004L)).thenReturn(state);

            // 断言调用 service.retry("88146004")会抛出业务错误 状态冲突（ErrorCode.STATE_CONFLICT）。
            assertThatThrownBy(() -> service.retry("88146004"))
                    .isInstanceOf(ApiException.class)
                    .satisfies(error -> assertThat(((ApiException) error).errorCode())
                            .isEqualTo(ErrorCode.STATE_CONFLICT));
        }
        // 确认没有发生执行带版本条件的重试排队更新。
        verify(repository, org.mockito.Mockito.never()).scheduleRetry(anyLong(), anyInt(), any());
    }

    // 注册独立测试用例，验证下述业务约束。
    @Test
    // 数据库条件更新未命中说明状态已变，应返回状态冲突。
    void mapsDatabaseCasMissToStateConflict() {
        // 预设读取失败任务与 Outbox 重试状态返回 new ProductIndexJobRetryState("FAILED", 1, 3, "DEAD")，使本例进入指定业务状态。
        when(repository.findRetryState(88146004L)).thenReturn(
                new ProductIndexJobRetryState("FAILED", 1, 3, "DEAD"));
        // 预设执行带版本条件的重试排队更新返回 false，使本例进入指定业务状态。
        when(repository.scheduleRetry(eq(88146004L), eq(1), any())).thenReturn(false);

        // 断言调用 service.retry("88146004")会抛出业务错误 状态冲突（ErrorCode.STATE_CONFLICT）。
        assertThatThrownBy(() -> service.retry("88146004"))
                .isInstanceOf(ApiException.class)
                .satisfies(error -> assertThat(((ApiException) error).errorCode())
                        .isEqualTo(ErrorCode.STATE_CONFLICT));
    }

    // 注册独立测试用例，验证下述业务约束。
    @Test
    // 缺失索引任务返回统一资源不存在错误。
    void rejectsMissingDetailWithoutLeakingRepositoryErrors() {
        // 预设读取索引任务详情返回 null，使本例进入指定业务状态。
        when(repository.findDetail(88146004L)).thenReturn(null);

        // 断言调用 service.detail("88146004")会抛出业务错误 资源不存在（ErrorCode.RESOURCE_NOT_FOUND）。
        assertThatThrownBy(() -> service.detail("88146004"))
                .isInstanceOf(ApiException.class)
                .satisfies(error -> assertThat(((ApiException) error).errorCode())
                        .isEqualTo(ErrorCode.RESOURCE_NOT_FOUND));
    }

    // 未认证时禁止读取任务仓储或重试状态。
    @Test void absentAuthenticationStopsBeforeRepositoryAccess() {
        // 预设读取当前身份或配置快照返回 Optional.empty()，使本例进入指定业务状态。
        when(principals.current()).thenReturn(Optional.empty());
        // 执行调用 service.retry("88146004"),ErrorCode.UNAUTHORIZED);并核对未认证（ErrorCode.UNAUTHORIZED）。
        assertCode(()->service.retry("88146004"),ErrorCode.UNAUTHORIZED);
        // 确认没有发生读取失败任务与 Outbox 重试状态。
        verify(repository,org.mockito.Mockito.never()).findRetryState(anyLong());
    }
    // 数据库撤权同时阻断列表、详情和重试，不能依赖签名令牌中的旧权限。
    @Test void currentDatabaseRevocationStopsAllThreeActionsDespiteSignedClaims() {
        // 预设查询数据库当前维护/管理权限返回 false，使本例进入指定业务状态。
        when(repository.mayManage(7)).thenReturn(false);
        // 执行读取有界历史分页并核对当前权限不足或身份变化（ErrorCode.ACCESS_DENIED）。
        assertCode(()->service.list(null,null,null,null,null,null),ErrorCode.ACCESS_DENIED);
        // 执行调用 service.detail("88146004"),ErrorCode.ACCESS_DENIED);并核对当前权限不足或身份变化（ErrorCode.ACCESS_DENIED）。
        assertCode(()->service.detail("88146004"),ErrorCode.ACCESS_DENIED);
        // 执行调用 service.retry("88146004"),ErrorCode.ACCESS_DENIED);并核对当前权限不足或身份变化（ErrorCode.ACCESS_DENIED）。
        assertCode(()->service.retry("88146004"),ErrorCode.ACCESS_DENIED);
        // 确认没有发生读取失败任务与 Outbox 重试状态。
        verify(repository,org.mockito.Mockito.never()).findRetryState(anyLong());
    }
    // 重试目标缺失返回资源不存在且不写重试审计。
    @Test void missingRetryTargetMatchesDocumentedNotFound() {
        // 执行调用 service.retry("88146004"),ErrorCode.RESOURCE_NOT_FOUND);并核对资源不存在（ErrorCode.RESOURCE_NOT_FOUND）。
        assertCode(()->service.retry("88146004"),ErrorCode.RESOURCE_NOT_FOUND);
        // 确认没有发生写入手工重试审计。
        verify(repository,org.mockito.Mockito.never()).auditRetry(anyLong(),any(),anyLong(),anyInt(),any());
    }
    // 排队条件更新后权限被撤销时不得写成功审计或返回受理。
    @Test void authorityRevokedAfterQueueUpdatePreventsAuditAndSuccessfulResponse() {
        // 预设读取失败任务与 Outbox 重试状态返回 new ProductIndexJobRetryState("FAILED",1,3,"DEAD")，使本例进入指定业务状态。
        when(repository.findRetryState(88146004L)).thenReturn(new ProductIndexJobRetryState("FAILED",1,3,"DEAD"));
        // 预设执行带版本条件的重试排队更新返回 true，使本例进入指定业务状态。
        when(repository.scheduleRetry(eq(88146004L),eq(1),any())).thenReturn(true);
        // 预设查询数据库当前维护/管理权限返回 true, false，使本例进入指定业务状态。
        when(repository.mayManage(7)).thenReturn(true,false);
        // 执行调用 service.retry("88146004"),ErrorCode.ACCESS_DENIED);并核对当前权限不足或身份变化（ErrorCode.ACCESS_DENIED）。
        assertCode(()->service.retry("88146004"),ErrorCode.ACCESS_DENIED);
        // 确认没有发生写入手工重试审计。
        verify(repository,org.mockito.Mockito.never()).auditRetry(anyLong(),any(),anyLong(),anyInt(),any());
    }
    // 重试审计失败时整次请求不能成功，数据库私有详情被固定消息替代。
    @Test void failedAuditCannotReturnAcceptedAndItsDetailsAreSanitized() {
        // 预设读取失败任务与 Outbox 重试状态返回 new ProductIndexJobRetryState("FAILED",1,3,"DEAD")，使本例进入指定业务状态。
        when(repository.findRetryState(88146004L)).thenReturn(new ProductIndexJobRetryState("FAILED",1,3,"DEAD"));
        // 预设执行带版本条件的重试排队更新返回 true，使本例进入指定业务状态。
        when(repository.scheduleRetry(eq(88146004L),eq(1),any())).thenReturn(true);
        // 使指定依赖调用抛出测试故障，核对异常不会被当成成功或泄露私有详情。
        org.mockito.Mockito.doThrow(new org.springframework.dao.DataIntegrityViolationException("private database details"))
                .when(repository).auditRetry(anyLong(),any(),anyLong(),anyInt(),any());
        // 断言调用 service.retry("88146004")会抛出异常 ApiException。
        assertThatThrownBy(()->service.retry("88146004")).isInstanceOf(ApiException.class)
                .hasMessage("Product index jobs are currently unavailable.");
    }
    // 实时授权查询失败按依赖不可用拒绝请求，不放行后续读取。
    @Test void unavailableCurrentAuthorizationFailsClosedWithDependencyCode() {
        // 预设查询数据库当前维护/管理权限抛出指定故障，覆盖错误分类及后续依赖应停止的分支。
        when(repository.mayManage(7)).thenThrow(new org.springframework.dao.DataAccessResourceFailureException("private pool details"));
        // 执行读取有界历史分页并核对依赖不可用（ErrorCode.DEPENDENCY_UNAVAILABLE）。
        assertCode(()->service.list(null,null,null,null,null,null),ErrorCode.DEPENDENCY_UNAVAILABLE);
        // 确认没有发生读取有界筛选分页。
        verify(repository,org.mockito.Mockito.never()).findPage(any());
    }
    // 在列表读取过程中撤销数据库当前权限，返回前复核必须扣留分页结果，不能使用读取前的旧授权。
    @Test void listReadThenCurrentGrantRevocationWithholdsPage() {
        // 构造 after：跨线程或回调间共享的状态切换标记，数据由本用例固定。
        var after=new AtomicBoolean();
        // 拦截查询数据库当前维护/管理权限，在实际调用时按用例设置返回数据或切换状态，复现读取期间的竞态。
        when(repository.mayManage(7)).thenAnswer(i->!after.get());
        // 拦截读取有界筛选分页，在实际调用时按用例设置返回数据或切换状态，复现读取期间的竞态。
        when(repository.findPage(any())).thenAnswer(i->{
            // 把状态切换为“业务数据已读”，使接下来的授权复核看到撤权。
            after.set(true);
            // 返回构造索引后台任务分页结果得到的测试数据或业务结果。
            return new ProductIndexJobPage(List.of(),1,1,20);});
        // 执行读取有界历史分页并核对当前权限不足或身份变化（ErrorCode.ACCESS_DENIED）。
        assertCode(()->service.list(null,null,null,null,null,null),ErrorCode.ACCESS_DENIED);
    }
    // 在列表读取期间把当前用户从原发起者切换为另一用户，即使另一个用户也有权限仍拒绝返回分页结果。
    @Test void listReadThenIdentityChangeWithholdsPage() {
        // 构造 id：用于模拟请求中途身份切换的原子用户 ID，数据由本用例固定。
        var id=new AtomicLong(7);
        // 拦截读取当前身份或配置快照，在实际调用时按用例设置返回数据或切换状态，复现读取期间的竞态。
        when(principals.current()).thenAnswer(i->Optional.of(new CurrentPrincipal(id.get(),Set.of(),Set.of())));
        // 预设查询数据库当前维护/管理权限返回 true，使本例进入指定业务状态。
        when(repository.mayManage(anyLong())).thenReturn(true);
        // 拦截读取有界筛选分页，在实际调用时按用例设置返回数据或切换状态，复现读取期间的竞态。
        when(repository.findPage(any())).thenAnswer(i->{
            // 把当前身份切换为另一用户，验证返回前不会把原请求结果交给新身份。
            id.set(8);
            // 返回构造索引后台任务分页结果得到的测试数据或业务结果。
            return new ProductIndexJobPage(List.of(),0,1,20);});
        // 执行读取有界历史分页并核对当前权限不足或身份变化（ErrorCode.ACCESS_DENIED）。
        assertCode(()->service.list(null,null,null,null,null,null),ErrorCode.ACCESS_DENIED);
    }
    // 在返回前授权复核时模拟数据库故障，必须报依赖不可用而非返回已读取的业务结果。
    @Test void listReadThenAuthorizationDependencyFailureIsUnavailable() {
        // 预设查询数据库当前维护/管理权限抛出指定故障，覆盖错误分类及后续依赖应停止的分支。
        when(repository.mayManage(7)).thenReturn(true).thenThrow(new org.springframework.dao.DataAccessResourceFailureException("private pool details"));
        // 执行读取有界历史分页并核对依赖不可用（ErrorCode.DEPENDENCY_UNAVAILABLE）。
        assertCode(()->service.list(null,null,null,null,null,null),ErrorCode.DEPENDENCY_UNAVAILABLE);
        // 确认发生读取有界筛选分页。
        verify(repository).findPage(any());
    }
    // 在任务详情过程中撤销数据库当前权限，返回前复核必须扣留视图，不能使用读取前的旧授权。
    @Test void detailReadThenCurrentGrantRevocationWithholdsView() {
        // 构造 after：跨线程或回调间共享的状态切换标记，数据由本用例固定。
        var after=new AtomicBoolean();
        // 拦截查询数据库当前维护/管理权限，在实际调用时按用例设置返回数据或切换状态，复现读取期间的竞态。
        when(repository.mayManage(7)).thenAnswer(i->!after.get());
        // 拦截读取索引任务详情，在实际调用时按用例设置返回数据或切换状态，复现读取期间的竞态。
        when(repository.findDetail(88146004L)).thenAnswer(i->{
            // 把状态切换为“业务数据已读”，使接下来的授权复核看到撤权。
            after.set(true);
            // 返回构造ProductIndexJobSummary得到的测试数据或业务结果。
            return new ProductIndexJobSummary(88146004L,"PI", "PRODUCT_UPSERT",1L,null,"WRITE_ES","FAILED",70,1,3,4L,null,null,null,null,null,null);});
        // 执行调用 service.detail("88146004"),ErrorCode.ACCESS_DENIED);并核对当前权限不足或身份变化（ErrorCode.ACCESS_DENIED）。
        assertCode(()->service.detail("88146004"),ErrorCode.ACCESS_DENIED);
    }
    // 在任务详情期间把当前用户从原发起者切换为另一用户，即使另一个用户也有权限仍拒绝返回视图。
    @Test void detailReadThenIdentityChangeWithholdsView() {
        // 构造 id：用于模拟请求中途身份切换的原子用户 ID，数据由本用例固定。
        var id=new AtomicLong(7);
        // 拦截读取当前身份或配置快照，在实际调用时按用例设置返回数据或切换状态，复现读取期间的竞态。
        when(principals.current()).thenAnswer(i->Optional.of(new CurrentPrincipal(id.get(),Set.of(),Set.of())));
        // 预设查询数据库当前维护/管理权限返回 true，使本例进入指定业务状态。
        when(repository.mayManage(anyLong())).thenReturn(true);
        // 拦截读取索引任务详情，在实际调用时按用例设置返回数据或切换状态，复现读取期间的竞态。
        when(repository.findDetail(88146004L)).thenAnswer(i->{
            // 把当前身份切换为另一用户，验证返回前不会把原请求结果交给新身份。
            id.set(8);
            // 返回构造ProductIndexJobSummary得到的测试数据或业务结果。
            return new ProductIndexJobSummary(88146004L,"PI", "PRODUCT_UPSERT",1L,null,"WRITE_ES","FAILED",70,1,3,4L,null,null,null,null,null,null);});
        // 执行调用 service.detail("88146004"),ErrorCode.ACCESS_DENIED);并核对当前权限不足或身份变化（ErrorCode.ACCESS_DENIED）。
        assertCode(()->service.detail("88146004"),ErrorCode.ACCESS_DENIED);
    }
    // 目标查询为空后若当前授权已撤销，应返回权限拒绝而非泄露资源存在性。
    @Test void missingDetailReadThenCurrentGrantRevocationIsDeniedNotFound() {
        // 构造 after：跨线程或回调间共享的状态切换标记，数据由本用例固定。
        var after=new AtomicBoolean();
        // 拦截查询数据库当前维护/管理权限，在实际调用时按用例设置返回数据或切换状态，复现读取期间的竞态。
        when(repository.mayManage(7)).thenAnswer(i->!after.get());
        // 拦截读取索引任务详情，在实际调用时按用例设置返回数据或切换状态，复现读取期间的竞态。
        when(repository.findDetail(88146004L)).thenAnswer(i->{
            // 把状态切换为“业务数据已读”，使接下来的授权复核看到撤权。
            after.set(true);
            // 结束测试回调并返回空值，不额外生成业务对象。
            return null;});
        // 执行调用 service.detail("88146004"),ErrorCode.ACCESS_DENIED);并核对当前权限不足或身份变化（ErrorCode.ACCESS_DENIED）。
        assertCode(()->service.detail("88146004"),ErrorCode.ACCESS_DENIED);
    }
    // 运行给定动作并同时核对 ApiException 类型和约定业务错误码。
    private void assertCode(Runnable action,ErrorCode code) {
        // 断言执行传入的测试动作会抛出异常 ApiException。
        assertThatThrownBy(action::run).isInstanceOf(ApiException.class)
                .satisfies(e->assertThat(((ApiException)e).errorCode()).isEqualTo(code));
    }

    // 统一断言该动作因 VALIDATION_FAILED 拒绝，而不是访问后端依赖失败。
    private void assertValidation(ThrowableAssert.ThrowingCallable action) {
        // 断言调用 action会抛出业务错误 输入校验失败（ErrorCode.VALIDATION_FAILED）。
        assertThatThrownBy(action)
                .isInstanceOf(ApiException.class)
                .satisfies(error -> assertThat(((ApiException) error).errorCode())
                        .isEqualTo(ErrorCode.VALIDATION_FAILED));
    }
}
