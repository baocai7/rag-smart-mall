// 知识管理模块：模块边界。
package com.example.smartmall.knowledge;

// 引入 assertThat：AssertJ 结果与异常断言。
import static org.assertj.core.api.Assertions.assertThat;
// 引入 assertThatThrownBy：AssertJ 结果与异常断言。
import static org.assertj.core.api.Assertions.assertThatThrownBy;
// 引入 doReturn：Mockito 依赖模拟与交互验证。
import static org.mockito.Mockito.doReturn;
// 引入 mock：Mockito 依赖模拟与交互验证。
import static org.mockito.Mockito.mock;
// 引入 never：Mockito 依赖模拟与交互验证。
import static org.mockito.Mockito.never;
// 引入 spy：Mockito 依赖模拟与交互验证。
import static org.mockito.Mockito.spy;
// 引入 times：Mockito 依赖模拟与交互验证。
import static org.mockito.Mockito.times;
// 引入 verify：Mockito 依赖模拟与交互验证。
import static org.mockito.Mockito.verify;

// 引入 KnowledgeIndexedChunk：ES 验证通过后写入 MySQL 的片段页码、token 和内容来源记录。
import com.example.smartmall.knowledge.domain.KnowledgeIndexedChunk;
// 引入 KnowledgeVersionActionConsent：把用户确认严格绑定到版本、知识源乐观锁版本和具体操作；回滚还需有效原因及可审计摘要。
import com.example.smartmall.knowledge.domain.KnowledgeVersionActionConsent;
// 引入 KnowledgeVersionPublication：发布前核验所需的知识源、版本、索引版本及完整片段快照。
import com.example.smartmall.knowledge.domain.KnowledgeVersionPublication;
// 引入 JdbcKnowledgeVersionLifecycleRepository：在当前发布权限和源乐观锁保护的短事务内切换唯一生效版本，并记录用户明确确认的审计。
import com.example.smartmall.knowledge.infrastructure.JdbcKnowledgeVersionLifecycleRepository;
// 引入 ApiException：统一业务错误与对外错误码。
import com.example.smartmall.shared.error.ApiException;
// 引入 ErrorCode：统一业务错误与对外错误码。
import com.example.smartmall.shared.error.ErrorCode;
// 引入 LocalDateTime：UTC 时间、时长和租约截止时间计算。
import java.time.LocalDateTime;
// 引入 Optional：集合、可选值及数据校验。
import java.util.Optional;
// 引入 AtomicBoolean：线程调度、心跳与并发控制。
import java.util.concurrent.atomic.AtomicBoolean;
// 引入 BeforeEach：JUnit 测试生命周期与场景标记。
import org.junit.jupiter.api.BeforeEach;
// 引入 Test：JUnit 测试生命周期与场景标记。
import org.junit.jupiter.api.Test;
// 引入 JdbcTemplate：参数化 SQL 执行与结果集映射。
import org.springframework.jdbc.core.JdbcTemplate;

// 验证在当前发布权限和源乐观锁保护的短事务内切换唯一生效版本，并记录用户明确确认的审计的正常路径、边界与失败保护。
class JdbcKnowledgeVersionLifecycleRepositoryTests {
    // 创建 jdbc 的模拟依赖，用于限定外部交互和故障。
    final JdbcTemplate jdbc = mock(JdbcTemplate.class);
    // 建立 repository（持久化访问接口）：spy(new JdbcKnowledgeVersionLifecycleRepository(jdbc))（JDBC 数据库访问器）。
    final JdbcKnowledgeVersionLifecycleRepository repository = spy(new JdbcKnowledgeVersionLifecycleRepository(jdbc));
    // 计算并保存 now（当前 UTC 时间）：校验请求或文件内容并转换为业务可用的数据结构。
    final LocalDateTime now = LocalDateTime.parse("2026-11-02T01:00:00");
    // 计算并保存 consent（用户对目标、操作及源版本的明确确认）：consent(9, 0)（用户对目标、操作及源版本的明确确认）。
    final KnowledgeVersionActionConsent consent = consent(9, 0);

