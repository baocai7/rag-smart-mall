// 知识管理模块：模块边界。
package com.example.smartmall.knowledge;

// 引入 assertThat：AssertJ 结果与异常断言。
import static org.assertj.core.api.Assertions.assertThat;
// 引入 assertThatThrownBy：AssertJ 结果与异常断言。
import static org.assertj.core.api.Assertions.assertThatThrownBy;
// 引入 *：Mockito 依赖模拟与交互验证。
import static org.mockito.ArgumentMatchers.*;
// 引入 *：Mockito 依赖模拟与交互验证。
import static org.mockito.Mockito.*;
// 引入 verify：Mockito 依赖模拟与交互验证。
import static org.mockito.Mockito.verify;
// 引入 when：Mockito 依赖模拟与交互验证。
import static org.mockito.Mockito.when;

// 引入 KnowledgeIndexJobQueryService：规范化任务查询条件，基于当前权限提供分页、详情和带比较更新的人工重试。
import com.example.smartmall.knowledge.application.KnowledgeIndexJobQueryService;
// 引入 KnowledgeIndexJobPage：封装KnowledgeIndexJob查询的一页条目、总条数及分页边界。
import com.example.smartmall.knowledge.domain.KnowledgeIndexJobPage;
// 引入 KnowledgeIndexJobQuery：承载KnowledgeIndexJob经校验的筛选条件与有界分页参数。
import com.example.smartmall.knowledge.domain.KnowledgeIndexJobQuery;
// 引入 KnowledgeIndexJobRepository：定义KnowledgeIndexJob的持久化访问契约。
import com.example.smartmall.knowledge.domain.KnowledgeIndexJobRepository;
// 引入 KnowledgeIndexJobRetryState：决定任务是否可重试的状态与预算快照。
import com.example.smartmall.knowledge.domain.KnowledgeIndexJobRetryState;
// 引入 KnowledgeIndexJobSummary：索引任务阶段、进度、重试预算、故障和时间信息。
import com.example.smartmall.knowledge.domain.KnowledgeIndexJobSummary;
// 引入 ApiException：统一业务错误与对外错误码。
import com.example.smartmall.shared.error.ApiException;
// 引入 ErrorCode：统一业务错误与对外错误码。
import com.example.smartmall.shared.error.ErrorCode;
// 引入 List：集合、可选值及数据校验。
import java.util.List;
// 引入 Optional：集合、可选值及数据校验。
import java.util.Optional;
// 引入 Set：集合、可选值及数据校验。
import java.util.Set;
// 引入 *：UTC 时间、时长和租约截止时间计算。
import java.time.*;
// 引入 *：文件模块共享测试与业务类型。
import com.example.smartmall.shared.security.*;
// 引入 TraceIdGenerator：请求追踪标识读取与生成。
import com.example.smartmall.shared.trace.TraceIdGenerator;
// 引入 ParameterizedTest：JUnit 测试生命周期与场景标记。
import org.junit.jupiter.params.ParameterizedTest;
// 引入 ValueSource：JUnit 测试生命周期与场景标记。
import org.junit.jupiter.params.provider.ValueSource;
// 引入 BeforeEach：JUnit 测试生命周期与场景标记。
import org.junit.jupiter.api.BeforeEach;
// 引入 Test：JUnit 测试生命周期与场景标记。
import org.junit.jupiter.api.Test;

// 验证规范化任务查询条件，基于当前权限提供分页、详情和带比较更新的人工重试的正常路径、边界与失败保护。
class KnowledgeIndexJobQueryServiceTests {

    // 创建 repository 的模拟依赖，用于限定外部交互和故障。
    private final KnowledgeIndexJobRepository repository = mock(KnowledgeIndexJobRepository.class);
    // 创建 principals 的模拟依赖，用于限定外部交互和故障。
    private final CurrentPrincipalProvider principals = mock(CurrentPrincipalProvider.class);
    // 计算并保存 now（当前 UTC 时间）：校验请求或文件内容并转换为业务可用的数据结构。
    private final Instant now = Instant.parse("2026-10-28T12:00:00.123456Z");
    // 声明或接收 service：当前接口依赖的业务服务。
    private KnowledgeIndexJobQueryService service;

