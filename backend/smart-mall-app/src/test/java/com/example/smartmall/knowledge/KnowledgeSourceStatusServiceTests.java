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
// 引入 mock：Mockito 依赖模拟与交互验证。
import static org.mockito.Mockito.mock;
// 引入 verify：Mockito 依赖模拟与交互验证。
import static org.mockito.Mockito.verify;
// 引入 when：Mockito 依赖模拟与交互验证。
import static org.mockito.Mockito.when;

// 引入 KnowledgeSourceWriteService：在乐观锁和当前管理权限保护下创建知识源、更新基础信息或启停，并记录前后快照审计。
import com.example.smartmall.knowledge.application.KnowledgeSourceWriteService;
// 引入 KnowledgeSourceSummary：知识源基础信息、乐观锁版本和内容版本统计。
import com.example.smartmall.knowledge.domain.KnowledgeSourceSummary;
// 引入 KnowledgeSourceWriteRepository：定义KnowledgeSource的持久化访问契约。
import com.example.smartmall.knowledge.domain.KnowledgeSourceWriteRepository;
// 引入 ApiException：统一业务错误与对外错误码。
import com.example.smartmall.shared.error.ApiException;
// 引入 ErrorCode：统一业务错误与对外错误码。
import com.example.smartmall.shared.error.ErrorCode;
// 引入 Test：JUnit 测试生命周期与场景标记。
import org.junit.jupiter.api.Test;
// 引入 BeforeEach：JUnit 测试生命周期与场景标记。
import org.junit.jupiter.api.BeforeEach;
// 引入 ParameterizedTest：JUnit 测试生命周期与场景标记。
import org.junit.jupiter.params.ParameterizedTest;
// 引入 ValueSource：JUnit 测试生命周期与场景标记。
import org.junit.jupiter.params.provider.ValueSource;
// 引入 KnowledgeManagementAuthorization：以当前登录用户和数据库实时有效角色判定知识管理权限，并在操作完成前重新校验同一身份。
import com.example.smartmall.knowledge.application.KnowledgeManagementAuthorization;
// 引入 TraceIdGenerator：请求追踪标识读取与生成。
import com.example.smartmall.shared.trace.TraceIdGenerator;
// 引入 *：UTC 时间、时长和租约截止时间计算。
import java.time.*;

// 验证KnowledgeSourceStatusService的正常路径、边界与失败保护。
class KnowledgeSourceStatusServiceTests {

    // 创建 repository 的模拟依赖，用于限定外部交互和故障。
    private final KnowledgeSourceWriteRepository repository = mock(KnowledgeSourceWriteRepository.class);
    // 创建 authorization 的模拟依赖，用于限定外部交互和故障。
    private final KnowledgeManagementAuthorization authorization=mock(KnowledgeManagementAuthorization.class);
    // 建立 actor（当前操作身份）：Manager 数据。
    private final KnowledgeManagementAuthorization.Manager actor=new KnowledgeManagementAuthorization.Manager(7,"PRODUCT_OPERATOR");
    // 建立 service（当前接口依赖的业务服务）：KnowledgeSourceWriteService 数据。
    private final KnowledgeSourceWriteService service = new KnowledgeSourceWriteService(repository,authorization,new TraceIdGenerator(),Clock.fixed(Instant.parse("2026-10-28T12:00:00Z"),ZoneOffset.UTC));
    // 测试 authority：当前有效授权必须优先于旧身份快照。
    @BeforeEach void authority() {
        // 模拟 读取当前登录用户的数据库知识管理角色，拒绝缓存权限冒充有效授权；本场景返回 当前操作身份。
        when(authorization.requireManager()).thenReturn(actor);
        // 模拟 重新确认操作身份与当前有效权限，阻止撤权后返回数据或提交成功；本场景返回 当前操作身份。
        when(authorization.recheck(any())).thenReturn(actor);
    }

    // 标记独立业务场景测试。
    @Test
    // 验证启停知识源时使用预期乐观锁版本执行条件更新。
    void togglesStatusWithOptimisticVersion() {
        // 计算并保存 current（本次读取的当前状态）：source("ENABLED", 4)（来源数据）。
        KnowledgeSourceSummary current = source("ENABLED", 4);
        // 计算并保存 updated（数据库实际更新行数）：source("DISABLED", 5)（来源数据）。
        KnowledgeSourceSummary updated = source("DISABLED", 5);
        // 模拟 读取未删除知识源及历史版本数量和生效版本摘要；本场景返回 current, updated（本次读取的当前状态、数据库实际更新行数）。
        when(repository.findById(12L)).thenReturn(current, updated);
        // 模拟 按乐观锁启停知识源，停用时同时阻止未完成索引任务继续；本场景返回 成立。
        when(repository.updateStatus(12L, "DISABLED", 4)).thenReturn(true);

        // 检查按乐观锁启停知识源，停用时同时阻止未完成索引任务继续；要求与原结果为同一对象 数据库实际更新行数。
        assertThat(service.updateStatus(12L, "disabled", 4)).isSameAs(updated);
        // 确认发生预期调用：按乐观锁启停知识源，停用时同时阻止未完成索引任务继续。
        verify(repository).updateStatus(12L, "DISABLED", 4);
        // 确认发生预期调用：停用源时同步终结未完成索引任务并清除租约。
        verify(repository).failUnfinishedIndexJobs(eq(12L), org.mockito.ArgumentMatchers.any());
    }