    // 设置目标用户的当前发布角色。
    @BeforeEach void granted() {
        // 注入当前依赖的失败或回调，覆盖下面的恢复与错误边界。
        doReturn("PLATFORM_ADMIN").when(repository).currentPublisherRole(7L);
    }

    // 测试 missingDisableThenCurrentGrantRevocationIsDeniedNotNotFound：当前权限在处理中撤销时必须阻止结果泄露或成功提交。
    @Test void missingDisableThenCurrentGrantRevocationIsDeniedNotNotFound() {
        // 建立 after（操作后快照）：线程可见的测试状态标记。
        var after = new AtomicBoolean();
        // 模拟 ockito的 doAnswer 调用。
        org.mockito.Mockito.doAnswer(i -> { after.set(true); return Optional.empty(); }).when(repository).findPublication(9L);
        // 模拟 ockito的 doAnswer 调用。
        org.mockito.Mockito.doAnswer(i -> after.get() ? null : "PLATFORM_ADMIN").when(repository).currentPublisherRole(7L);
        // 执行本场景业务入口并核对指定错误码，确认失败不会伪装为成功。
        expect(() -> repository.disable(9, 0, 7, "trace", now, consent), ErrorCode.ACCESS_DENIED);
        // 确认按声明次数调用：按数据库实时有效用户、角色与权限读取知识发布角色。
        verify(repository, times(2)).currentPublisherRole(7L);
    }

    // 当前授权仍有效而目标缺失时返回原有未找到错误。
    @Test void missingDisableWhenStillAuthorizedIsNotFound() {
        // 模拟 ptional的 empty 调用。
        doReturn(Optional.empty()).when(repository).findPublication(9L);
        // 执行本场景业务入口并核对指定错误码，确认失败不会伪装为成功。
        expect(() -> repository.disable(9, 0, 7, "trace", now, consent), ErrorCode.RESOURCE_NOT_FOUND);
        // 确认按声明次数调用：按数据库实时有效用户、角色与权限读取知识发布角色。
        verify(repository, times(2)).currentPublisherRole(7L);
    }

    // 权限复核后仍保留原有目标缺失消息，不把真实缺失替换为泛化错误。
    @Test void missingDisableKeepsOriginalNotFoundMessage() {
        // 模拟 ptional的 empty 调用。
        doReturn(Optional.empty()).when(repository).findPublication(9L);
        // 执行应失败的业务动作，断言其异常类型和稳定错误分类。
        assertThatThrownBy(() -> repository.disable(9, 0, 7, "trace", now, consent))
                // 断言异常或对象类型为 ApiException.class).hasMessage("Knowledge version was not found."（版本信息、目标查询结果）。
                .isInstanceOf(ApiException.class).hasMessage("Knowledge version was not found.");
    }

    // 验证当前数据库无发布授权时先拒绝操作，不读取目标版本。
    @Test void actorWithoutCurrentGrantIsDeniedBeforeFind() {
        // 注入当前依赖的失败或回调，覆盖下面的恢复与错误边界。
        doReturn(null).when(repository).currentPublisherRole(7L);
        // 执行本场景业务入口并核对指定错误码，确认失败不会伪装为成功。
        expect(() -> repository.disable(9, 0, 7, "trace", now, consent), ErrorCode.ACCESS_DENIED);
        // 确认绝不调用：读取发布所需的版本、知识源乐观锁及已登记片段快照。
        verify(repository, never()).findPublication(9L);
    }

    // 测试 invalidConsentIsRejectedBeforePublisher：非法输入在触及后续业务副作用前被拒绝。
    @Test void invalidConsentIsRejectedBeforePublisher() {
        // 计算并保存 other（other）：consent(8, 0)（用户对目标、操作及源版本的明确确认）。
        var other = consent(8, 0);
        // 执行本场景业务入口并核对指定错误码，确认失败不会伪装为成功。
        expect(() -> repository.disable(9, 0, 7, "trace", now, other), ErrorCode.VALIDATION_FAILED);
        // 确认绝不调用：按数据库实时有效用户、角色与权限读取知识发布角色。
        verify(repository, never()).currentPublisherRole(7L);
        // 确认绝不调用：读取发布所需的版本、知识源乐观锁及已登记片段快照。
        verify(repository, never()).findPublication(9L);
    }