    // 每个测试前建立本场景独立初始状态。
    @BeforeEach
    // 为每个测试建立互相隔离的模拟依赖和有效默认样本。
    void setUp() {
        // 更新 service（当前接口依赖的业务服务）为KnowledgeIndexJobQueryService 数据。
        service = new KnowledgeIndexJobQueryService(repository, principals, new TraceIdGenerator(), Clock.fixed(now, ZoneOffset.UTC));
        // 模拟 读取当前线程中的登录身份，可缺失时由调用方拒绝继续；本场景返回 Optional.of(new CurrentPrincipal(7, Set.of(), Set.of()))。
        when(principals.current()).thenReturn(Optional.of(new CurrentPrincipal(7, Set.of(), Set.of())));
        // 模拟 检查当前用户是否具备知识索引任务管理权限；本场景返回 成立。
        when(repository.mayManage(7)).thenReturn(true);
        // 模拟 根据业务可见性与可选条件查询总数和一页数据。
        when(repository.findPage(org.mockito.ArgumentMatchers.any()))
                // 设置上述模拟调用的返回值、失败或阶段回调，用于验证当前业务分支。
                .thenReturn(new KnowledgeIndexJobPage(List.of(), 0, 1, 20));
    }

    // 标记独立业务场景测试。
    @Test
    // 测试 retryUsesShortReadCommittedWriteTransaction：入口使用有界 READ_COMMITTED 短事务。
    void retryUsesShortReadCommittedWriteTransaction() throws Exception {
        // 计算并保存 transaction（事务配置）：通过反射读取指定业务入口，以核对事务边界注解。
        var transaction = KnowledgeIndexJobQueryService.class.getMethod("retry", String.class)
                // 为当前构造或调用提供事务配置、反射读取的注解。
                .getAnnotation(org.springframework.transaction.annotation.Transactional.class);
        // 检查事务配置，下方断言限定预期状态或数据。
        assertThat(transaction).isNotNull();
        // 检查transaction.readOnly()（事务配置），下方断言限定预期状态或数据。
        assertThat(transaction.readOnly()).isFalse();
        // 检查transaction.propagation()（事务配置），下方断言限定预期状态或数据。
        assertThat(transaction.propagation())
                // 断言实际值精确等于 org.springframework.transaction.annotation.Propagation.REQUIRES_NEW（事务配置、反射读取的注解）。
                .isEqualTo(org.springframework.transaction.annotation.Propagation.REQUIRES_NEW);
        // 检查transaction.isolation()（事务配置），下方断言限定预期状态或数据。
        assertThat(transaction.isolation())
                // 断言实际值精确等于 org.springframework.transaction.annotation.Isolation.READ_COMMITTED（事务配置、反射读取的注解）。
                .isEqualTo(org.springframework.transaction.annotation.Isolation.READ_COMMITTED);
        // 检查事务配置的执行超时约束；要求精确等于 5。
        assertThat(transaction.timeout()).isEqualTo(5);
    }

    // 标记独立业务场景测试。
    @Test
    // 测试 normalizesSupportedFiltersAndUsesBoundedDefaults：查询或后台处理数量始终有界。
    void normalizesSupportedFiltersAndUsesBoundedDefaults() {
        // 按已校验的范围和分页边界返回业务列表。
        service.list("88142002", " retry_wait ", "write_es", null, "50");

        // 确认发生预期调用：根据业务可见性与可选条件查询总数和一页数据。
        verify(repository).findPage(new KnowledgeIndexJobQuery(
                // 提供固定测试任务或版本标识、流水线状态和有界分页参数。
                88142002L, "RETRY_WAIT", "WRITE_ES", 1, 50));
    }

