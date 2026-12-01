// 知识管理模块：模块边界。
package com.example.smartmall.knowledge;

// 引入 *：AssertJ 结果与异常断言。
import static org.assertj.core.api.Assertions.*;
// 引入 *：Mockito 依赖模拟与交互验证。
import static org.mockito.ArgumentMatchers.*;
// 引入 *：Mockito 依赖模拟与交互验证。
import static org.mockito.Mockito.*;

// 引入 KnowledgeVersionPublicationService：核实显式确认、当前发布权限、源版本及 ES 片段快照，再原子发布、回滚或停用知识版本。
import com.example.smartmall.knowledge.application.KnowledgeVersionPublicationService;
// 引入 *：知识模块领域模型与持久化端口。
import com.example.smartmall.knowledge.domain.*;
// 引入 *：文件模块共享测试与业务类型。
import com.example.smartmall.shared.error.*;
// 引入 KnowledgeVersionIndexVerificationPort：知识索引写入、验证和读别名协作端口。
import com.example.smartmall.shared.indexing.KnowledgeVersionIndexVerificationPort;
// 引入 CurrentPrincipal：当前用户身份与权限边界。
import com.example.smartmall.shared.security.CurrentPrincipal;
// 引入 TraceIdGenerator：请求追踪标识读取与生成。
import com.example.smartmall.shared.trace.TraceIdGenerator;
// 引入 *：UTC 时间、时长和租约截止时间计算。
import java.time.*;
// 引入 *：集合、可选值及数据校验。
import java.util.*;
// 引入 Test：JUnit 测试生命周期与场景标记。
import org.junit.jupiter.api.Test;
// 引入 BeforeEach：JUnit 测试生命周期与场景标记。
import org.junit.jupiter.api.BeforeEach;
// 引入 ParameterizedTest：JUnit 测试生命周期与场景标记。
import org.junit.jupiter.params.ParameterizedTest;
// 引入 ValueSource：JUnit 测试生命周期与场景标记。
import org.junit.jupiter.params.provider.ValueSource;

// 验证核实显式确认、当前发布权限、源版本及 ES 片段快照，再原子发布、回滚或停用知识版本的正常路径、边界与失败保护。
class KnowledgeVersionPublicationServiceTests {
    // 创建 repository 的模拟依赖，用于限定外部交互和故障。
    final KnowledgeVersionLifecycleRepository repository = mock(KnowledgeVersionLifecycleRepository.class);
    // 创建 verification 的模拟依赖，用于限定外部交互和故障。
    final KnowledgeVersionIndexVerificationPort verification = mock(KnowledgeVersionIndexVerificationPort.class);
    // 建立 actor（当前操作身份）：CurrentPrincipal 数据。
    final CurrentPrincipal actor = new CurrentPrincipal(7, Set.of("R6"), Set.of("knowledge:manage"));
    // 建立 service（当前接口依赖的业务服务）：KnowledgeVersionPublicationService 数据。
    final KnowledgeVersionPublicationService service = new KnowledgeVersionPublicationService(repository, verification,
            // 使用 Clock 的 fixed 处理当前参数，结果用于本段业务约束校验。
            Clock.fixed(Instant.parse("2026-10-19T05:00:00Z"), ZoneOffset.UTC), new TraceIdGenerator());

    // 测试 currentAuthority：当前有效授权必须优先于旧身份快照。
    @BeforeEach void currentAuthority() {
        // 模拟 按数据库实时有效用户、角色与权限读取知识发布角色；本场景返回 "PLATFORM_ADMIN"。
        when(repository.currentPublisherRole(7)).thenReturn("PLATFORM_ADMIN");
    }

    // 标记独立业务场景测试。
    @Test
    // 验证对 ES 片段完整性验证通过后才进入原子版本激活。
    void validatesEsBeforeAtomicActivation() {
        // 计算并保存 candidate（待处理候选快照）：candidate("INDEXING", 1)（待处理候选快照）。
        var candidate = candidate("INDEXING", 1);
        // 模拟 读取发布所需的版本、知识源乐观锁及已登记片段快照；本场景返回 Optional.of(candidate)（待处理候选快照）。
        when(repository.findPublication(2)).thenReturn(Optional.of(candidate));
        // 模拟 verification的 verify 调用；本场景返回 成立。
        when(verification.verify(eq("3"), eq("2"), eq(1), anyList())).thenReturn(true);
        // 核实确认、当前权限和 ES 内容后提交发布或回滚。
        service.publish(2, 4, actor, false, consent(2,4,"PUBLISH"));
        // 计算并保存 order（order）：inOrder(verification, repository)（持久化访问接口）。
        var order = inOrder(verification, repository);
        // 确认按顺序调用，确保本场景只发生预期副作用。
        order.verify(verification).verify(eq("3"), eq("2"), eq(1), anyList());
        // 确认按顺序调用：核对当前状态后激活目标记录。
        order.verify(repository).activate(eq(candidate), eq(4), eq(7L), anyString(), eq(false), any(), eq(consent(2,4,"PUBLISH")));
    }