    // 验证停用目标缺失时仍对同一用户重新验证当前发布权限。
    @Test void missingDisableRechecksTheSameActor() {
        // 模拟 ptional的 empty 调用。
        doReturn(Optional.empty()).when(repository).findPublication(9L);
        // 执行本场景业务入口并核对指定错误码，确认失败不会伪装为成功。
        expect(() -> repository.disable(9, 0, 7, "trace", now, consent), ErrorCode.RESOURCE_NOT_FOUND);
        // 确认按声明次数调用：按数据库实时有效用户、角色与权限读取知识发布角色。
        verify(repository, times(2)).currentPublisherRole(7L);
        // 确认绝不调用：按数据库实时有效用户、角色与权限读取知识发布角色。
        verify(repository, never()).currentPublisherRole(8L);
    }

    // 验证停用目标不存在时不进行任何 JDBC 写入。
    @Test void missingDisableDoesNotTouchJdbcWrites() {
        // 模拟 ptional的 empty 调用。
        doReturn(Optional.empty()).when(repository).findPublication(9L);
        // 执行本场景业务入口并核对指定错误码，确认失败不会伪装为成功。
        expect(() -> repository.disable(9, 0, 7, "trace", now, consent), ErrorCode.RESOURCE_NOT_FOUND);
        // 使用 Mockito 的 verifyNoInteractions 处理当前参数，结果用于本段业务约束校验。
        org.mockito.Mockito.verifyNoInteractions(jdbc);
    }

    // 测试 missingActivateThenCurrentGrantRevocationIsDeniedNotNotFound：当前权限在处理中撤销时必须阻止结果泄露或成功提交。
    @Test void missingActivateThenCurrentGrantRevocationIsDeniedNotNotFound() {
        // 建立 after（操作后快照）：线程可见的测试状态标记。
        var after = new AtomicBoolean();
        // 模拟 ockito的 doAnswer 调用。
        org.mockito.Mockito.doAnswer(i -> { after.set(true); return Optional.empty(); }).when(repository).findPublication(9L);
        // 模拟 ockito的 doAnswer 调用。
        org.mockito.Mockito.doAnswer(i -> after.get() ? null : "PLATFORM_ADMIN").when(repository).currentPublisherRole(7L);
        // 执行本场景业务入口并核对指定错误码，确认失败不会伪装为成功。
        expect(() -> repository.activate(verified(), 0, 7, "trace", false, now, publishConsent()), ErrorCode.ACCESS_DENIED);
        // 确认按声明次数调用：按数据库实时有效用户、角色与权限读取知识发布角色。
        verify(repository, times(2)).currentPublisherRole(7L);
        // 使用 Mockito 的 verifyNoInteractions 处理当前参数，结果用于本段业务约束校验。
        org.mockito.Mockito.verifyNoInteractions(jdbc);
    }

    // 当前授权仍有效而目标缺失时返回原有未找到错误。
    @Test void missingActivateWhenStillAuthorizedIsNotFound() {
        // 模拟 ptional的 empty 调用。
        doReturn(Optional.empty()).when(repository).findPublication(9L);
        // 执行本场景业务入口并核对指定错误码，确认失败不会伪装为成功。
        expect(() -> repository.activate(verified(), 0, 7, "trace", false, now, publishConsent()), ErrorCode.RESOURCE_NOT_FOUND);
        // 确认按声明次数调用：按数据库实时有效用户、角色与权限读取知识发布角色。
        verify(repository, times(2)).currentPublisherRole(7L);
    }

    // 权限复核后仍保留原有目标缺失消息，不把真实缺失替换为泛化错误。
    @Test void missingActivateKeepsOriginalNotFoundMessage() {
        // 模拟 ptional的 empty 调用。
        doReturn(Optional.empty()).when(repository).findPublication(9L);
        // 执行应失败的业务动作，断言其异常类型和稳定错误分类。
        assertThatThrownBy(() -> repository.activate(verified(), 0, 7, "trace", false, now, publishConsent()))
                // 断言异常或对象类型为 ApiException.class).hasMessage("Knowledge version was not found."（版本信息、目标查询结果）。
                .isInstanceOf(ApiException.class).hasMessage("Knowledge version was not found.");
    }