    // 标记独立业务场景测试。
    @Test
    // 测试 rejectsUnknownStatusStageAndOutOfRangePageSize：非法输入或不允许的状态不会进入后续写入。
    void rejectsUnknownStatusStageAndOutOfRangePageSize() {
        // 执行应失败的业务动作，断言其异常类型和稳定错误分类。
        assertThatThrownBy(() -> service.list(null, "UNKNOWN", null, null, null))
                // 断言异常或对象类型为 ApiException.class。
                .isInstanceOf(ApiException.class)
                // 对返回对象执行更细的业务断言 error -> assertThat(((ApiException) error).errorCode(（稳定失败分类、稳定业务错误码）。
                .satisfies(error -> assertThat(((ApiException) error).errorCode())
                        // 断言实际值精确等于 ErrorCode.VALIDATION_FAILED。
                        .isEqualTo(ErrorCode.VALIDATION_FAILED));
        // 执行应失败的业务动作，断言其异常类型和稳定错误分类。
        assertThatThrownBy(() -> service.list(null, null, "INDEXING", null, null))
                // 断言异常或对象类型为 ApiException.class。
                .isInstanceOf(ApiException.class);
        // 执行应失败的业务动作，断言其异常类型和稳定错误分类。
        assertThatThrownBy(() -> service.list(null, null, null, "0", null))
                // 断言异常或对象类型为 ApiException.class。
                .isInstanceOf(ApiException.class);
        // 执行应失败的业务动作，断言其异常类型和稳定错误分类。
        assertThatThrownBy(() -> service.list(null, null, null, null, "101"))
                // 断言异常或对象类型为 ApiException.class。
                .isInstanceOf(ApiException.class);
        // 确认绝不调用：检查当前用户是否具备知识索引任务管理权限。
        verify(repository, never()).mayManage(anyLong());
        // 确认绝不调用：根据业务可见性与可选条件查询总数和一页数据。
        verify(repository, never()).findPage(any());
    }

    // 测试 invalidStatusIsRejectedBeforeAuthorization：非法输入在触及后续业务副作用前被拒绝。
    @Test void invalidStatusIsRejectedBeforeAuthorization() {
        // 传入当前非法筛选或分页样本，要求在授权和仓储调用前拒绝。
        invalidList(null, "UNKNOWN", null, null, null);
    }
    // 测试 invalidStageIsRejectedBeforeAuthorization：非法输入在触及后续业务副作用前被拒绝。
    @Test void invalidStageIsRejectedBeforeAuthorization() {
        // 传入当前非法筛选或分页样本，要求在授权和仓储调用前拒绝。
        invalidList(null, null, "INDEXING", null, null);
    }
    // 测试 invalidPageIsRejectedBeforeAuthorization：非法输入在触及后续业务副作用前被拒绝。
    @Test void invalidPageIsRejectedBeforeAuthorization() {
        // 传入当前非法筛选或分页样本，要求在授权和仓储调用前拒绝。
        invalidList(null, null, null, "0", null);
    }
    // 测试 invalidSizeIsRejectedBeforeAuthorization：非法输入在触及后续业务副作用前被拒绝。
    @Test void invalidSizeIsRejectedBeforeAuthorization() {
        // 传入当前非法筛选或分页样本，要求在授权和仓储调用前拒绝。
        invalidList(null, null, null, null, "101");
    }
    // 测试 invalidVersionIdIsRejectedBeforeAuthorization：非法输入在触及后续业务副作用前被拒绝。
    @Test void invalidVersionIdIsRejectedBeforeAuthorization() {
        // 传入当前非法筛选或分页样本，要求在授权和仓储调用前拒绝。
        invalidList("0", null, null, null, null);
    }
    // 测试 invalidJobIdIsRejectedBeforeAuthorization：非法输入在触及后续业务副作用前被拒绝。
    @Test void invalidJobIdIsRejectedBeforeAuthorization() {
        // 执行本场景业务入口并核对指定错误码，确认失败不会伪装为成功。
        expectCode(() -> service.detail("0"), ErrorCode.VALIDATION_FAILED);
        // 执行本场景业务入口并核对指定错误码，确认失败不会伪装为成功。
        expectCode(() -> service.retry("0"), ErrorCode.VALIDATION_FAILED);
        // 确认绝不调用：检查当前用户是否具备知识索引任务管理权限。
        verify(repository, never()).mayManage(anyLong());
        // 确认绝不调用：按业务可见性读取指定索引任务详情。
        verify(repository, never()).findDetail(anyLong());
        // 确认绝不调用：读取可用于重试判定的任务状态和预算。
        verify(repository, never()).findRetryState(anyLong());
    }
    // 测试 missingDetailThenCurrentGrantRevocationIsDeniedNotNotFound：当前权限在处理中撤销时必须阻止结果泄露或成功提交。
    @Test void missingDetailThenCurrentGrantRevocationIsDeniedNotNotFound() {
        // 模拟 按业务可见性读取指定索引任务详情。
        when(repository.findDetail(1L)).thenAnswer(i -> {
            // 模拟 检查当前用户是否具备知识索引任务管理权限；本场景返回 不成立。
            when(repository.mayManage(7)).thenReturn(false);
            // 返回空值表示没有可确认的目标或提交结果，调用方必须按缺失分支处理。
            return null;
        }
        );
        // 执行本场景业务入口并核对指定错误码，确认失败不会伪装为成功。
        expectCode(() -> service.detail("1"), ErrorCode.ACCESS_DENIED);
    }
    // 测试 invalidList：非法输入在触及后续业务副作用前被拒绝。
    private void invalidList(String versionId, String status, String stage, String page, String size) {
        // 执行本场景业务入口并核对指定错误码，确认失败不会伪装为成功。
        expectCode(() -> service.list(versionId, status, stage, page, size), ErrorCode.VALIDATION_FAILED);
        // 确认绝不调用：检查当前用户是否具备知识索引任务管理权限。
        verify(repository, never()).mayManage(anyLong());
        // 确认绝不调用：根据业务可见性与可选条件查询总数和一页数据。
        verify(repository, never()).findPage(any());
    }