    // 标记独立业务场景测试。
    @Test
    // 验证不完整或未到索引资格的版本不能发起 ES 核验或激活。
    void incompleteOrUnfinishedIndexCannotReachEsOrActivation() {
        // 模拟 读取发布所需的版本、知识源乐观锁及已登记片段快照；本场景返回 Optional.of(candidate("INDEXING", 0))（待处理候选快照）。
        when(repository.findPublication(2)).thenReturn(Optional.of(candidate("INDEXING", 0)));
        // 执行本场景业务入口并核对指定错误码，确认失败不会伪装为成功。
        assertCode(() -> service.publish(2, 4, actor, false, consent(2,4,"PUBLISH")), ErrorCode.STATE_CONFLICT);
        // 确认被保护的依赖没有额外调用，失败路径不得产生后续副作用。
        verifyNoInteractions(verification);
        // 确认绝不调用：核对当前状态后激活目标记录。
        verify(repository, never()).activate(any(), anyInt(), anyLong(), anyString(), anyBoolean(), any(), any());
    }

    // 标记独立业务场景测试。
    @Test
    // 验证预期知识源版本已经过期时不调用 ES。
    void staleSourceVersionStopsBeforeEsRequest() {
        // 模拟 读取发布所需的版本、知识源乐观锁及已登记片段快照；本场景返回 Optional.of(candidate("INDEXING", 1))（待处理候选快照）。
        when(repository.findPublication(2)).thenReturn(Optional.of(candidate("INDEXING", 1)));
        // 执行本场景业务入口并核对指定错误码，确认失败不会伪装为成功。
        assertCode(() -> service.publish(2, 3, actor, false, consent(2,3,"PUBLISH")), ErrorCode.STATE_CONFLICT);
        // 确认被保护的依赖没有额外调用，失败路径不得产生后续副作用。
        verifyNoInteractions(verification);
    }

    // 标记独立业务场景测试。
    @Test
    // 测试 invalidReadBackCannotActivate：非法输入在触及后续业务副作用前被拒绝。
    void invalidReadBackCannotActivate() {
        // 模拟 读取发布所需的版本、知识源乐观锁及已登记片段快照；本场景返回 Optional.of(candidate("INDEXING", 1))（待处理候选快照）。
        when(repository.findPublication(2)).thenReturn(Optional.of(candidate("INDEXING", 1)));
        // 模拟 verification的 verify 调用；本场景返回 不成立。
        when(verification.verify(anyString(), anyString(), anyInt(), anyList())).thenReturn(false);
        // 执行本场景业务入口并核对指定错误码，确认失败不会伪装为成功。
        assertCode(() -> service.publish(2, 4, actor, false, consent(2,4,"PUBLISH")), ErrorCode.STATE_CONFLICT);
        // 确认绝不调用：核对当前状态后激活目标记录。
        verify(repository, never()).activate(any(), anyInt(), anyLong(), anyString(), anyBoolean(), any(), any());
    }

    // 标记独立业务场景测试。
    @Test
    // 测试 esFailureIsUnavailableWithoutLeakingProviderDetails：依赖故障应返回稳定不可用错误且不伪造成功。
    void esFailureIsUnavailableWithoutLeakingProviderDetails() {
        // 模拟 读取发布所需的版本、知识源乐观锁及已登记片段快照；本场景返回 Optional.of(candidate("INDEXING", 1))（待处理候选快照）。
        when(repository.findPublication(2)).thenReturn(Optional.of(candidate("INDEXING", 1)));
        // 模拟 verification的 verify 调用。
        when(verification.verify(anyString(), anyString(), anyInt(), anyList()))
                // 设置上述模拟调用的返回值、失败或阶段回调，用于验证当前业务分支。
                .thenThrow(new IllegalStateException("sensitive upstream response"));
        // 执行应失败的业务动作，断言其异常类型和稳定错误分类。
        assertThatThrownBy(() -> service.publish(2, 4, actor, false, consent(2,4,"PUBLISH"))).isInstanceOf(ApiException.class)
                // 对返回对象执行更细的业务断言 error -> assertThat(((ApiException) error).errorCode()).isEqualTo(ErrorCode.DEPENDENCY_UNAVAILABLE（稳定失败分类、稳定业务错误码）。
                .satisfies(error -> assertThat(((ApiException) error).errorCode()).isEqualTo(ErrorCode.DEPENDENCY_UNAVAILABLE))
                // 断言对外错误消息不包含本场景注入的内部敏感诊断。
                .hasMessageNotContaining("sensitive").hasNoCause();
        // 确认绝不调用：核对当前状态后激活目标记录。
        verify(repository, never()).activate(any(), anyInt(), anyLong(), anyString(), anyBoolean(), any(), any());
    }