    // 验证当前无发布授权时不查询或激活目标版本。
    @Test void missingActivateActorWithoutCurrentGrantIsDeniedBeforeFind() {
        // 注入当前依赖的失败或回调，覆盖下面的恢复与错误边界。
        doReturn(null).when(repository).currentPublisherRole(7L);
        // 执行本场景业务入口并核对指定错误码，确认失败不会伪装为成功。
        expect(() -> repository.activate(verified(), 0, 7, "trace", false, now, publishConsent()), ErrorCode.ACCESS_DENIED);
        // 确认绝不调用：读取发布所需的版本、知识源乐观锁及已登记片段快照。
        verify(repository, never()).findPublication(9L);
    }

    // 测试 invalidActivateConsentIsRejectedBeforePublisher：非法输入在触及后续业务副作用前被拒绝。
    @Test void invalidActivateConsentIsRejectedBeforePublisher() {
        // 执行本场景业务入口并核对指定错误码，确认失败不会伪装为成功。
        expect(() -> repository.activate(verified(), 0, 7, "trace", false, now, consent), ErrorCode.VALIDATION_FAILED);
        // 确认绝不调用：按数据库实时有效用户、角色与权限读取知识发布角色。
        verify(repository, never()).currentPublisherRole(7L);
        // 确认绝不调用：读取发布所需的版本、知识源乐观锁及已登记片段快照。
        verify(repository, never()).findPublication(9L);
    }

    // 验证激活目标缺失时仍针对原操作用户复核当前发布权限。
    @Test void missingActivateRechecksTheSameActor() {
        // 模拟 ptional的 empty 调用。
        doReturn(Optional.empty()).when(repository).findPublication(9L);
        // 执行本场景业务入口并核对指定错误码，确认失败不会伪装为成功。
        expect(() -> repository.activate(verified(), 0, 7, "trace", false, now, publishConsent()), ErrorCode.RESOURCE_NOT_FOUND);
        // 确认按声明次数调用：按数据库实时有效用户、角色与权限读取知识发布角色。
        verify(repository, times(2)).currentPublisherRole(7L);
        // 确认绝不调用：按数据库实时有效用户、角色与权限读取知识发布角色。
        verify(repository, never()).currentPublisherRole(8L);
    }

    // 测试 missingRollbackActivateThenCurrentGrantRevocationIsDeniedNotNotFound：当前权限在处理中撤销时必须阻止结果泄露或成功提交。
    @Test void missingRollbackActivateThenCurrentGrantRevocationIsDeniedNotNotFound() {
        // 建立 after（操作后快照）：线程可见的测试状态标记。
        var after = new AtomicBoolean();
        // 模拟 ockito的 doAnswer 调用。
        org.mockito.Mockito.doAnswer(i -> { after.set(true); return Optional.empty(); }).when(repository).findPublication(9L);
        // 模拟 ockito的 doAnswer 调用。
        org.mockito.Mockito.doAnswer(i -> after.get() ? null : "PLATFORM_ADMIN").when(repository).currentPublisherRole(7L);
        // 执行本场景业务入口并核对指定错误码，确认失败不会伪装为成功。
        expect(() -> repository.activate(verified(), 0, 7, "trace", true, now, rollbackConsent()), ErrorCode.ACCESS_DENIED);
        // 确认按声明次数调用：按数据库实时有效用户、角色与权限读取知识发布角色。
        verify(repository, times(2)).currentPublisherRole(7L);
        // 使用 Mockito 的 verifyNoInteractions 处理当前参数，结果用于本段业务约束校验。
        org.mockito.Mockito.verifyNoInteractions(jdbc);
    }