    // 标记独立业务场景测试。
    @Test
    // 测试 acceptsRetryAndReturnsRetryWait：重试幂等性、退避时刻或允许条件符合约定。
    void acceptsRetryAndReturnsRetryWait() {
        // 模拟 读取可用于重试判定的任务状态和预算。
        when(repository.findRetryState(88146004L)).thenReturn(
                // 提供当前测试或业务映射需要的具体数据样本：决定任务是否可重试的状态与预算快照。
                new KnowledgeIndexJobRetryState("FAILED", 1, 3));
        // 模拟 仅在预期计数和可重试状态匹配时安排下次执行。
        when(repository.scheduleRetry(org.mockito.ArgumentMatchers.eq(88146004L),
                // 使用 ArgumentMatchers 的 eq 处理当前参数，结果用于本段业务约束校验。
                org.mockito.ArgumentMatchers.eq(1),
                // 使用 ArgumentMatchers 的 any 处理当前参数，结果用于本段业务约束校验。
                org.mockito.ArgumentMatchers.any())).thenReturn(true);

        // 计算并保存 result（本次处理结果）：检查当前权限和失败任务预算后安排一次带审计的人工重试。
        var result = service.retry("88146004");

        // 检查本次处理结果的索引任务标识；要求精确等于 88146004L。
        assertThat(result.jobId()).isEqualTo(88146004L);
        // 检查本次处理结果的业务状态；要求精确等于 "RETRY_WAIT"。
        assertThat(result.status()).isEqualTo("RETRY_WAIT");
        // 检查本次处理结果的允许下次重试的时间；要求精确等于 LocalDateTime.ofInstant(now, ZoneOffset.UTC).withNano(123000000).plusSeconds(60)（当前 UTC 时间）。
        assertThat(result.nextRetryAt()).isEqualTo(LocalDateTime.ofInstant(now, ZoneOffset.UTC).withNano(123000000).plusSeconds(60));
        // 确认发生预期调用：记录人工重试的当前用户、重试次数和下次执行时间。
        verify(repository).auditRetry(eq(7L), anyString(), eq(88146004L), eq(2), eq(result.nextRetryAt()));
    }