    // 标记独立业务场景测试。
    @Test
    // 测试 rollbackRequiresPreviouslyDisabledVerifiedVersion：事务失败时不留下部分完成的状态。
    void rollbackRequiresPreviouslyDisabledVerifiedVersion() {
        // 模拟 读取发布所需的版本、知识源乐观锁及已登记片段快照；本场景返回 Optional.of(candidate("DISABLED", 1))（待处理候选快照）。
        when(repository.findPublication(2)).thenReturn(Optional.of(candidate("DISABLED", 1)));
        // 模拟 verification的 verify 调用；本场景返回 成立。
        when(verification.verify(anyString(), anyString(), anyInt(), anyList())).thenReturn(true);
        // 核实确认、当前权限和 ES 内容后提交发布或回滚。
        service.publish(2, 4, actor, true, consent(2,4,"ROLLBACK"));
        // 确认发生预期调用：核对当前状态后激活目标记录。
        verify(repository).activate(any(), eq(4), eq(7L), anyString(), eq(true), any(), eq(consent(2,4,"ROLLBACK")));
    }

    // 标记独立业务场景测试。
    @Test
    // 验证停用知识版本只依赖数据库事务，无需 ES 可用。
    void disablingDoesNotDependOnEsAvailability() {
        // 模拟 读取发布所需的版本、知识源乐观锁及已登记片段快照；本场景返回 Optional.of(candidate("ACTIVE", 1))（待处理候选快照）。
        when(repository.findPublication(2)).thenReturn(Optional.of(candidate("ACTIVE", 1)));
        // 核实显式确认、当前权限及乐观锁后停用生效版本。
        service.disable(2, 4, actor, consent(2,4,"DISABLE"));
        // 确认发生预期调用：核实显式确认、当前权限及乐观锁后停用生效版本。
        verify(repository).disable(eq(2L), eq(4), eq(7L), anyString(), any(), eq(consent(2,4,"DISABLE")));
        // 确认被保护的依赖没有额外调用，失败路径不得产生后续副作用。
        verifyNoInteractions(verification);
    }

    // 使用多组输入重复验证同一业务约束。
    @ParameterizedTest @ValueSource(strings={"publish","rollback","disable"})
    // 测试 cachedPrincipalCannotReplaceCurrentPublicationAuthority：当前有效授权必须优先于旧身份快照。
    void cachedPrincipalCannotReplaceCurrentPublicationAuthority(String operation) {
        // 模拟 按数据库实时有效用户、角色与权限读取知识发布角色；本场景返回 空值。
        when(repository.currentPublisherRole(7)).thenReturn(null);
        // 执行本场景业务入口并核对指定错误码，确认失败不会伪装为成功。
        assertCode(() -> act(operation,actor),ErrorCode.ACCESS_DENIED);
        // 确认被保护的依赖没有额外调用，失败路径不得产生后续副作用。
        verifyNoInteractions(verification);
        // 确认绝不调用：读取发布所需的版本、知识源乐观锁及已登记片段快照。
        verify(repository,never()).findPublication(anyLong());
    }

    // 验证版本发布缺少有效用户身份时要求重新认证。
    @Test void missingActorRequiresAuthentication() {
        // 执行本场景业务入口并核对指定错误码，确认失败不会伪装为成功。
        assertCode(() -> act("publish",null),ErrorCode.UNAUTHORIZED);
        // 确认被保护的依赖没有额外调用，失败路径不得产生后续副作用。
        verifyNoInteractions(verification);
    }

    // 测试 authorizationDatabaseFailureIsSanitized：故障保持明确错误与可恢复状态。
    @Test void authorizationDatabaseFailureIsSanitized() {
        // 模拟 按数据库实时有效用户、角色与权限读取知识发布角色；本场景注入依赖失败。
        when(repository.currentPublisherRole(7)).thenThrow(new org.springframework.dao.DataAccessResourceFailureException("private SQL details"));
        // 执行应失败的业务动作，断言其异常类型和稳定错误分类。
        assertThatThrownBy(() -> act("publish",actor)).isInstanceOf(ApiException.class)
                // 对返回对象执行更细的业务断言 e -> assertThat(((ApiException)e).errorCode()).isEqualTo(ErrorCode.DEPENDENCY_UNAVAILABLE（稳定业务错误码）。
                .satisfies(e -> assertThat(((ApiException)e).errorCode()).isEqualTo(ErrorCode.DEPENDENCY_UNAVAILABLE))
                // 断言对外错误消息不包含本场景注入的内部敏感诊断。
                .hasMessageNotContaining("private").hasNoCause();
    }