    // 测试 missingSourceLockThenCurrentGrantRevocationIsDeniedNotNotFound：当前权限在处理中撤销时必须阻止结果泄露或成功提交。
    @Test void missingSourceLockThenCurrentGrantRevocationIsDeniedNotNotFound() {
        // 建立 after（操作后快照）：线程可见的测试状态标记。
        var after = new AtomicBoolean();
        // 注入当前依赖的失败或回调，覆盖下面的恢复与错误边界。
        doReturn(Optional.of(active())).when(repository).findPublication(9L);
        // 让知识源加锁查询返回空结果，验证目标缺失前仍复核当前权限。
        missingSourceQuery(() -> { after.set(true); return java.util.List.of(); });
        // 模拟 ockito的 doAnswer 调用。
        org.mockito.Mockito.doAnswer(i -> after.get() ? null : "PLATFORM_ADMIN").when(repository).currentPublisherRole(7L);
        // 执行本场景业务入口并核对指定错误码，确认失败不会伪装为成功。
        expect(() -> repository.disable(9, 0, 7, "trace", now, consent), ErrorCode.ACCESS_DENIED);
        // 确认按声明次数调用：按数据库实时有效用户、角色与权限读取知识发布角色。
        verify(repository, times(2)).currentPublisherRole(7L);
    }

    // 当前授权仍有效而目标缺失时返回原有未找到错误。
    @Test void missingSourceLockWhenStillAuthorizedIsNotFound() {
        // 注入当前依赖的失败或回调，覆盖下面的恢复与错误边界。
        doReturn(Optional.of(active())).when(repository).findPublication(9L);
        // 让知识源加锁查询返回空结果，验证目标缺失前仍复核当前权限。
        missingSourceQuery(java.util.List::of);
        // 执行本场景业务入口并核对指定错误码，确认失败不会伪装为成功。
        expect(() -> repository.disable(9, 0, 7, "trace", now, consent), ErrorCode.RESOURCE_NOT_FOUND);
        // 确认按声明次数调用：按数据库实时有效用户、角色与权限读取知识发布角色。
        verify(repository, times(2)).currentPublisherRole(7L);
    }

    // 权限复核后仍保留原有目标缺失消息，不把真实缺失替换为泛化错误。
    @Test void missingSourceLockKeepsOriginalNotFoundMessage() {
        // 注入当前依赖的失败或回调，覆盖下面的恢复与错误边界。
        doReturn(Optional.of(active())).when(repository).findPublication(9L);
        // 让知识源加锁查询返回空结果，验证目标缺失前仍复核当前权限。
        missingSourceQuery(java.util.List::of);
        // 执行应失败的业务动作，断言其异常类型和稳定错误分类。
        assertThatThrownBy(() -> repository.disable(9, 0, 7, "trace", now, consent))
                // 断言异常或对象类型为 ApiException.class).hasMessage("Knowledge version was not found."（版本信息、目标查询结果）。
                .isInstanceOf(ApiException.class).hasMessage("Knowledge version was not found.");
    }

    // 验证知识源锁定查询无结果时复核原用户当前授权。
    @Test void missingSourceLockRechecksTheSameActor() {
        // 注入当前依赖的失败或回调，覆盖下面的恢复与错误边界。
        doReturn(Optional.of(active())).when(repository).findPublication(9L);
        // 让知识源加锁查询返回空结果，验证目标缺失前仍复核当前权限。
        missingSourceQuery(java.util.List::of);
        // 执行本场景业务入口并核对指定错误码，确认失败不会伪装为成功。
        expect(() -> repository.disable(9, 0, 7, "trace", now, consent), ErrorCode.RESOURCE_NOT_FOUND);
        // 确认按声明次数调用：按数据库实时有效用户、角色与权限读取知识发布角色。
        verify(repository, times(2)).currentPublisherRole(7L);
        // 确认绝不调用：按数据库实时有效用户、角色与权限读取知识发布角色。
        verify(repository, never()).currentPublisherRole(8L);
    }

    // 验证未取得有效知识源锁时不会写入版本或审计。
    @Test void missingSourceLockDoesNotWrite() {
        // 注入当前依赖的失败或回调，覆盖下面的恢复与错误边界。
        doReturn(Optional.of(active())).when(repository).findPublication(9L);
        // 让知识源加锁查询返回空结果，验证目标缺失前仍复核当前权限。
        missingSourceQuery(java.util.List::of);
        // 执行本场景业务入口并核对指定错误码，确认失败不会伪装为成功。
        expect(() -> repository.disable(9, 0, 7, "trace", now, consent), ErrorCode.RESOURCE_NOT_FOUND);
        // 确认绝不调用，确保本场景只发生预期副作用。
        org.mockito.Mockito.verify(jdbc, never()).update(org.mockito.ArgumentMatchers.anyString(), org.mockito.ArgumentMatchers.any(Object[].class));
    }