    // 标记独立业务场景测试。
    @Test
    // 验证已有索引任务详情返回实际持久化事实。
    void returnsDetailForAnExistingJob() {
        // 建立 expected（预期校验值）：索引任务阶段、进度、重试预算、故障和时间信息。
        var expected = new KnowledgeIndexJobSummary(
                // 提供固定测试任务或版本标识、流水线状态和有界分页参数。
                88146004L, "KB-QUERY-IT-004", 88042002L, "PARSE", "FAILED",
                // 声明 1，承载当前方法或结果结构的对应业务数据。
                20, 1, 3, "DOCUMENT_PARSE_FAILED", "Unable to parse document",
                // 声明 null，承载当前方法或结果结构的对应业务数据。
                null, null, null, null);
        // 模拟 按业务可见性读取指定索引任务详情；本场景返回 预期校验值。
        when(repository.findDetail(88146004L)).thenReturn(expected);

        // 检查当前接口依赖的业务服务中的查询详情；要求精确等于 预期校验值。
        assertThat(service.detail("88146004")).isEqualTo(expected);
    }

    // 标记独立业务场景测试。
    @Test
    // 测试 rejectsDetailWhenJobDoesNotExist：非法输入或不允许的状态不会进入后续写入。
    void rejectsDetailWhenJobDoesNotExist() {
        // 模拟 按业务可见性读取指定索引任务详情；本场景返回 空值。
        when(repository.findDetail(88146004L)).thenReturn(null);

        // 执行应失败的业务动作，断言其异常类型和稳定错误分类。
        assertThatThrownBy(() -> service.detail("88146004"))
                // 断言异常或对象类型为 ApiException.class。
                .isInstanceOf(ApiException.class)
                // 对返回对象执行更细的业务断言 error -> assertThat(((ApiException) error).errorCode(（稳定失败分类、稳定业务错误码）。
                .satisfies(error -> assertThat(((ApiException) error).errorCode())
                        // 断言实际值精确等于 ErrorCode.RESOURCE_NOT_FOUND。
                        .isEqualTo(ErrorCode.RESOURCE_NOT_FOUND));
    }

    // 标记独立业务场景测试。
    @Test
    // 测试 rejectsRetryWhenDatabaseCasDoesNotMatch：非法输入或不允许的状态不会进入后续写入。
    void rejectsRetryWhenDatabaseCasDoesNotMatch() {
        // 模拟 读取可用于重试判定的任务状态和预算。
        when(repository.findRetryState(88146004L)).thenReturn(
                // 提供当前测试或业务映射需要的具体数据样本：决定任务是否可重试的状态与预算快照。
                new KnowledgeIndexJobRetryState("FAILED", 1, 3));
        // 模拟 仅在预期计数和可重试状态匹配时安排下次执行。
        when(repository.scheduleRetry(org.mockito.ArgumentMatchers.anyLong(),
                // 使用 ArgumentMatchers 的 anyInt 处理当前参数，结果用于本段业务约束校验。
                org.mockito.ArgumentMatchers.anyInt(),
                // 使用 ArgumentMatchers 的 any 处理当前参数，结果用于本段业务约束校验。
                org.mockito.ArgumentMatchers.any())).thenReturn(false);

        // 执行应失败的业务动作，断言其异常类型和稳定错误分类。
        assertThatThrownBy(() -> service.retry("88146004"))
                // 断言异常或对象类型为 ApiException.class。
                .isInstanceOf(ApiException.class)
                // 对返回对象执行更细的业务断言 error -> assertThat(((ApiException) error).errorCode(（稳定失败分类、稳定业务错误码）。
                .satisfies(error -> assertThat(((ApiException) error).errorCode())
                        // 断言实际值精确等于 ErrorCode.STATE_CONFLICT。
                        .isEqualTo(ErrorCode.STATE_CONFLICT));
    }