    // 使用多组输入重复验证同一业务约束。
    @ParameterizedTest @ValueSource(strings={"publish","disable"})
    // 测试 finalTransactionFailuresAreSanitized：故障保持明确错误与可恢复状态。
    void finalTransactionFailuresAreSanitized(String operation) {
        // 模拟 读取发布所需的版本、知识源乐观锁及已登记片段快照；本场景返回 Optional.of(candidate("INDEXING",1))（待处理候选快照）。
        when(repository.findPublication(2)).thenReturn(Optional.of(candidate("INDEXING",1)));
        // 模拟 verification的 verify 调用；本场景返回 成立。
        when(verification.verify(anyString(),anyString(),anyInt(),anyList())).thenReturn(true);
        // 建立 failure（捕获的失败）：DataAccessResourceFailureException 数据。
        var failure=new org.springframework.dao.DataAccessResourceFailureException("private audit SQL");
        // 模拟 核对当前状态后激活目标记录；本场景注入依赖失败。
        when(repository.activate(any(),anyInt(),anyLong(),anyString(),anyBoolean(),any(),any())).thenThrow(failure);
        // 模拟 核实显式确认、当前权限及乐观锁后停用生效版本；本场景注入依赖失败。
        when(repository.disable(anyLong(),anyInt(),anyLong(),anyString(),any(),any())).thenThrow(failure);
        // 执行应失败的业务动作，断言其异常类型和稳定错误分类。
        assertThatThrownBy(() -> act(operation,actor)).isInstanceOf(ApiException.class)
                // 对返回对象执行更细的业务断言 e -> assertThat(((ApiException)e).errorCode()).isEqualTo(ErrorCode.DEPENDENCY_UNAVAILABLE（稳定业务错误码）。
                .satisfies(e -> assertThat(((ApiException)e).errorCode()).isEqualTo(ErrorCode.DEPENDENCY_UNAVAILABLE))
                // 断言对外错误消息不包含本场景注入的内部敏感诊断。
                .hasMessageNotContaining("private").hasNoCause();
    }

    // 测试 rejectsSourceVersionThatCannotBeIncrementedWithinSupportedRange：非法输入或不允许的状态不会进入后续写入。
    @Test void rejectsSourceVersionThatCannotBeIncrementedWithinSupportedRange() {
        // 执行本场景业务入口并核对指定错误码，确认失败不会伪装为成功。
        assertCode(() -> service.publish(2,Integer.MAX_VALUE,actor,false,null),ErrorCode.VALIDATION_FAILED);
        // 执行本场景业务入口并核对指定错误码，确认失败不会伪装为成功。
        assertCode(() -> service.disable(2,Integer.MAX_VALUE,actor,null),ErrorCode.VALIDATION_FAILED);
        // 确认被保护的依赖没有额外调用，失败路径不得产生后续副作用。
        verifyNoInteractions(verification);
    }