    // 测试 missingActivateSourceLockThenCurrentGrantRevocationIsDeniedNotNotFound：当前权限在处理中撤销时必须阻止结果泄露或成功提交。
    @Test void missingActivateSourceLockThenCurrentGrantRevocationIsDeniedNotNotFound() {
        // 建立 after（操作后快照）：线程可见的测试状态标记。
        var after = new AtomicBoolean();
        // 注入当前依赖的失败或回调，覆盖下面的恢复与错误边界。
        doReturn(Optional.of(verified())).when(repository).findPublication(9L);
        // 让知识源加锁查询返回空结果，验证目标缺失前仍复核当前权限。
        missingSourceQuery(() -> { after.set(true); return java.util.List.of(); });
        // 模拟 ockito的 doAnswer 调用。
        org.mockito.Mockito.doAnswer(i -> after.get() ? null : "PLATFORM_ADMIN").when(repository).currentPublisherRole(7L);
        // 执行本场景业务入口并核对指定错误码，确认失败不会伪装为成功。
        expect(() -> repository.activate(verified(), 0, 7, "trace", false, now, publishConsent()), ErrorCode.ACCESS_DENIED);
        // 确认按声明次数调用：按数据库实时有效用户、角色与权限读取知识发布角色。
        verify(repository, times(2)).currentPublisherRole(7L);
    }

    // 验证根据查到的版本所属知识源标识获取源锁，不接受其他目标。
    @Test void missingSourceLockQueriesFoundSourceId() {
        // 注入当前依赖的失败或回调，覆盖下面的恢复与错误边界。
        doReturn(Optional.of(active())).when(repository).findPublication(9L);
        // 让知识源加锁查询返回空结果，验证目标缺失前仍复核当前权限。
        missingSourceQuery(java.util.List::of);
        // 执行本场景业务入口并核对指定错误码，确认失败不会伪装为成功。
        expect(() -> repository.disable(9, 0, 7, "trace", now, consent), ErrorCode.RESOURCE_NOT_FOUND);
        // 确认发生预期调用，确保本场景只发生预期副作用。
        org.mockito.Mockito.verify(jdbc).query(org.mockito.ArgumentMatchers.contains("FOR UPDATE"),
                // 使用 ArgumentMatchers 的 any 处理当前参数，结果用于本段业务约束校验。
                org.mockito.ArgumentMatchers.any(org.springframework.jdbc.core.RowMapper.class),
                // 使用 ArgumentMatchers 的 eq 处理当前参数，结果用于本段业务约束校验。
                org.mockito.ArgumentMatchers.eq(3L));
    }