    // 测试 rejectsMissingPrincipalBeforeAnyDatabaseLookup：非法输入或不允许的状态不会进入后续写入。
    @Test void rejectsMissingPrincipalBeforeAnyDatabaseLookup() {
        // 模拟 读取当前线程中的登录身份，可缺失时由调用方拒绝继续；本场景返回 Optional.empty()。
        when(principals.current()).thenReturn(Optional.empty());
        // 执行本场景业务入口并核对指定错误码，确认失败不会伪装为成功。
        expectCode(() -> service.list(null, null, null, null, null), ErrorCode.UNAUTHORIZED);
        // 确认绝不调用：检查当前用户是否具备知识索引任务管理权限。
        verify(repository, never()).mayManage(anyLong());
    }

    // 测试 rejectsCurrentPermissionRevocationForAllOperations：当前权限在处理中撤销时必须阻止结果泄露或成功提交。
    @Test void rejectsCurrentPermissionRevocationForAllOperations() {
        // 模拟 检查当前用户是否具备知识索引任务管理权限；本场景返回 不成立。
        when(repository.mayManage(7)).thenReturn(false);
        // 执行本场景业务入口并核对指定错误码，确认失败不会伪装为成功。
        expectCode(() -> service.list(null, null, null, null, null), ErrorCode.ACCESS_DENIED);
        // 执行本场景业务入口并核对指定错误码，确认失败不会伪装为成功。
        expectCode(() -> service.detail("1"), ErrorCode.ACCESS_DENIED);
        // 执行本场景业务入口并核对指定错误码，确认失败不会伪装为成功。
        expectCode(() -> service.retry("1"), ErrorCode.ACCESS_DENIED);
        // 确认绝不调用：按业务可见性读取指定索引任务详情。
        verify(repository, never()).findDetail(anyLong());
        // 确认绝不调用：读取可用于重试判定的任务状态和预算。
        verify(repository, never()).findRetryState(anyLong());
    }

    // 使用多组输入重复验证同一业务约束。
    @ParameterizedTest @ValueSource(strings={"0", "-1", "9223372036854775808", "18446744073709551615"})
    // 测试 rejectsIdsOutsidePositiveSignedLongRange：非法输入或不允许的状态不会进入后续写入。
    void rejectsIdsOutsidePositiveSignedLongRange(String id) {
        // 执行本场景业务入口并核对指定错误码，确认失败不会伪装为成功。
        expectCode(() -> service.list(id, null, null, null, null), ErrorCode.VALIDATION_FAILED);
        // 执行本场景业务入口并核对指定错误码，确认失败不会伪装为成功。
        expectCode(() -> service.detail(id), ErrorCode.VALIDATION_FAILED);
        // 执行本场景业务入口并核对指定错误码，确认失败不会伪装为成功。
        expectCode(() -> service.retry(id), ErrorCode.VALIDATION_FAILED);
        // 确认绝不调用：按业务可见性读取指定索引任务详情。
        verify(repository, never()).findDetail(anyLong());
        // 确认绝不调用：读取可用于重试判定的任务状态和预算。
        verify(repository, never()).findRetryState(anyLong());
        // 确认绝不调用：根据业务可见性与可选条件查询总数和一页数据。
        verify(repository, never()).findPage(any());
    }

    // 验证标识解析接受所支持的最大正 long 值。
    @Test void acceptsMaximumSupportedId() {
        // 按已校验的范围和分页边界返回业务列表。
        service.list("9223372036854775807", null, null, null, null);
        // 确认发生预期调用：根据业务可见性与可选条件查询总数和一页数据。
        verify(repository).findPage(new KnowledgeIndexJobQuery(Long.MAX_VALUE,null,null,1,20));
    }

    // 测试 missingRetryTargetIsNotFound：重试幂等性、退避时刻或允许条件符合约定。
    @Test void missingRetryTargetIsNotFound() {
        // 执行本场景业务入口并核对指定错误码，确认失败不会伪装为成功。
        expectCode(() -> service.retry("1"), ErrorCode.RESOURCE_NOT_FOUND);
        // 确认绝不调用：仅在预期计数和可重试状态匹配时安排下次执行。
        verify(repository, never()).scheduleRetry(anyLong(), anyInt(), any());
    }