    // 使用多组输入重复验证同一业务约束。
    @ParameterizedTest @ValueSource(strings={"publish","rollback","disable"})
    // 测试 missingConfirmationCannotReachAuthorityOrStorage：当前有效授权必须优先于旧身份快照。
    void missingConfirmationCannotReachAuthorityOrStorage(String action){
        // 根据当前接口依赖的业务服务判断是否进入本分支（action.equals("disable"))assertCode(()->service.disable(2,4,actor,null),ErrorCode.VALIDATION_FAILED);）。
        if(action.equals("disable"))assertCode(()->service.disable(2,4,actor,null),ErrorCode.VALIDATION_FAILED);
        // 核对失败调用返回的稳定错误码。
        else assertCode(()->service.publish(2,4,actor,action.equals("rollback"),null),ErrorCode.VALIDATION_FAILED);
        // 确认被保护的依赖没有额外调用，失败路径不得产生后续副作用。
        verifyNoInteractions(verification);
        // 确认绝不调用：按数据库实时有效用户、角色与权限读取知识发布角色。
        verify(repository,never()).currentPublisherRole(anyLong());
    }
    // 使用多组输入重复验证同一业务约束。
    @ParameterizedTest @ValueSource(strings={"target","version","operation"})
    // 验证其他目标、源版本或操作的合法确认不能在本请求复用。
    void validConsentForDifferentRequestCannotBeReused(String mismatch){
        // 计算并保存 confirmation（绑定操作和目标的确认文本）：本次业务参数的组合结果。
        var confirmation=consent(mismatch.equals("target")?3:2,mismatch.equals("version")?5:4,mismatch.equals("operation")?"ROLLBACK":"PUBLISH");
        // 执行本场景业务入口并核对指定错误码，确认失败不会伪装为成功。
        assertCode(()->service.publish(2,4,actor,false,confirmation),ErrorCode.VALIDATION_FAILED);
        // 确认被保护的依赖没有额外调用，失败路径不得产生后续副作用。
        verifyNoInteractions(verification);
        // 确认绝不调用：按数据库实时有效用户、角色与权限读取知识发布角色。
        verify(repository,never()).currentPublisherRole(anyLong());
    }
    // 测试 invalidPublishVersionIdIsRejectedBeforeAuthorization：非法输入在触及后续业务副作用前被拒绝。
    @Test void invalidPublishVersionIdIsRejectedBeforeAuthorization() {
        // 执行本场景业务入口并核对指定错误码，确认失败不会伪装为成功。
        assertCode(() -> service.publish(0, 4, actor, false, consent(2, 4, "PUBLISH")), ErrorCode.VALIDATION_FAILED);
        // 确认绝不调用：按数据库实时有效用户、角色与权限读取知识发布角色。
        verify(repository, never()).currentPublisherRole(anyLong());
        // 确认绝不调用：读取发布所需的版本、知识源乐观锁及已登记片段快照。
        verify(repository, never()).findPublication(anyLong());
    }
    // 测试 missingPublishThenCurrentGrantRevocationIsDeniedNotNotFound：当前权限在处理中撤销时必须阻止结果泄露或成功提交。
    @Test void missingPublishThenCurrentGrantRevocationIsDeniedNotNotFound() {
        // 建立 after（操作后快照）：线程可见的测试状态标记。
        var after = new java.util.concurrent.atomic.AtomicBoolean();
        // 模拟 读取发布所需的版本、知识源乐观锁及已登记片段快照；按当前测试回调模拟处理中状态变化。
        when(repository.findPublication(2)).thenAnswer(i -> { after.set(true); return Optional.empty(); });
        // 模拟 按数据库实时有效用户、角色与权限读取知识发布角色；按当前测试回调模拟处理中状态变化。
        when(repository.currentPublisherRole(7)).thenAnswer(i -> after.get() ? null : "PLATFORM_ADMIN");
        // 执行本场景业务入口并核对指定错误码，确认失败不会伪装为成功。
        assertCode(() -> service.publish(2, 4, actor, false, consent(2, 4, "PUBLISH")), ErrorCode.ACCESS_DENIED);
        // 确认被保护的依赖没有额外调用，失败路径不得产生后续副作用。
        verifyNoInteractions(verification);
        // 确认绝不调用：核对当前状态后激活目标记录。
        verify(repository, never()).activate(any(), anyInt(), anyLong(), anyString(), anyBoolean(), any(), any());
    }
    // 测试 missingRollbackThenCurrentGrantRevocationIsDeniedNotNotFound：当前权限在处理中撤销时必须阻止结果泄露或成功提交。
    @Test void missingRollbackThenCurrentGrantRevocationIsDeniedNotNotFound() {
        // 建立 after（操作后快照）：线程可见的测试状态标记。
        var after = new java.util.concurrent.atomic.AtomicBoolean();
        // 模拟 读取发布所需的版本、知识源乐观锁及已登记片段快照；按当前测试回调模拟处理中状态变化。
        when(repository.findPublication(2)).thenAnswer(i -> { after.set(true); return Optional.empty(); });
        // 模拟 按数据库实时有效用户、角色与权限读取知识发布角色；按当前测试回调模拟处理中状态变化。
        when(repository.currentPublisherRole(7)).thenAnswer(i -> after.get() ? null : "PLATFORM_ADMIN");
        // 执行本场景业务入口并核对指定错误码，确认失败不会伪装为成功。
        assertCode(() -> service.publish(2, 4, actor, true, consent(2, 4, "ROLLBACK")), ErrorCode.ACCESS_DENIED);
        // 确认被保护的依赖没有额外调用，失败路径不得产生后续副作用。
        verifyNoInteractions(verification);
        // 确认绝不调用：核对当前状态后激活目标记录。
        verify(repository, never()).activate(any(), anyInt(), anyLong(), anyString(), anyBoolean(), any(), any());
    }
    // 测试 foundPublishThenCurrentGrantRevocationWithholdsEs：当前权限在处理中撤销时必须阻止结果泄露或成功提交。
    @Test void foundPublishThenCurrentGrantRevocationWithholdsEs() {
        // 建立 after（操作后快照）：线程可见的测试状态标记。
        var after = new java.util.concurrent.atomic.AtomicBoolean();
        // 模拟 读取发布所需的版本、知识源乐观锁及已登记片段快照；按当前测试回调模拟处理中状态变化。
        when(repository.findPublication(2)).thenAnswer(i -> { after.set(true); return Optional.of(candidate("INDEXING", 1)); });
        // 模拟 按数据库实时有效用户、角色与权限读取知识发布角色；按当前测试回调模拟处理中状态变化。
        when(repository.currentPublisherRole(7)).thenAnswer(i -> after.get() ? null : "PLATFORM_ADMIN");
        // 执行本场景业务入口并核对指定错误码，确认失败不会伪装为成功。
        assertCode(() -> service.publish(2, 4, actor, false, consent(2, 4, "PUBLISH")), ErrorCode.ACCESS_DENIED);
        // 确认被保护的依赖没有额外调用，失败路径不得产生后续副作用。
        verifyNoInteractions(verification);
        // 确认绝不调用：核对当前状态后激活目标记录。
        verify(repository, never()).activate(any(), anyInt(), anyLong(), anyString(), anyBoolean(), any(), any());
    }
    // 当前授权仍有效而目标缺失时返回原有未找到错误。
    @Test void missingPublishWhenStillAuthorizedIsNotFound() {
        // 模拟 读取发布所需的版本、知识源乐观锁及已登记片段快照；本场景返回 Optional.empty()。
        when(repository.findPublication(2)).thenReturn(Optional.empty());
        // 执行本场景业务入口并核对指定错误码，确认失败不会伪装为成功。
        assertCode(() -> service.publish(2, 4, actor, false, consent(2, 4, "PUBLISH")), ErrorCode.RESOURCE_NOT_FOUND);
        // 确认被保护的依赖没有额外调用，失败路径不得产生后续副作用。
        verifyNoInteractions(verification);
        // 确认绝不调用：核对当前状态后激活目标记录。
        verify(repository, never()).activate(any(), anyInt(), anyLong(), anyString(), anyBoolean(), any(), any());
    }
    // 当前授权仍有效而目标缺失时返回原有未找到错误。
    @Test void missingRollbackWhenStillAuthorizedIsNotFound() {
        // 模拟 读取发布所需的版本、知识源乐观锁及已登记片段快照；本场景返回 Optional.empty()。
        when(repository.findPublication(2)).thenReturn(Optional.empty());
        // 执行本场景业务入口并核对指定错误码，确认失败不会伪装为成功。
        assertCode(() -> service.publish(2, 4, actor, true, consent(2, 4, "ROLLBACK")), ErrorCode.RESOURCE_NOT_FOUND);
        // 确认被保护的依赖没有额外调用，失败路径不得产生后续副作用。
        verifyNoInteractions(verification);
    }
    // 测试 publishLookupFailureIsSanitized：故障保持明确错误与可恢复状态。
    @Test void publishLookupFailureIsSanitized() {
        // 模拟 读取发布所需的版本、知识源乐观锁及已登记片段快照；本场景注入依赖失败。
        when(repository.findPublication(2)).thenThrow(new org.springframework.dao.DataAccessResourceFailureException("private SQL"));
        // 执行应失败的业务动作，断言其异常类型和稳定错误分类。
        assertThatThrownBy(() -> service.publish(2, 4, actor, false, consent(2, 4, "PUBLISH"))).isInstanceOf(ApiException.class)
                // 对返回对象执行更细的业务断言 e -> assertThat(((ApiException) e).errorCode()).isEqualTo(ErrorCode.DEPENDENCY_UNAVAILABLE（稳定业务错误码）。
                .satisfies(e -> assertThat(((ApiException) e).errorCode()).isEqualTo(ErrorCode.DEPENDENCY_UNAVAILABLE))
                // 断言对外错误消息不包含本场景注入的内部敏感诊断。
                .hasMessageNotContaining("private");
        // 确认被保护的依赖没有额外调用，失败路径不得产生后续副作用。
        verifyNoInteractions(verification);
    }
    // 测试 invalidDisableVersionIdIsRejectedBeforeAuthorization：非法输入在触及后续业务副作用前被拒绝。
    @Test void invalidDisableVersionIdIsRejectedBeforeAuthorization() {
        // 执行本场景业务入口并核对指定错误码，确认失败不会伪装为成功。
        assertCode(() -> service.disable(0, 4, actor, consent(2, 4, "DISABLE")), ErrorCode.VALIDATION_FAILED);
        // 确认绝不调用：按数据库实时有效用户、角色与权限读取知识发布角色。
        verify(repository, never()).currentPublisherRole(anyLong());
        // 确认绝不调用：读取发布所需的版本、知识源乐观锁及已登记片段快照。
        verify(repository, never()).findPublication(anyLong());
        // 确认绝不调用：核实显式确认、当前权限及乐观锁后停用生效版本。
        verify(repository, never()).disable(anyLong(), anyInt(), anyLong(), anyString(), any(), any());
    }
    // 测试 missingDisableThenCurrentGrantRevocationIsDeniedNotNotFound：当前权限在处理中撤销时必须阻止结果泄露或成功提交。
    @Test void missingDisableThenCurrentGrantRevocationIsDeniedNotNotFound() {
        // 建立 after（操作后快照）：线程可见的测试状态标记。
        var after = new java.util.concurrent.atomic.AtomicBoolean();
        // 模拟 读取发布所需的版本、知识源乐观锁及已登记片段快照；按当前测试回调模拟处理中状态变化。
        when(repository.findPublication(2)).thenAnswer(i -> { after.set(true); return Optional.empty(); });
        // 模拟 按数据库实时有效用户、角色与权限读取知识发布角色；按当前测试回调模拟处理中状态变化。
        when(repository.currentPublisherRole(7)).thenAnswer(i -> after.get() ? null : "PLATFORM_ADMIN");
        // 执行本场景业务入口并核对指定错误码，确认失败不会伪装为成功。
        assertCode(() -> service.disable(2, 4, actor, consent(2, 4, "DISABLE")), ErrorCode.ACCESS_DENIED);
        // 确认被保护的依赖没有额外调用，失败路径不得产生后续副作用。
        verifyNoInteractions(verification);
        // 确认绝不调用：核实显式确认、当前权限及乐观锁后停用生效版本。
        verify(repository, never()).disable(anyLong(), anyInt(), anyLong(), anyString(), any(), any());
    }
    // 测试 foundDisableThenCurrentGrantRevocationWithholdsWrite：当前权限在处理中撤销时必须阻止结果泄露或成功提交。
    @Test void foundDisableThenCurrentGrantRevocationWithholdsWrite() {
        // 建立 after（操作后快照）：线程可见的测试状态标记。
        var after = new java.util.concurrent.atomic.AtomicBoolean();
        // 模拟 读取发布所需的版本、知识源乐观锁及已登记片段快照；按当前测试回调模拟处理中状态变化。
        when(repository.findPublication(2)).thenAnswer(i -> { after.set(true); return Optional.of(candidate("ACTIVE", 1)); });
        // 模拟 按数据库实时有效用户、角色与权限读取知识发布角色；按当前测试回调模拟处理中状态变化。
        when(repository.currentPublisherRole(7)).thenAnswer(i -> after.get() ? null : "PLATFORM_ADMIN");
        // 执行本场景业务入口并核对指定错误码，确认失败不会伪装为成功。
        assertCode(() -> service.disable(2, 4, actor, consent(2, 4, "DISABLE")), ErrorCode.ACCESS_DENIED);
        // 确认被保护的依赖没有额外调用，失败路径不得产生后续副作用。
        verifyNoInteractions(verification);
        // 确认绝不调用：核实显式确认、当前权限及乐观锁后停用生效版本。
        verify(repository, never()).disable(anyLong(), anyInt(), anyLong(), anyString(), any(), any());
    }
    // 当前授权仍有效而目标缺失时返回原有未找到错误。
    @Test void missingDisableWhenStillAuthorizedIsNotFound() {
        // 模拟 读取发布所需的版本、知识源乐观锁及已登记片段快照；本场景返回 Optional.empty()。
        when(repository.findPublication(2)).thenReturn(Optional.empty());
        // 执行本场景业务入口并核对指定错误码，确认失败不会伪装为成功。
        assertCode(() -> service.disable(2, 4, actor, consent(2, 4, "DISABLE")), ErrorCode.RESOURCE_NOT_FOUND);
        // 确认被保护的依赖没有额外调用，失败路径不得产生后续副作用。
        verifyNoInteractions(verification);
        // 确认绝不调用：核实显式确认、当前权限及乐观锁后停用生效版本。
        verify(repository, never()).disable(anyLong(), anyInt(), anyLong(), anyString(), any(), any());
    }
    // 验证停用目标存在且当前授权有效时才调用生命周期写入。
    @Test void foundDisableWhenStillAuthorizedReachesRepository() {
        // 模拟 读取发布所需的版本、知识源乐观锁及已登记片段快照；本场景返回 Optional.of(candidate("ACTIVE", 1))（待处理候选快照）。
        when(repository.findPublication(2)).thenReturn(Optional.of(candidate("ACTIVE", 1)));
        // 核实显式确认、当前权限及乐观锁后停用生效版本。
        service.disable(2, 4, actor, consent(2, 4, "DISABLE"));
        // 确认发生预期调用：核实显式确认、当前权限及乐观锁后停用生效版本。
        verify(repository).disable(eq(2L), eq(4), eq(7L), anyString(), any(), eq(consent(2, 4, "DISABLE")));
        // 确认被保护的依赖没有额外调用，失败路径不得产生后续副作用。
        verifyNoInteractions(verification);
    }
    // 测试 disableLookupFailureIsSanitized：故障保持明确错误与可恢复状态。
    @Test void disableLookupFailureIsSanitized() {
        // 模拟 读取发布所需的版本、知识源乐观锁及已登记片段快照；本场景注入依赖失败。
        when(repository.findPublication(2)).thenThrow(new org.springframework.dao.DataAccessResourceFailureException("private SQL"));
        // 执行应失败的业务动作，断言其异常类型和稳定错误分类。
        assertThatThrownBy(() -> service.disable(2, 4, actor, consent(2, 4, "DISABLE"))).isInstanceOf(ApiException.class)
                // 对返回对象执行更细的业务断言 e -> assertThat(((ApiException) e).errorCode()).isEqualTo(ErrorCode.DEPENDENCY_UNAVAILABLE（稳定业务错误码）。
                .satisfies(e -> assertThat(((ApiException) e).errorCode()).isEqualTo(ErrorCode.DEPENDENCY_UNAVAILABLE))
                // 断言对外错误消息不包含本场景注入的内部敏感诊断。
                .hasMessageNotContaining("private");
        // 确认被保护的依赖没有额外调用，失败路径不得产生后续副作用。
        verifyNoInteractions(verification);
        // 确认绝不调用：核实显式确认、当前权限及乐观锁后停用生效版本。
        verify(repository, never()).disable(anyLong(), anyInt(), anyLong(), anyString(), any(), any());
    }
    // 测试 foundDisableThenAuthorizationLookupFailureIsSanitized：故障保持明确错误与可恢复状态。
    @Test void foundDisableThenAuthorizationLookupFailureIsSanitized() {
        // 建立 after（操作后快照）：线程可见的测试状态标记。
        var after = new java.util.concurrent.atomic.AtomicBoolean();
        // 模拟 读取发布所需的版本、知识源乐观锁及已登记片段快照；按当前测试回调模拟处理中状态变化。
        when(repository.findPublication(2)).thenAnswer(i -> { after.set(true); return Optional.of(candidate("ACTIVE", 1)); });
        // 模拟 按数据库实时有效用户、角色与权限读取知识发布角色。
        when(repository.currentPublisherRole(7)).thenAnswer(i -> {
            // 根据操作后快照判断是否进入本分支（after.get()）；条件触发则向上层传播本次失败，避免报告业务成功。
            if (after.get()) throw new org.springframework.dao.DataAccessResourceFailureException("private SQL");
            // 返回"PLATFORM_ADMIN"。
            return "PLATFORM_ADMIN";
        }
        );
        // 执行应失败的业务动作，断言其异常类型和稳定错误分类。
        assertThatThrownBy(() -> service.disable(2, 4, actor, consent(2, 4, "DISABLE"))).isInstanceOf(ApiException.class)
                // 对返回对象执行更细的业务断言 e -> assertThat(((ApiException) e).errorCode()).isEqualTo(ErrorCode.DEPENDENCY_UNAVAILABLE（稳定业务错误码）。
                .satisfies(e -> assertThat(((ApiException) e).errorCode()).isEqualTo(ErrorCode.DEPENDENCY_UNAVAILABLE))
                // 断言对外错误消息不包含本场景注入的内部敏感诊断。
                .hasMessageNotContaining("private");
        // 确认绝不调用：核实显式确认、当前权限及乐观锁后停用生效版本。
        verify(repository, never()).disable(anyLong(), anyInt(), anyLong(), anyString(), any(), any());
    }