    // 生成与本场景版本、源乐观锁和操作匹配的明确确认样本。
    KnowledgeVersionActionConsent consent(long id, int sourceVersion) {
        // 计算并保存 op（op）：KnowledgeVersionActionConsent.Operation.DISABLE。
        var op = KnowledgeVersionActionConsent.Operation.DISABLE;
        // 返回KnowledgeVersionActionConsent 数据。
        return new KnowledgeVersionActionConsent(id, sourceVersion, op, op.text(id, sourceVersion), null);
    }
    // 生成发布动作的精确确认样本。
    KnowledgeVersionActionConsent publishConsent() {
        // 计算并保存 op（op）：KnowledgeVersionActionConsent.Operation.PUBLISH。
        var op = KnowledgeVersionActionConsent.Operation.PUBLISH;
        // 返回KnowledgeVersionActionConsent 数据。
        return new KnowledgeVersionActionConsent(9, 0, op, op.text(9, 0), null);
    }
    // 测试 rollbackConsent：事务失败时不留下部分完成的状态。
    KnowledgeVersionActionConsent rollbackConsent() {
        // 计算并保存 op（op）：KnowledgeVersionActionConsent.Operation.ROLLBACK。
        var op = KnowledgeVersionActionConsent.Operation.ROLLBACK;
        // 返回KnowledgeVersionActionConsent 数据。
        return new KnowledgeVersionActionConsent(9, 0, op, op.text(9, 0), "Synthetic verified rollback");
    }
    // 测试 activateUsesShortReadCommittedWriteTransaction：入口使用有界 READ_COMMITTED 短事务。
    @Test void activateUsesShortReadCommittedWriteTransaction() throws Exception {
        // 计算并保存 transaction（事务配置）：通过反射读取指定业务入口，以核对事务边界注解。
        var transaction = JdbcKnowledgeVersionLifecycleRepository.class.getMethod(
                // 补充当前映射的固定值或格式文本，保持接口及存储约定一致。
                "activate", KnowledgeVersionPublication.class, int.class, long.class,
                // 补充当前映射的固定值或格式文本，保持接口及存储约定一致。
                String.class, boolean.class, LocalDateTime.class, KnowledgeVersionActionConsent.class)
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

    // 测试 disableUsesShortReadCommittedWriteTransaction：入口使用有界 READ_COMMITTED 短事务。
    @Test void disableUsesShortReadCommittedWriteTransaction() throws Exception {
        // 计算并保存 transaction（事务配置）：通过反射读取指定业务入口，以核对事务边界注解。
        var transaction = JdbcKnowledgeVersionLifecycleRepository.class.getMethod(
                // 补充当前映射的固定值或格式文本，保持接口及存储约定一致。
                "disable", long.class, int.class, long.class, String.class,
                // 补充当前映射的固定值或格式文本，保持接口及存储约定一致。
                LocalDateTime.class, KnowledgeVersionActionConsent.class)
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

    // 构造通过片段核验的索引或发布候选快照。
    KnowledgeVersionPublication verified() {
        // 返回发布前核验所需的知识源、版本、索引版本及完整片段快照。
        return new KnowledgeVersionPublication(9, 3, 0, "INDEXING", "ENABLED", 1, 1,
                // 使用 List 的 of 处理当前参数，结果用于本段业务约束校验。
                java.util.List.of(new KnowledgeIndexedChunk(1, 1, 1, 4, "a".repeat(64), "9:1")));
    }
    // 构造当前 ACTIVE 版本快照。
    KnowledgeVersionPublication active() {
        // 返回发布前核验所需的知识源、版本、索引版本及完整片段快照。
        return new KnowledgeVersionPublication(9, 3, 0, "ACTIVE", "ENABLED", 1, 0, java.util.List.of());
    }
    // 抑制此处已知的编译器提示，不改变业务行为。
    @SuppressWarnings("unchecked")
    // 配置知识源查询为空的模拟数据库结果。
    void missingSourceQuery(java.util.function.Supplier<java.util.List<?>> rows) {
        // 模拟 ockito的 when 调用。
        org.mockito.Mockito.when(jdbc.query(org.mockito.ArgumentMatchers.contains("FOR UPDATE"),
                // 使用 ArgumentMatchers 的 any 处理当前参数，结果用于本段业务约束校验。
                org.mockito.ArgumentMatchers.any(org.springframework.jdbc.core.RowMapper.class),
                // 使用 ArgumentMatchers 的 eq 处理当前参数，结果用于本段业务约束校验。
                org.mockito.ArgumentMatchers.eq(3L))).thenAnswer(i -> rows.get());
    }

    // 执行传入业务动作并核对期望错误类型或错误码。
    void expect(org.assertj.core.api.ThrowableAssert.ThrowingCallable action, ErrorCode code) {
        // 执行应失败的业务动作，断言其异常类型和稳定错误分类。
        assertThatThrownBy(action).isInstanceOf(ApiException.class)
                // 对返回对象执行更细的业务断言 e -> assertThat(((ApiException) e).errorCode()).isEqualTo(code（稳定业务错误码、业务编码或错误码）。
                .satisfies(e -> assertThat(((ApiException) e).errorCode()).isEqualTo(code));
    }
}