    // 测试 permissionRevokedAfterCasPreventsAudit：审计写入与实际权限和业务变更保持一致。
    @Test void permissionRevokedAfterCasPreventsAudit() {
        // 模拟 读取可用于重试判定的任务状态和预算；本场景返回 决定任务是否可重试的状态与预算快照。
        when(repository.findRetryState(1)).thenReturn(new KnowledgeIndexJobRetryState("FAILED",1,3));
        // 模拟 仅在预期计数和可重试状态匹配时安排下次执行；本场景返回 成立。
        when(repository.scheduleRetry(eq(1L),eq(1),any())).thenReturn(true);
        // 模拟 检查当前用户是否具备知识索引任务管理权限；本场景返回 true,false。
        when(repository.mayManage(7)).thenReturn(true,false);
        // 执行本场景业务入口并核对指定错误码，确认失败不会伪装为成功。
        expectCode(() -> service.retry("1"), ErrorCode.ACCESS_DENIED);
        // 确认绝不调用：记录人工重试的当前用户、重试次数和下次执行时间。
        verify(repository, never()).auditRetry(anyLong(),anyString(),anyLong(),anyInt(),any());
    }

    // 测试 auditFailureIsSanitizedAndPropagatedForTransactionRollback：事务失败时不留下部分完成的状态。
    @Test void auditFailureIsSanitizedAndPropagatedForTransactionRollback() {
        // 模拟 读取可用于重试判定的任务状态和预算；本场景返回 决定任务是否可重试的状态与预算快照。
        when(repository.findRetryState(1)).thenReturn(new KnowledgeIndexJobRetryState("FAILED",1,3));
        // 模拟 仅在预期计数和可重试状态匹配时安排下次执行；本场景返回 成立。
        when(repository.scheduleRetry(eq(1L),eq(1),any())).thenReturn(true);
        // 模拟 dao的 DataAccessResourceFailureException 调用。
        doThrow(new org.springframework.dao.DataAccessResourceFailureException("private SQL detail"))
                // 注入当前依赖的失败或回调，覆盖下面的恢复与错误边界。
                .when(repository).auditRetry(anyLong(),anyString(),anyLong(),anyInt(),any());
        // 执行本场景业务入口并核对指定错误码，确认失败不会伪装为成功。
        expectCode(() -> service.retry("1"), ErrorCode.DEPENDENCY_UNAVAILABLE);
    }

    // 测试 currentAuthorizationDatabaseFailureIsSanitized：故障保持明确错误与可恢复状态。
    @Test void currentAuthorizationDatabaseFailureIsSanitized() {
        // 模拟 检查当前用户是否具备知识索引任务管理权限；本场景注入依赖失败。
        when(repository.mayManage(7)).thenThrow(new org.springframework.dao.DataAccessResourceFailureException("private SQL detail"));
        // 执行本场景业务入口并核对指定错误码，确认失败不会伪装为成功。
        expectCode(() -> service.list(null,null,null,null,null), ErrorCode.DEPENDENCY_UNAVAILABLE);
        // 执行本场景业务入口并核对指定错误码，确认失败不会伪装为成功。
        expectCode(() -> service.detail("1"), ErrorCode.DEPENDENCY_UNAVAILABLE);
        // 执行本场景业务入口并核对指定错误码，确认失败不会伪装为成功。
        expectCode(() -> service.retry("1"), ErrorCode.DEPENDENCY_UNAVAILABLE);
    }

    // 执行业务动作并核对稳定错误码。
    private void expectCode(org.assertj.core.api.ThrowableAssert.ThrowingCallable action, ErrorCode code) {
        // 执行应失败的业务动作，断言其异常类型和稳定错误分类。
        assertThatThrownBy(action).isInstanceOf(ApiException.class).satisfies(error -> {
            // 检查((ApiException)error).errorCode()（稳定失败分类、稳定业务错误码）；要求精确等于 业务编码或错误码。
            assertThat(((ApiException)error).errorCode()).isEqualTo(code);
            // 检查error.getMessage()（稳定失败分类），下方断言限定预期状态或数据。
            assertThat(error.getMessage()).doesNotContain("private SQL detail");
        }
        );
    }
}