    // 生成与本场景版本、源乐观锁和操作匹配的明确确认样本。
    private KnowledgeVersionActionConsent consent(long id,int sourceVersion,String action){
        // 计算并保存 op（op）：KnowledgeVersionActionConsent.Operation.valueOf(action)（业务或审计操作）。
        var op=KnowledgeVersionActionConsent.Operation.valueOf(action);
        // 返回KnowledgeVersionActionConsent 数据。
        return new KnowledgeVersionActionConsent(id,sourceVersion,op,op.text(id,sourceVersion),op==KnowledgeVersionActionConsent.Operation.ROLLBACK?"Synthetic verified rollback":null);
    }
    // 按当前测试参数执行对应创建或更新业务。
    private void act(String operation,CurrentPrincipal principal) {
        // 根据明确确认的版本操作判断是否进入本分支（operation.equals("disable"))service.disable(2,4,principal,consent(2,4,"DISABLE"));）。
        if(operation.equals("disable"))service.disable(2,4,principal,consent(2,4,"DISABLE"));
        // 核实确认、当前权限和 ES 内容后提交发布或回滚。
        else service.publish(2,4,principal,operation.equals("rollback"),consent(2,4,operation.toUpperCase(Locale.ROOT)));
    }

    // 构造带完整文件或发布身份的候选快照。
    private static KnowledgeVersionPublication candidate(String status, int indexVersion) {
        // 返回发布前核验所需的知识源、版本、索引版本及完整片段快照。
        return new KnowledgeVersionPublication(2, 3, 4, status, "ENABLED", indexVersion, 1,
                // 使用 List 的 of 处理当前参数，结果用于本段业务约束校验。
                List.of(new KnowledgeIndexedChunk(1, 1, 1, 4, "a".repeat(64), "2:1")));
    }

    // 核对失败调用返回的稳定错误码。
    private void assertCode(Runnable work, ErrorCode code) {
        // 执行应失败的业务动作，断言其异常类型和稳定错误分类。
        assertThatThrownBy(work::run).isInstanceOf(ApiException.class)
                // 对返回对象执行更细的业务断言 error -> assertThat(((ApiException) error).errorCode()).isEqualTo(code（稳定失败分类、稳定业务错误码、业务编码或错误码）。
                .satisfies(error -> assertThat(((ApiException) error).errorCode()).isEqualTo(code));
    }
}