    // 标记独立业务场景测试。
    @Test
    // 测试 rejectsSameStatusAndInvalidStatusBeforeWriting：非法输入在触及后续业务副作用前被拒绝。
    void rejectsSameStatusAndInvalidStatusBeforeWriting() {
        // 模拟 读取未删除知识源及历史版本数量和生效版本摘要；本场景返回 source("ENABLED", 4)（来源数据）。
        when(repository.findById(12L)).thenReturn(source("ENABLED", 4));

        // 执行应失败的业务动作，断言其异常类型和稳定错误分类。
        assertThatThrownBy(() -> service.updateStatus(12L, "enabled", 4))
                // 断言异常或对象类型为 ApiException.class。
                .isInstanceOf(ApiException.class)
                // 对返回对象执行更细的业务断言 error -> assertThat(((ApiException) error).errorCode(（稳定失败分类、稳定业务错误码）。
                .satisfies(error -> assertThat(((ApiException) error).errorCode())
                        // 断言实际值精确等于 ErrorCode.STATE_CONFLICT。
                        .isEqualTo(ErrorCode.STATE_CONFLICT));
        // 执行应失败的业务动作，断言其异常类型和稳定错误分类。
        assertThatThrownBy(() -> service.updateStatus(12L, "ARCHIVED", 4))
                // 断言异常或对象类型为 ApiException.class。
                .isInstanceOf(ApiException.class)
                // 对返回对象执行更细的业务断言 error -> assertThat(((ApiException) error).errorCode(（稳定失败分类、稳定业务错误码）。
                .satisfies(error -> assertThat(((ApiException) error).errorCode())
                        // 断言实际值精确等于 ErrorCode.VALIDATION_FAILED。
                        .isEqualTo(ErrorCode.VALIDATION_FAILED));
    }

    // 标记独立业务场景测试。
    @Test
    // 测试 rejectsStaleVersion：非法输入或不允许的状态不会进入后续写入。
    void rejectsStaleVersion() {
        // 模拟 读取未删除知识源及历史版本数量和生效版本摘要；本场景返回 source("ENABLED", 5)（来源数据）。
        when(repository.findById(12L)).thenReturn(source("ENABLED", 5));

        // 执行应失败的业务动作，断言其异常类型和稳定错误分类。
        assertThatThrownBy(() -> service.updateStatus(12L, "DISABLED", 4))
                // 断言异常或对象类型为 ApiException.class。
                .isInstanceOf(ApiException.class)
                // 对返回对象执行更细的业务断言 error -> assertThat(((ApiException) error).errorCode(（稳定失败分类、稳定业务错误码）。
                .satisfies(error -> assertThat(((ApiException) error).errorCode())
                        // 断言实际值精确等于 ErrorCode.STATE_CONFLICT。
                        .isEqualTo(ErrorCode.STATE_CONFLICT));
    }

    // 测试 sourceCreationUsesCurrentActorAndAuditsNormalizedResult：审计写入与实际权限和业务变更保持一致。
    @Test void sourceCreationUsesCurrentActorAndAuditsNormalizedResult() {
        // 模拟 读取未删除知识源及历史版本数量和生效版本摘要；按当前测试回调模拟处理中状态变化。
        when(repository.findById(anyLong())).thenAnswer(i -> new KnowledgeSourceSummary(i.getArgument(0),"DOCS",null,"MANUAL","Docs",null,"ENABLED",0,0,null,null));
        // 计算并保存 result（本次处理结果）：校验基础字段和当前权限后创建知识源并写审计。
        var result=service.create(" docs ",null,"manual"," Docs "," ");
        // 确认发生预期调用：把本次分配的标识及业务字段写入对应持久化记录。
        verify(repository).insert(result.id(),"DOCS",null,"MANUAL","Docs",null,7);
        // 确认发生预期调用：把知识源变更前后的完整业务快照与实际操作身份写审计。
        verify(repository).auditSource(eq(7L),eq("PRODUCT_OPERATOR"),anyString(),eq("KNOWLEDGE_SOURCE_CREATED"),isNull(),eq(result));
    }
    // 测试 metadataUpdateAuditsPriorAndCurrentVersions：审计写入与实际权限和业务变更保持一致。
    @Test void metadataUpdateAuditsPriorAndCurrentVersions() {
        // 计算并保存 before（操作前快照）：source("ENABLED",4)（来源数据）。
        var before=source("ENABLED",4);
        // 计算并保存 after（操作后快照）：source("ENABLED",5)（来源数据）。
        var after=source("ENABLED",5);
        // 模拟 读取未删除知识源及历史版本数量和生效版本摘要；本场景返回 before,after（操作前快照、操作后快照）。
        when(repository.findById(12)).thenReturn(before,after);
        // 模拟 仅在未接收内容版本时按乐观锁更新知识源类型、标题和说明；本场景返回 成立。
        when(repository.updateMetadata(12,"FAQ","Title",null,4)).thenReturn(true);
        // 检查仅在未接收内容版本时按乐观锁更新知识源类型、标题和说明；要求与原结果为同一对象 操作后快照。
        assertThat(service.updateMetadata(12,"faq"," Title ",null,4)).isSameAs(after);
        // 确认发生预期调用：把知识源变更前后的完整业务快照与实际操作身份写审计。
        verify(repository).auditSource(eq(7L),eq("PRODUCT_OPERATOR"),anyString(),eq("KNOWLEDGE_SOURCE_METADATA_UPDATED"),eq(before),eq(after));
    }
    // 验证知识源已接收任何版本后禁止重新绑定商品。
    @Test void receivedVersionStillBlocksProductRebinding() {
        // 模拟 读取未删除知识源及历史版本数量和生效版本摘要；本场景返回 source("ENABLED",4)（来源数据）。
        when(repository.findById(12)).thenReturn(source("ENABLED",4));
        // 模拟 判断知识源是否已接收任何内容版本，已接收后禁止改绑基础信息；本场景返回 成立。
        when(repository.hasVersion(12)).thenReturn(true);
        // 执行本场景业务入口并核对指定错误码，确认失败不会伪装为成功。
        expect(() -> service.updateProduct(12,null,4),ErrorCode.BUSINESS_RULE_VIOLATION);
        // 确认绝不调用：在尚未接收版本且乐观锁匹配时调整知识源商品绑定。
        verify(repository,never()).updateProduct(anyLong(),any(),anyInt());
    }
    // 测试 auditFailurePropagatesAsSanitizedDependencyFailure：审计失败不能被包装为业务成功。
    @Test void auditFailurePropagatesAsSanitizedDependencyFailure() {
        // 模拟 读取未删除知识源及历史版本数量和生效版本摘要；本场景返回 source("ENABLED",4),source("DISABLED",5)（来源数据）。
        when(repository.findById(12)).thenReturn(source("ENABLED",4),source("DISABLED",5));
        // 模拟 按乐观锁启停知识源，停用时同时阻止未完成索引任务继续；本场景返回 成立。
        when(repository.updateStatus(12,"DISABLED",4)).thenReturn(true);
        // 模拟 dao的 DataAccessResourceFailureException 调用。
        doThrow(new org.springframework.dao.DataAccessResourceFailureException("private SQL"))
                // 注入当前依赖的失败或回调，覆盖下面的恢复与错误边界。
                .when(repository).auditSource(anyLong(),anyString(),anyString(),anyString(),any(),any());
        // 执行本场景业务入口并核对指定错误码，确认失败不会伪装为成功。
        expect(() -> service.updateStatus(12,"DISABLED",4),ErrorCode.DEPENDENCY_UNAVAILABLE);
        // 确认发生预期调用：停用源时同步终结未完成索引任务并清除租约。
        verify(repository).failUnfinishedIndexJobs(eq(12L),any());
    }
    // 测试 postWriteRevocationPreventsAudit：当前权限在处理中撤销时必须阻止结果泄露或成功提交。
    @Test void postWriteRevocationPreventsAudit() {
        // 模拟 读取未删除知识源及历史版本数量和生效版本摘要；本场景返回 source("ENABLED",4),source("DISABLED",5)（来源数据）。
        when(repository.findById(12)).thenReturn(source("ENABLED",4),source("DISABLED",5));
        // 模拟 按乐观锁启停知识源，停用时同时阻止未完成索引任务继续；本场景返回 成立。
        when(repository.updateStatus(12,"DISABLED",4)).thenReturn(true);
        // 模拟 重新确认操作身份与当前有效权限，阻止撤权后返回数据或提交成功；本场景注入依赖失败。
        when(authorization.recheck(actor)).thenThrow(new ApiException(ErrorCode.ACCESS_DENIED,"Current authority required."));
        // 执行本场景业务入口并核对指定错误码，确认失败不会伪装为成功。
        expect(() -> service.updateStatus(12,"DISABLED",4),ErrorCode.ACCESS_DENIED);
        // 确认绝不调用：把知识源变更前后的完整业务快照与实际操作身份写审计。
        verify(repository,never()).auditSource(anyLong(),anyString(),anyString(),anyString(),any(),any());
    }
    // 使用多组输入重复验证同一业务约束。
    @ParameterizedTest @ValueSource(strings={"product","metadata","status"})
    // 验证无法安全递增的源版本号在查询业务目标前就被拒绝。
    void versionOverflowStopsBeforeTargetRead(String action) {
        // 执行本场景业务入口并核对指定错误码，确认失败不会伪装为成功。
        expect(() -> act(action,Integer.MAX_VALUE),ErrorCode.VALIDATION_FAILED);
        // 确认绝不调用：读取未删除知识源及历史版本数量和生效版本摘要。
        verify(repository,never()).findById(anyLong());
    }
    // 使用多组输入重复验证同一业务约束。
    @ParameterizedTest @ValueSource(strings={"create","product","metadata","status"})
    // 测试 currentAuthorityIsRequiredForEveryWrite：当前有效授权必须优先于旧身份快照。
    void currentAuthorityIsRequiredForEveryWrite(String action) {
        // 模拟 读取当前登录用户的数据库知识管理角色，拒绝缓存权限冒充有效授权；本场景注入依赖失败。
        when(authorization.requireManager()).thenThrow(new ApiException(ErrorCode.ACCESS_DENIED,"Current authority required."));
        // 执行本场景业务入口并核对指定错误码，确认失败不会伪装为成功。
        expect(() -> act(action,4),ErrorCode.ACCESS_DENIED);
        // 确认被保护的依赖没有额外调用，失败路径不得产生后续副作用。
        verifyNoInteractions(repository);
    }
    // 测试 invalidCreateCodeIsRejectedBeforeAuthorization：非法输入在触及后续业务副作用前被拒绝。
    @Test void invalidCreateCodeIsRejectedBeforeAuthorization() {
        // 执行本场景业务入口并核对指定错误码，确认失败不会伪装为成功。
        expect(() -> service.create("???", null, "MANUAL", "Docs", null), ErrorCode.VALIDATION_FAILED);
        // 确认绝不调用：读取当前登录用户的数据库知识管理角色，拒绝缓存权限冒充有效授权。
        verify(authorization, never()).requireManager();
        // 确认被保护的依赖没有额外调用，失败路径不得产生后续副作用。
        verifyNoInteractions(repository);
    }
    // 测试 invalidCreateTitleIsRejectedBeforeAuthorization：非法输入在触及后续业务副作用前被拒绝。
    @Test void invalidCreateTitleIsRejectedBeforeAuthorization() {
        // 执行本场景业务入口并核对指定错误码，确认失败不会伪装为成功。
        expect(() -> service.create("DOCS", null, "MANUAL", "", null), ErrorCode.VALIDATION_FAILED);
        // 确认绝不调用：读取当前登录用户的数据库知识管理角色，拒绝缓存权限冒充有效授权。
        verify(authorization, never()).requireManager();
        // 确认被保护的依赖没有额外调用，失败路径不得产生后续副作用。
        verifyNoInteractions(repository);
    }
    // 测试 invalidCreateTypeIsRejectedBeforeAuthorization：非法输入在触及后续业务副作用前被拒绝。
    @Test void invalidCreateTypeIsRejectedBeforeAuthorization() {
        // 执行本场景业务入口并核对指定错误码，确认失败不会伪装为成功。
        expect(() -> service.create("DOCS", null, "UNKNOWN", "Docs", null), ErrorCode.VALIDATION_FAILED);
        // 确认绝不调用：读取当前登录用户的数据库知识管理角色，拒绝缓存权限冒充有效授权。
        verify(authorization, never()).requireManager();
        // 确认被保护的依赖没有额外调用，失败路径不得产生后续副作用。
        verifyNoInteractions(repository);
    }
    // 测试 invalidCreateProductIdIsRejectedBeforeAuthorization：非法输入在触及后续业务副作用前被拒绝。
    @Test void invalidCreateProductIdIsRejectedBeforeAuthorization() {
        // 执行本场景业务入口并核对指定错误码，确认失败不会伪装为成功。
        expect(() -> service.create("DOCS", "0", "MANUAL", "Docs", null), ErrorCode.VALIDATION_FAILED);
        // 确认绝不调用：读取当前登录用户的数据库知识管理角色，拒绝缓存权限冒充有效授权。
        verify(authorization, never()).requireManager();
        // 确认被保护的依赖没有额外调用，失败路径不得产生后续副作用。
        verifyNoInteractions(repository);
    }
    // 测试 createThenCurrentGrantRevocationRollsBackInsert：当前权限在处理中撤销时必须阻止结果泄露或成功提交。
    @Test void createThenCurrentGrantRevocationRollsBackInsert() {
        // 模拟 读取未删除知识源及历史版本数量和生效版本摘要。
        when(repository.findById(anyLong())).thenAnswer(i -> new KnowledgeSourceSummary(
                // 读取当前循环下标提供的 getArgument 值，供当前校验或结果映射使用。
                i.getArgument(0), "DOCS", null, "MANUAL", "Docs", null, "ENABLED", 0, 0, null, null));
        // 模拟 重新确认操作身份与当前有效权限，阻止撤权后返回数据或提交成功；本场景注入依赖失败。
        when(authorization.recheck(actor)).thenThrow(new ApiException(ErrorCode.ACCESS_DENIED, "Current authority required."));
        // 执行本场景业务入口并核对指定错误码，确认失败不会伪装为成功。
        expect(() -> service.create("DOCS", null, "MANUAL", "Docs", null), ErrorCode.ACCESS_DENIED);
        // 确认发生预期调用：把本次分配的标识及业务字段写入对应持久化记录。
        verify(repository).insert(anyLong(), eq("DOCS"), isNull(), eq("MANUAL"), eq("Docs"), isNull(), eq(7L));
        // 确认绝不调用：把知识源变更前后的完整业务快照与实际操作身份写审计。
        verify(repository, never()).auditSource(anyLong(), anyString(), anyString(), anyString(), any(), any());
    }
    // 测试 missingCreateProductThenCurrentGrantRevocationIsDeniedNotNotFound：当前权限在处理中撤销时必须阻止结果泄露或成功提交。
    @Test void missingCreateProductThenCurrentGrantRevocationIsDeniedNotNotFound() {
        // 建立 after（操作后快照）：线程可见的测试状态标记。
        var after = new java.util.concurrent.atomic.AtomicBoolean();
        // 模拟 检查商品存在且未被逻辑删除；按当前测试回调模拟处理中状态变化。
        when(repository.productAvailable(12)).thenAnswer(i -> { after.set(true); return false; });
        // 模拟 重新确认操作身份与当前有效权限，阻止撤权后返回数据或提交成功。
        when(authorization.recheck(actor)).thenAnswer(i -> {
            // 根据操作后快照判断是否进入本分支（after.get()）；条件触发则当前数据库有效权限不足。
            if (after.get()) throw new ApiException(ErrorCode.ACCESS_DENIED, "Current authority required.");
            // 返回当前操作身份。
            return actor;
        }
        );
        // 执行本场景业务入口并核对指定错误码，确认失败不会伪装为成功。
        expect(() -> service.create("DOCS", "12", "MANUAL", "Docs", null), ErrorCode.ACCESS_DENIED);
        // 确认绝不调用：把本次分配的标识及业务字段写入对应持久化记录。
        verify(repository, never()).insert(anyLong(), anyString(), any(), anyString(), anyString(), any(), anyLong());
    }
    // 测试 createProductLookupFailureIsSanitized：故障保持明确错误与可恢复状态。
    @Test void createProductLookupFailureIsSanitized() {
        // 模拟 检查商品存在且未被逻辑删除；本场景注入依赖失败。
        when(repository.productAvailable(12)).thenThrow(new org.springframework.dao.DataAccessResourceFailureException("private SQL"));
        // 执行本场景业务入口并核对指定错误码，确认失败不会伪装为成功。
        expect(() -> service.create("DOCS", "12", "MANUAL", "Docs", null), ErrorCode.DEPENDENCY_UNAVAILABLE);
        // 确认绝不调用：把本次分配的标识及业务字段写入对应持久化记录。
        verify(repository, never()).insert(anyLong(), anyString(), any(), anyString(), anyString(), any(), anyLong());
    }
    // 测试 invalidUpdateMetadataTypeIsRejectedBeforeAuthorization：非法输入在触及后续业务副作用前被拒绝。
    @Test void invalidUpdateMetadataTypeIsRejectedBeforeAuthorization() {
        // 执行本场景业务入口并核对指定错误码，确认失败不会伪装为成功。
        expect(() -> service.updateMetadata(12, "UNKNOWN", "Docs", null, 4), ErrorCode.VALIDATION_FAILED);
        // 确认绝不调用：读取当前登录用户的数据库知识管理角色，拒绝缓存权限冒充有效授权。
        verify(authorization, never()).requireManager();
        // 确认绝不调用：读取未删除知识源及历史版本数量和生效版本摘要。
        verify(repository, never()).findById(anyLong());
    }
    // 测试 invalidUpdateMetadataTitleIsRejectedBeforeAuthorization：非法输入在触及后续业务副作用前被拒绝。
    @Test void invalidUpdateMetadataTitleIsRejectedBeforeAuthorization() {
        // 执行本场景业务入口并核对指定错误码，确认失败不会伪装为成功。
        expect(() -> service.updateMetadata(12, "MANUAL", "", null, 4), ErrorCode.VALIDATION_FAILED);
        // 确认绝不调用：读取当前登录用户的数据库知识管理角色，拒绝缓存权限冒充有效授权。
        verify(authorization, never()).requireManager();
        // 确认绝不调用：读取未删除知识源及历史版本数量和生效版本摘要。
        verify(repository, never()).findById(anyLong());
    }
    // 测试 invalidUpdateMetadataVersionIsRejectedBeforeAuthorization：非法输入在触及后续业务副作用前被拒绝。
    @Test void invalidUpdateMetadataVersionIsRejectedBeforeAuthorization() {
        // 执行本场景业务入口并核对指定错误码，确认失败不会伪装为成功。
        expect(() -> service.updateMetadata(12, "MANUAL", "Docs", null, Integer.MAX_VALUE), ErrorCode.VALIDATION_FAILED);
        // 确认绝不调用：读取当前登录用户的数据库知识管理角色，拒绝缓存权限冒充有效授权。
        verify(authorization, never()).requireManager();
        // 确认绝不调用：读取未删除知识源及历史版本数量和生效版本摘要。
        verify(repository, never()).findById(anyLong());
    }
    // 测试 updateMetadataThenCurrentGrantRevocationRollsBackWrite：当前权限在处理中撤销时必须阻止结果泄露或成功提交。
    @Test void updateMetadataThenCurrentGrantRevocationRollsBackWrite() {
        // 计算并保存 before（操作前快照）：source("ENABLED", 4)（来源数据）。
        var before = source("ENABLED", 4);
        // 计算并保存 after（操作后快照）：source("ENABLED", 5)（来源数据）。
        var after = source("ENABLED", 5);
        // 模拟 读取未删除知识源及历史版本数量和生效版本摘要；本场景返回 before, after（操作前快照、操作后快照）。
        when(repository.findById(12)).thenReturn(before, after);
        // 模拟 仅在未接收内容版本时按乐观锁更新知识源类型、标题和说明；本场景返回 成立。
        when(repository.updateMetadata(12, "FAQ", "Title", null, 4)).thenReturn(true);
        // 模拟 重新确认操作身份与当前有效权限，阻止撤权后返回数据或提交成功；本场景注入依赖失败。
        when(authorization.recheck(actor)).thenThrow(new ApiException(ErrorCode.ACCESS_DENIED, "Current authority required."));
        // 执行本场景业务入口并核对指定错误码，确认失败不会伪装为成功。
        expect(() -> service.updateMetadata(12, "faq", " Title ", null, 4), ErrorCode.ACCESS_DENIED);
        // 确认发生预期调用：仅在未接收内容版本时按乐观锁更新知识源类型、标题和说明。
        verify(repository).updateMetadata(12, "FAQ", "Title", null, 4);
        // 确认绝不调用：把知识源变更前后的完整业务快照与实际操作身份写审计。
        verify(repository, never()).auditSource(anyLong(), anyString(), anyString(), anyString(), any(), any());
    }
    // 测试 missingUpdateMetadataThenCurrentGrantRevocationIsDeniedNotNotFound：当前权限在处理中撤销时必须阻止结果泄露或成功提交。
    @Test void missingUpdateMetadataThenCurrentGrantRevocationIsDeniedNotNotFound() {
        // 建立 after（操作后快照）：线程可见的测试状态标记。
        var after = new java.util.concurrent.atomic.AtomicBoolean();
        // 模拟 读取未删除知识源及历史版本数量和生效版本摘要；按当前测试回调模拟处理中状态变化。
        when(repository.findById(12)).thenAnswer(i -> { after.set(true); return null; });
        // 模拟 重新确认操作身份与当前有效权限，阻止撤权后返回数据或提交成功。
        when(authorization.recheck(actor)).thenAnswer(i -> {
            // 根据操作后快照判断是否进入本分支（after.get()）；条件触发则当前数据库有效权限不足。
            if (after.get()) throw new ApiException(ErrorCode.ACCESS_DENIED, "Current authority required.");
            // 返回当前操作身份。
            return actor;
        }
        );
        // 执行本场景业务入口并核对指定错误码，确认失败不会伪装为成功。
        expect(() -> service.updateMetadata(12, "MANUAL", "Docs", null, 4), ErrorCode.ACCESS_DENIED);
        // 确认绝不调用：仅在未接收内容版本时按乐观锁更新知识源类型、标题和说明。
        verify(repository, never()).updateMetadata(anyLong(), anyString(), anyString(), any(), anyInt());
    }
    // 测试 receivedVersionThenCurrentGrantRevocationIsDeniedNotRuleViolation：当前权限在处理中撤销时必须阻止结果泄露或成功提交。
    @Test void receivedVersionThenCurrentGrantRevocationIsDeniedNotRuleViolation() {
        // 建立 after（操作后快照）：线程可见的测试状态标记。
        var after = new java.util.concurrent.atomic.AtomicBoolean();
        // 模拟 读取未删除知识源及历史版本数量和生效版本摘要；本场景返回 source("ENABLED", 4)（来源数据）。
        when(repository.findById(12)).thenReturn(source("ENABLED", 4));
        // 模拟 判断知识源是否已接收任何内容版本，已接收后禁止改绑基础信息；按当前测试回调模拟处理中状态变化。
        when(repository.hasVersion(12)).thenAnswer(i -> { after.set(true); return true; });
        // 模拟 重新确认操作身份与当前有效权限，阻止撤权后返回数据或提交成功。
        when(authorization.recheck(actor)).thenAnswer(i -> {
            // 根据操作后快照判断是否进入本分支（after.get()）；条件触发则当前数据库有效权限不足。
            if (after.get()) throw new ApiException(ErrorCode.ACCESS_DENIED, "Current authority required.");
            // 返回当前操作身份。
            return actor;
        }
        );
        // 执行本场景业务入口并核对指定错误码，确认失败不会伪装为成功。
        expect(() -> service.updateMetadata(12, "MANUAL", "Docs", null, 4), ErrorCode.ACCESS_DENIED);
        // 确认绝不调用：仅在未接收内容版本时按乐观锁更新知识源类型、标题和说明。
        verify(repository, never()).updateMetadata(anyLong(), anyString(), anyString(), any(), anyInt());
    }
    // 测试 updateMetadataLookupFailureIsSanitized：故障保持明确错误与可恢复状态。
    @Test void updateMetadataLookupFailureIsSanitized() {
        // 模拟 读取未删除知识源及历史版本数量和生效版本摘要；本场景注入依赖失败。
        when(repository.findById(12)).thenThrow(new org.springframework.dao.DataAccessResourceFailureException("private SQL"));
        // 执行本场景业务入口并核对指定错误码，确认失败不会伪装为成功。
        expect(() -> service.updateMetadata(12, "MANUAL", "Docs", null, 4), ErrorCode.DEPENDENCY_UNAVAILABLE);
        // 确认绝不调用：仅在未接收内容版本时按乐观锁更新知识源类型、标题和说明。
        verify(repository, never()).updateMetadata(anyLong(), anyString(), anyString(), any(), anyInt());
    }
    // 测试 invalidUpdateProductIdIsRejectedBeforeAuthorization：非法输入在触及后续业务副作用前被拒绝。
    @Test void invalidUpdateProductIdIsRejectedBeforeAuthorization() {
        // 执行本场景业务入口并核对指定错误码，确认失败不会伪装为成功。
        expect(() -> service.updateProduct(12, "0", 4), ErrorCode.VALIDATION_FAILED);
        // 确认绝不调用：读取当前登录用户的数据库知识管理角色，拒绝缓存权限冒充有效授权。
        verify(authorization, never()).requireManager();
        // 确认绝不调用：读取未删除知识源及历史版本数量和生效版本摘要。
        verify(repository, never()).findById(anyLong());
    }
    // 测试 invalidUpdateProductVersionIsRejectedBeforeAuthorization：非法输入在触及后续业务副作用前被拒绝。
    @Test void invalidUpdateProductVersionIsRejectedBeforeAuthorization() {
        // 执行本场景业务入口并核对指定错误码，确认失败不会伪装为成功。
        expect(() -> service.updateProduct(12, null, Integer.MAX_VALUE), ErrorCode.VALIDATION_FAILED);
        // 确认绝不调用：读取当前登录用户的数据库知识管理角色，拒绝缓存权限冒充有效授权。
        verify(authorization, never()).requireManager();
        // 确认绝不调用：读取未删除知识源及历史版本数量和生效版本摘要。
        verify(repository, never()).findById(anyLong());
    }
    // 测试 updateProductThenCurrentGrantRevocationRollsBackWrite：当前权限在处理中撤销时必须阻止结果泄露或成功提交。
    @Test void updateProductThenCurrentGrantRevocationRollsBackWrite() {
        // 计算并保存 before（操作前快照）：source("ENABLED", 4)（来源数据）。
        var before = source("ENABLED", 4);
        // 计算并保存 after（操作后快照）：source("ENABLED", 5)（来源数据）。
        var after = source("ENABLED", 5);
        // 模拟 读取未删除知识源及历史版本数量和生效版本摘要；本场景返回 before, after（操作前快照、操作后快照）。
        when(repository.findById(12)).thenReturn(before, after);
        // 模拟 在尚未接收版本且乐观锁匹配时调整知识源商品绑定；本场景返回 成立。
        when(repository.updateProduct(12, null, 4)).thenReturn(true);
        // 模拟 重新确认操作身份与当前有效权限，阻止撤权后返回数据或提交成功；本场景注入依赖失败。
        when(authorization.recheck(actor)).thenThrow(new ApiException(ErrorCode.ACCESS_DENIED, "Current authority required."));
        // 执行本场景业务入口并核对指定错误码，确认失败不会伪装为成功。
        expect(() -> service.updateProduct(12, null, 4), ErrorCode.ACCESS_DENIED);
        // 确认发生预期调用：在尚未接收版本且乐观锁匹配时调整知识源商品绑定。
        verify(repository).updateProduct(12, null, 4);
        // 确认绝不调用：把知识源变更前后的完整业务快照与实际操作身份写审计。
        verify(repository, never()).auditSource(anyLong(), anyString(), anyString(), anyString(), any(), any());
    }
    // 测试 missingUpdateProductSourceThenCurrentGrantRevocationIsDeniedNotNotFound：当前权限在处理中撤销时必须阻止结果泄露或成功提交。
    @Test void missingUpdateProductSourceThenCurrentGrantRevocationIsDeniedNotNotFound() {
        // 建立 after（操作后快照）：线程可见的测试状态标记。
        var after = new java.util.concurrent.atomic.AtomicBoolean();
        // 模拟 读取未删除知识源及历史版本数量和生效版本摘要；按当前测试回调模拟处理中状态变化。
        when(repository.findById(12)).thenAnswer(i -> { after.set(true); return null; });
        // 模拟 重新确认操作身份与当前有效权限，阻止撤权后返回数据或提交成功。
        when(authorization.recheck(actor)).thenAnswer(i -> {
            // 根据操作后快照判断是否进入本分支（after.get()）；条件触发则当前数据库有效权限不足。
            if (after.get()) throw new ApiException(ErrorCode.ACCESS_DENIED, "Current authority required.");
            // 返回当前操作身份。
            return actor;
        }
        );
        // 执行本场景业务入口并核对指定错误码，确认失败不会伪装为成功。
        expect(() -> service.updateProduct(12, null, 4), ErrorCode.ACCESS_DENIED);
        // 确认绝不调用：在尚未接收版本且乐观锁匹配时调整知识源商品绑定。
        verify(repository, never()).updateProduct(anyLong(), any(), anyInt());
    }
    // 测试 missingUpdateProductThenCurrentGrantRevocationIsDeniedNotNotFound：当前权限在处理中撤销时必须阻止结果泄露或成功提交。
    @Test void missingUpdateProductThenCurrentGrantRevocationIsDeniedNotNotFound() {
        // 建立 after（操作后快照）：线程可见的测试状态标记。
        var after = new java.util.concurrent.atomic.AtomicBoolean();
        // 模拟 读取未删除知识源及历史版本数量和生效版本摘要；本场景返回 source("ENABLED", 4)（来源数据）。
        when(repository.findById(12)).thenReturn(source("ENABLED", 4));
        // 模拟 检查商品存在且未被逻辑删除；按当前测试回调模拟处理中状态变化。
        when(repository.productAvailable(99)).thenAnswer(i -> { after.set(true); return false; });
        // 模拟 重新确认操作身份与当前有效权限，阻止撤权后返回数据或提交成功。
        when(authorization.recheck(actor)).thenAnswer(i -> {
            // 根据操作后快照判断是否进入本分支（after.get()）；条件触发则当前数据库有效权限不足。
            if (after.get()) throw new ApiException(ErrorCode.ACCESS_DENIED, "Current authority required.");
            // 返回当前操作身份。
            return actor;
        }
        );
        // 执行本场景业务入口并核对指定错误码，确认失败不会伪装为成功。
        expect(() -> service.updateProduct(12, "99", 4), ErrorCode.ACCESS_DENIED);
        // 确认绝不调用：在尚未接收版本且乐观锁匹配时调整知识源商品绑定。
        verify(repository, never()).updateProduct(anyLong(), any(), anyInt());
    }
    // 测试 receivedProductVersionThenCurrentGrantRevocationIsDeniedNotRuleViolation：当前权限在处理中撤销时必须阻止结果泄露或成功提交。
    @Test void receivedProductVersionThenCurrentGrantRevocationIsDeniedNotRuleViolation() {
        // 建立 after（操作后快照）：线程可见的测试状态标记。
        var after = new java.util.concurrent.atomic.AtomicBoolean();
        // 模拟 读取未删除知识源及历史版本数量和生效版本摘要；本场景返回 source("ENABLED", 4)（来源数据）。
        when(repository.findById(12)).thenReturn(source("ENABLED", 4));
        // 模拟 判断知识源是否已接收任何内容版本，已接收后禁止改绑基础信息；按当前测试回调模拟处理中状态变化。
        when(repository.hasVersion(12)).thenAnswer(i -> { after.set(true); return true; });
        // 模拟 重新确认操作身份与当前有效权限，阻止撤权后返回数据或提交成功。
        when(authorization.recheck(actor)).thenAnswer(i -> {
            // 根据操作后快照判断是否进入本分支（after.get()）；条件触发则当前数据库有效权限不足。
            if (after.get()) throw new ApiException(ErrorCode.ACCESS_DENIED, "Current authority required.");
            // 返回当前操作身份。
            return actor;
        }
        );
        // 执行本场景业务入口并核对指定错误码，确认失败不会伪装为成功。
        expect(() -> service.updateProduct(12, null, 4), ErrorCode.ACCESS_DENIED);
        // 确认绝不调用：在尚未接收版本且乐观锁匹配时调整知识源商品绑定。
        verify(repository, never()).updateProduct(anyLong(), any(), anyInt());
    }
    // 测试 updateProductLookupFailureIsSanitized：故障保持明确错误与可恢复状态。
    @Test void updateProductLookupFailureIsSanitized() {
        // 模拟 读取未删除知识源及历史版本数量和生效版本摘要；本场景注入依赖失败。
        when(repository.findById(12)).thenThrow(new org.springframework.dao.DataAccessResourceFailureException("private SQL"));
        // 执行本场景业务入口并核对指定错误码，确认失败不会伪装为成功。
        expect(() -> service.updateProduct(12, null, 4), ErrorCode.DEPENDENCY_UNAVAILABLE);
        // 确认绝不调用：在尚未接收版本且乐观锁匹配时调整知识源商品绑定。
        verify(repository, never()).updateProduct(anyLong(), any(), anyInt());
    }
    // 测试 invalidUpdateStatusIsRejectedBeforeAuthorization：非法输入在触及后续业务副作用前被拒绝。
    @Test void invalidUpdateStatusIsRejectedBeforeAuthorization() {
        // 执行本场景业务入口并核对指定错误码，确认失败不会伪装为成功。
        expect(() -> service.updateStatus(12, "ARCHIVED", 4), ErrorCode.VALIDATION_FAILED);
        // 确认绝不调用：读取当前登录用户的数据库知识管理角色，拒绝缓存权限冒充有效授权。
        verify(authorization, never()).requireManager();
        // 确认绝不调用：读取未删除知识源及历史版本数量和生效版本摘要。
        verify(repository, never()).findById(anyLong());
    }
    // 测试 invalidUpdateStatusVersionIsRejectedBeforeAuthorization：非法输入在触及后续业务副作用前被拒绝。
    @Test void invalidUpdateStatusVersionIsRejectedBeforeAuthorization() {
        // 执行本场景业务入口并核对指定错误码，确认失败不会伪装为成功。
        expect(() -> service.updateStatus(12, "DISABLED", Integer.MAX_VALUE), ErrorCode.VALIDATION_FAILED);
        // 确认绝不调用：读取当前登录用户的数据库知识管理角色，拒绝缓存权限冒充有效授权。
        verify(authorization, never()).requireManager();
        // 确认绝不调用：读取未删除知识源及历史版本数量和生效版本摘要。
        verify(repository, never()).findById(anyLong());
    }
    // 测试 invalidUpdateStatusSourceIdIsRejectedBeforeAuthorization：非法输入在触及后续业务副作用前被拒绝。
    @Test void invalidUpdateStatusSourceIdIsRejectedBeforeAuthorization() {
        // 执行本场景业务入口并核对指定错误码，确认失败不会伪装为成功。
        expect(() -> service.updateStatus(0, "DISABLED", 4), ErrorCode.VALIDATION_FAILED);
        // 确认绝不调用：读取当前登录用户的数据库知识管理角色，拒绝缓存权限冒充有效授权。
        verify(authorization, never()).requireManager();
        // 确认绝不调用：读取未删除知识源及历史版本数量和生效版本摘要。
        verify(repository, never()).findById(anyLong());
    }
    // 测试 updateStatusThenCurrentGrantRevocationRollsBackWrite：当前权限在处理中撤销时必须阻止结果泄露或成功提交。
    @Test void updateStatusThenCurrentGrantRevocationRollsBackWrite() {
        // 模拟 读取未删除知识源及历史版本数量和生效版本摘要；本场景返回 source("ENABLED", 4), source("DISABLED", 5)（来源数据）。
        when(repository.findById(12)).thenReturn(source("ENABLED", 4), source("DISABLED", 5));
        // 模拟 按乐观锁启停知识源，停用时同时阻止未完成索引任务继续；本场景返回 成立。
        when(repository.updateStatus(12, "DISABLED", 4)).thenReturn(true);
        // 模拟 重新确认操作身份与当前有效权限，阻止撤权后返回数据或提交成功；本场景注入依赖失败。
        when(authorization.recheck(actor)).thenThrow(new ApiException(ErrorCode.ACCESS_DENIED, "Current authority required."));
        // 执行本场景业务入口并核对指定错误码，确认失败不会伪装为成功。
        expect(() -> service.updateStatus(12, "DISABLED", 4), ErrorCode.ACCESS_DENIED);
        // 确认发生预期调用：按乐观锁启停知识源，停用时同时阻止未完成索引任务继续。
        verify(repository).updateStatus(12, "DISABLED", 4);
        // 确认绝不调用：把知识源变更前后的完整业务快照与实际操作身份写审计。
        verify(repository, never()).auditSource(anyLong(), anyString(), anyString(), anyString(), any(), any());
    }
    // 测试 missingUpdateStatusThenCurrentGrantRevocationIsDeniedNotNotFound：当前权限在处理中撤销时必须阻止结果泄露或成功提交。
    @Test void missingUpdateStatusThenCurrentGrantRevocationIsDeniedNotNotFound() {
        // 建立 after（操作后快照）：线程可见的测试状态标记。
        var after = new java.util.concurrent.atomic.AtomicBoolean();
        // 模拟 读取未删除知识源及历史版本数量和生效版本摘要；按当前测试回调模拟处理中状态变化。
        when(repository.findById(12)).thenAnswer(i -> { after.set(true); return null; });
        // 模拟 重新确认操作身份与当前有效权限，阻止撤权后返回数据或提交成功。
        when(authorization.recheck(actor)).thenAnswer(i -> {
            // 根据操作后快照判断是否进入本分支（after.get()）；条件触发则当前数据库有效权限不足。
            if (after.get()) throw new ApiException(ErrorCode.ACCESS_DENIED, "Current authority required.");
            // 返回当前操作身份。
            return actor;
        }
        );
        // 执行本场景业务入口并核对指定错误码，确认失败不会伪装为成功。
        expect(() -> service.updateStatus(12, "DISABLED", 4), ErrorCode.ACCESS_DENIED);
        // 确认绝不调用：按乐观锁启停知识源，停用时同时阻止未完成索引任务继续。
        verify(repository, never()).updateStatus(anyLong(), anyString(), anyInt());
    }
    // 测试 sameStatusThenCurrentGrantRevocationIsDeniedNotConflict：当前权限在处理中撤销时必须阻止结果泄露或成功提交。
    @Test void sameStatusThenCurrentGrantRevocationIsDeniedNotConflict() {
        // 建立 after（操作后快照）：线程可见的测试状态标记。
        var after = new java.util.concurrent.atomic.AtomicBoolean();
        // 模拟 读取未删除知识源及历史版本数量和生效版本摘要；按当前测试回调模拟处理中状态变化。
        when(repository.findById(12)).thenAnswer(i -> { after.set(true); return source("DISABLED", 4); });
        // 模拟 重新确认操作身份与当前有效权限，阻止撤权后返回数据或提交成功。
        when(authorization.recheck(actor)).thenAnswer(i -> {
            // 根据操作后快照判断是否进入本分支（after.get()）；条件触发则当前数据库有效权限不足。
            if (after.get()) throw new ApiException(ErrorCode.ACCESS_DENIED, "Current authority required.");
            // 返回当前操作身份。
            return actor;
        }
        );
        // 执行本场景业务入口并核对指定错误码，确认失败不会伪装为成功。
        expect(() -> service.updateStatus(12, "DISABLED", 4), ErrorCode.ACCESS_DENIED);
        // 确认绝不调用：按乐观锁启停知识源，停用时同时阻止未完成索引任务继续。
        verify(repository, never()).updateStatus(anyLong(), anyString(), anyInt());
    }
    // 测试 updateStatusLookupFailureIsSanitized：故障保持明确错误与可恢复状态。
    @Test void updateStatusLookupFailureIsSanitized() {
        // 模拟 读取未删除知识源及历史版本数量和生效版本摘要；本场景注入依赖失败。
        when(repository.findById(12)).thenThrow(new org.springframework.dao.DataAccessResourceFailureException("private SQL"));
        // 执行本场景业务入口并核对指定错误码，确认失败不会伪装为成功。
        expect(() -> service.updateStatus(12, "DISABLED", 4), ErrorCode.DEPENDENCY_UNAVAILABLE);
        // 确认绝不调用：按乐观锁启停知识源，停用时同时阻止未完成索引任务继续。
        verify(repository, never()).updateStatus(anyLong(), anyString(), anyInt());
    }
    // 按当前测试参数执行对应创建或更新业务。
    private void act(String action,int version) {
        // 按当前操作或故障注入类型选择对应业务路径。
        switch(action) {
            // 将该枚举、文档格式或错误分类映射到本分支约定的处理值。
            case "create" -> service.create("DOCS",null,"MANUAL","Docs",null);
            // 将该枚举、文档格式或错误分类映射到本分支约定的处理值。
            case "product" -> service.updateProduct(12,null,version);
            // 将该枚举、文档格式或错误分类映射到本分支约定的处理值。
            case "metadata" -> service.updateMetadata(12,"MANUAL","Docs",null,version);
            // 将该枚举、文档格式或错误分类映射到本分支约定的处理值。
            default -> service.updateStatus(12,"DISABLED",version);
        }
    }
    // 执行传入业务动作并核对期望错误类型或错误码。
    private void expect(org.assertj.core.api.ThrowableAssert.ThrowingCallable action,ErrorCode code) {
        // 执行应失败的业务动作，断言其异常类型和稳定错误分类。
        assertThatThrownBy(action).isInstanceOf(ApiException.class).satisfies(e -> assertThat(((ApiException)e).errorCode()).isEqualTo(code))
                // 断言对外错误消息不包含本场景注入的内部敏感诊断。
                .hasMessageNotContaining("private SQL");
    }

    // 读取指定知识源并要求其存在且处于启用状态。
    private KnowledgeSourceSummary source(String status, int version) {
        // 返回知识源基础信息、乐观锁版本和内容版本统计。
        return new KnowledgeSourceSummary(12L, "DOCS", null, "MANUAL", "Docs", null,
                // 声明或接收 version：版本信息；null：null。
                status, version, 0L, null, null);
    }
}
