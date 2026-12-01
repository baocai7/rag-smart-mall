// 文件管理模块：模块边界。
package com.example.smartmall.file;

// 引入 *：AssertJ 结果与异常断言。
import static org.assertj.core.api.Assertions.*;
// 引入 *：Mockito 依赖模拟与交互验证。
import static org.mockito.Mockito.*;
// 引入 *：Mockito 依赖模拟与交互验证。
import static org.mockito.ArgumentMatchers.*;

// 引入 KnowledgeUploadCleanupTransactions：在短事务内校验上传所有者、当前权限、文件指纹和租约，登记清理意图、删除预算与最终审计回执。
import com.example.smartmall.file.application.KnowledgeUploadCleanupTransactions;
// 引入 *：文件模块业务服务与内部结果类型。
import com.example.smartmall.file.application.KnowledgeUploadCleanupTransactions.*;
// 引入 *：文件模块领域模型与持久化端口。
import com.example.smartmall.file.domain.*;
// 引入 *：文件模块领域模型与持久化端口。
import com.example.smartmall.file.domain.KnowledgeUploadCleanupRepository.*;
// 引入 MinioProperties：绑定对象存储配置，给连接、写入和读取设置有限超时，并在启用时检查必需字段。
import com.example.smartmall.file.infrastructure.storage.MinioProperties;
// 引入 KnowledgeManagementAuthorization：以当前登录用户和数据库实时有效角色判定知识管理权限，并在操作完成前重新校验同一身份。
import com.example.smartmall.knowledge.application.KnowledgeManagementAuthorization;
// 引入 *：文件模块共享测试与业务类型。
import com.example.smartmall.shared.error.*;
// 引入 *：文件模块共享测试与业务类型。
import com.example.smartmall.shared.security.*;
// 引入 *：UTC 时间、时长和租约截止时间计算。
import java.time.*;
// 引入 *：集合、可选值及数据校验。
import java.util.*;
// 引入 *：线程调度、心跳与并发控制。
import java.util.concurrent.atomic.*;
// 引入 ParameterizedTest：JUnit 测试生命周期与场景标记。
import org.junit.jupiter.params.ParameterizedTest;
// 引入 EnumSource：JUnit 测试生命周期与场景标记。
import org.junit.jupiter.params.provider.EnumSource;
// 引入 DataAccessResourceFailureException：DataAccessResourceFailureException 提供的类型或方法支持。
import org.springframework.dao.DataAccessResourceFailureException;

// 验证KnowledgeUploadCleanupAuditFinalAuthority的正常路径、边界与失败保护。
class KnowledgeUploadCleanupAuditFinalAuthorityTests {
    // Fault 的业务数据快照。
    enum Fault {
        // 声明 IDENTITY，承载当前方法或结果结构的对应业务数据。
        REVOKE, IDENTITY, DEPENDENCY }

    // 使用多组输入重复验证同一业务约束。
    @ParameterizedTest @EnumSource(Fault.class)
    // 测试 requestedAuditThenCurrentAuthorityPreventsSuccess：审计写入与实际权限和业务变更保持一致。
    void requestedAuditThenCurrentAuthorityPreventsSuccess(Fault fault) {
        // 计算并保存 fixture（测试业务样本）：faulted("KNOWLEDGE_UPLOAD_CLEANUP_REQUESTED",fault)。
        var fixture=faulted("KNOWLEDGE_UPLOAD_CLEANUP_REQUESTED",fault);
        // 执行本场景业务入口并核对指定错误码，确认失败不会伪装为成功。
        expect(fixture,code(fault),fixture::claim);
        // 检查打开私有对象输入流，调用者负责关闭；要求精确等于 1。
        assertThat(fixture.audits.get()).isEqualTo(1);
        // 确认发生预期调用：把本次分配的标识及业务字段写入对应持久化记录。
        verify(fixture.repository).insert(anyLong(),eq(1L),eq(7L),anyString(),any());
        // 确认发生预期调用：将明确操作、实际角色及状态变化写入审计记录。
        verify(fixture.repository).audit(eq("KNOWLEDGE_UPLOAD_CLEANUP_REQUESTED"),anyLong(),eq(1L),eq(7L),eq("PRODUCT_OPERATOR"),eq("trace"),eq("PENDING"),eq(0),isNull(),isNull());
        // 确认绝不调用：将明确操作、实际角色及状态变化写入审计记录。
        verify(fixture.repository,never()).audit(eq("KNOWLEDGE_UPLOAD_CLEANUP_CLAIMED"),anyLong(),anyLong(),anyLong(),any(),any(),any(),anyInt(),any(),any());
        // 确认绝不调用：保存清理任务状态、租约、累计尝试次数和结果。
        verify(fixture.repository,never()).save(anyLong(),anyString(),anyInt(),any(),any(),any(),any(),any(),any());
    }

    // 使用多组输入重复验证同一业务约束。
    @ParameterizedTest @EnumSource(Fault.class)
    // 测试 claimedAuditThenCurrentAuthorityPreventsSuccess：审计写入与实际权限和业务变更保持一致。
    void claimedAuditThenCurrentAuthorityPreventsSuccess(Fault fault) {
        // 计算并保存 fixture（测试业务样本）：faulted("KNOWLEDGE_UPLOAD_CLEANUP_CLAIMED",fault)。
        var fixture=faulted("KNOWLEDGE_UPLOAD_CLEANUP_CLAIMED",fault);
        // 执行本场景业务入口并核对指定错误码，确认失败不会伪装为成功。
        expect(fixture,code(fault),fixture::claim);
        // 检查打开私有对象输入流，调用者负责关闭；要求精确等于 1。
        assertThat(fixture.audits.get()).isEqualTo(1);
        // 确认发生预期调用：把本次分配的标识及业务字段写入对应持久化记录。
        verify(fixture.repository).insert(anyLong(),eq(1L),eq(7L),anyString(),any());
        // 确认发生预期调用：保存清理任务状态、租约、累计尝试次数和结果。
        verify(fixture.repository).save(anyLong(),eq("RUNNING"),eq(0),anyString(),any(),isNull(),isNull(),isNull(),any());
        // 确认发生预期调用：将明确操作、实际角色及状态变化写入审计记录。
        verify(fixture.repository).audit(eq("KNOWLEDGE_UPLOAD_CLEANUP_REQUESTED"),anyLong(),eq(1L),eq(7L),eq("PRODUCT_OPERATOR"),eq("trace"),eq("PENDING"),eq(0),isNull(),isNull());
        // 确认发生预期调用：将明确操作、实际角色及状态变化写入审计记录。
        verify(fixture.repository).audit(eq("KNOWLEDGE_UPLOAD_CLEANUP_CLAIMED"),anyLong(),eq(1L),eq(7L),eq("PRODUCT_OPERATOR"),eq("trace"),eq("RUNNING"),eq(0),isNull(),isNull());
    }

    // 使用多组输入重复验证同一业务约束。
    @ParameterizedTest @EnumSource(Fault.class)
    // 测试 deleteAttemptAuditThenCurrentAuthorityPreventsSuccess：审计写入与实际权限和业务变更保持一致。
    void deleteAttemptAuditThenCurrentAuthorityPreventsSuccess(Fault fault) {
        // 计算并保存 fixture（测试业务样本）：faulted("KNOWLEDGE_UPLOAD_DELETE_ATTEMPT_REGISTERED",fault)。
        var fixture=faulted("KNOWLEDGE_UPLOAD_DELETE_ATTEMPT_REGISTERED",fault);
        // 计算并保存 claim（本 worker 持有的任务领取凭据）：测试业务样本的本 worker 持有的任务领取凭据。
        Claim claim=fixture.claim();
        // 执行本场景业务入口并核对指定错误码，确认失败不会伪装为成功。
        expect(fixture,code(fault),()->fixture.service.reserveDelete(claim,fixture.authority,"trace"));
        // 检查打开私有对象输入流，调用者负责关闭；要求精确等于 1。
        assertThat(fixture.audits.get()).isEqualTo(1);
        // 确认发生预期调用：保存清理任务状态、租约、累计尝试次数和结果。
        verify(fixture.repository).save(anyLong(),eq("RUNNING"),eq(1),anyString(),any(),isNull(),isNull(),isNull(),any());
        // 确认发生预期调用：将明确操作、实际角色及状态变化写入审计记录。
        verify(fixture.repository).audit(eq("KNOWLEDGE_UPLOAD_DELETE_ATTEMPT_REGISTERED"),anyLong(),eq(1L),eq(7L),eq("PRODUCT_OPERATOR"),eq("trace"),eq("RUNNING"),eq(1),isNull(),isNull());
        // 确认绝不调用：将明确操作、实际角色及状态变化写入审计记录。
        verify(fixture.repository,never()).audit(eq("KNOWLEDGE_UPLOAD_CLEANUP_REVIEW_REQUIRED"),anyLong(),anyLong(),anyLong(),any(),any(),any(),anyInt(),any(),any());
    }

    // 使用多组输入重复验证同一业务约束。
    @ParameterizedTest @EnumSource(Fault.class)
    // 测试 reviewRequiredAuditThenCurrentAuthorityPreventsSuccess：审计写入与实际权限和业务变更保持一致。
    void reviewRequiredAuditThenCurrentAuthorityPreventsSuccess(Fault fault) {
        // 建立 fixture（测试业务样本）：Fixture 数据。
        var fixture=new Fixture("KNOWLEDGE_UPLOAD_CLEANUP_REVIEW_REQUIRED");
        // 计算并保存 claim（本 worker 持有的任务领取凭据）：测试业务样本的本 worker 持有的任务领取凭据。
        Claim claim=fixture.claim();
        // 按明确的起止边界逐项遍历，检查当前页、字符、片段或向量下标。
        for(int n=0;n<3;n++)assertThat(fixture.service.reserveDelete(claim,fixture.authority,"trace")).isTrue();
        // 在审计写入结束后注入撤权、换身份或数据库故障，验证最后一次权限复核。
        fixture.afterAudit=switch(fault) {
            // 将该枚举、文档格式或错误分类映射到本分支约定的处理值。
            case REVOKE -> () -> fixture.allowed.set(false);
            // 将该枚举、文档格式或错误分类映射到本分支约定的处理值。
            case IDENTITY -> () -> fixture.actor.set(8);
            // 将该枚举、文档格式或错误分类映射到本分支约定的处理值。
            case DEPENDENCY -> () -> fixture.broken.set(true);
        }
        ;
        // 执行本场景业务入口并核对指定错误码，确认失败不会伪装为成功。
        expect(fixture,code(fault),()->fixture.service.reserveDelete(claim,fixture.authority,"trace"));
        // 检查打开私有对象输入流，调用者负责关闭；要求精确等于 1。
        assertThat(fixture.audits.get()).isEqualTo(1);
        // 确认发生预期调用：保存清理任务状态、租约、累计尝试次数和结果。
        verify(fixture.repository).save(anyLong(),eq("REVIEW_REQUIRED"),eq(3),isNull(),isNull(),isNull(),eq("DELETE_BUDGET_EXHAUSTED"),isNull(),any());
        // 确认发生预期调用：将明确操作、实际角色及状态变化写入审计记录。
        verify(fixture.repository).audit(eq("KNOWLEDGE_UPLOAD_CLEANUP_REVIEW_REQUIRED"),anyLong(),eq(1L),eq(7L),eq("PRODUCT_OPERATOR"),eq("trace"),eq("REVIEW_REQUIRED"),eq(3),isNull(),eq("DELETE_BUDGET_EXHAUSTED"));
    }

    // 使用多组输入重复验证同一业务约束。
    @ParameterizedTest @EnumSource(Fault.class)
    // 测试 listReadThenCurrentAuthorityWithholdsPage：当前有效授权必须优先于旧身份快照。
    void listReadThenCurrentAuthorityWithholdsPage(Fault fault) {
        // 计算并保存 fixture（测试业务样本）：faulted("LIST",fault)。
        var fixture=faulted("LIST",fault);
        // 执行本场景业务入口并核对指定错误码，确认失败不会伪装为成功。
        expect(fixture,code(fault),()->fixture.service.list(null,10,fixture.authority));
        // 检查打开私有对象输入流，调用者负责关闭；要求精确等于 1。
        assertThat(fixture.audits.get()).isEqualTo(1);
        // 确认发生预期调用：按所有者与桶使用标识游标读取有限上传条目。
        verify(fixture.repository).listOwned(eq(7L),eq("synthetic"),isNull(),eq(11));
    }

    // 使用多组输入重复验证同一业务约束。
    @ParameterizedTest @EnumSource(Fault.class)
    // 测试 detailReadThenCurrentAuthorityWithholdsView：当前有效授权必须优先于旧身份快照。
    void detailReadThenCurrentAuthorityWithholdsView(Fault fault) {
        // 计算并保存 fixture（测试业务样本）：faulted("DETAIL",fault)。
        var fixture=faulted("DETAIL",fault);
        // 执行本场景业务入口并核对指定错误码，确认失败不会伪装为成功。
        expect(fixture,code(fault),()->fixture.service.detail(1,fixture.authority));
        // 检查打开私有对象输入流，调用者负责关闭；要求精确等于 1。
        assertThat(fixture.audits.get()).isEqualTo(1);
        // 确认发生预期调用：限定上传所有者和配置桶读取文件，可选择加锁。
        verify(fixture.repository).findOwned(eq(1L),eq(7L),eq("synthetic"),eq(false));
    }

    // 使用多组输入重复验证同一业务约束。
    @ParameterizedTest @EnumSource(Fault.class)
    // 验证详情缺失时在返回未找到错误前仍复核当前权限。
    void missingDetailRecheckPrecedesNotFound(Fault fault) {
        // 计算并保存 fixture（测试业务样本）：faulted("MISSING_DETAIL",fault)。
        var fixture=faulted("MISSING_DETAIL",fault);
        // 执行本场景业务入口并核对指定错误码，确认失败不会伪装为成功。
        expect(fixture,code(fault),()->fixture.service.detail(1,fixture.authority));
        // 检查打开私有对象输入流，调用者负责关闭；要求精确等于 1。
        assertThat(fixture.audits.get()).isEqualTo(1);
        // 确认发生预期调用：限定上传所有者和配置桶读取文件，可选择加锁。
        verify(fixture.repository).findOwned(eq(1L),eq(7L),eq("synthetic"),eq(false));
        // 确认绝不调用：读取指定文件的唯一清理任务，可选择加锁。
        verify(fixture.repository,never()).findTask(anyLong(),anyBoolean());
    }

    // 使用多组输入重复验证同一业务约束。
    @ParameterizedTest @EnumSource(Fault.class)
    // 测试 validateReadThenCurrentAuthorityWithholdsAddress：当前有效授权必须优先于旧身份快照。
    void validateReadThenCurrentAuthorityWithholdsAddress(Fault fault) {
        // 计算并保存 fixture（测试业务样本）：faulted("VALIDATE",fault)。
        var fixture=faulted("VALIDATE",fault);
        // 计算并保存 claim（本 worker 持有的任务领取凭据）：测试业务样本的本 worker 持有的任务领取凭据。
        Claim claim=fixture.claim();
        // 执行本场景业务入口并核对指定错误码，确认失败不会伪装为成功。
        expect(fixture,code(fault),()->fixture.service.validate(claim,fixture.authority));
        // 检查打开私有对象输入流，调用者负责关闭；要求精确等于 1。
        assertThat(fixture.audits.get()).isEqualTo(1);
        // 确认发生预期调用：读取指定文件的唯一清理任务，可选择加锁。
        verify(fixture.repository,atLeastOnce()).findTask(eq(1L),eq(true));
    }

    // 使用多组输入重复验证同一业务约束。
    @ParameterizedTest @EnumSource(Fault.class)
    // 测试 completedClaimReadThenCurrentAuthorityWithholdsView：当前有效授权必须优先于旧身份快照。
    void completedClaimReadThenCurrentAuthorityWithholdsView(Fault fault) {
        // 建立 fixture（测试业务样本）：Fixture 数据。
        var fixture=new Fixture("CLAIM_COMPLETED");
        // 计算并保存 claim（本 worker 持有的任务领取凭据）：测试业务样本的本 worker 持有的任务领取凭据。
        Claim claim=fixture.claim();
        // 在当前租约下先持久累计一次删除许可，最多发出三次物理删除。
        fixture.service.reserveDelete(claim,fixture.authority,"trace");
        // 确认对象不存在后原子提交文件逻辑删除、清理完成状态和审计。
        fixture.service.complete(claim,"DELETE_CONFIRMED",fixture.authority,"trace");
        // 使用 audits 的 set 处理当前参数，结果用于本段业务约束校验。
        fixture.audits.set(0);
        // 在审计写入结束后注入撤权、换身份或数据库故障，验证最后一次权限复核。
        fixture.afterAudit=switch(fault) {
            // 将该枚举、文档格式或错误分类映射到本分支约定的处理值。
            case REVOKE -> () -> fixture.allowed.set(false);
            // 将该枚举、文档格式或错误分类映射到本分支约定的处理值。
            case IDENTITY -> () -> fixture.actor.set(8);
            // 将该枚举、文档格式或错误分类映射到本分支约定的处理值。
            case DEPENDENCY -> () -> fixture.broken.set(true);
        }
        ;
        // 执行本场景业务入口并核对指定错误码，确认失败不会伪装为成功。
        expect(fixture,code(fault),()->fixture.service.claim(1,claim.fingerprint(),fixture.authority,"trace"));
        // 检查打开私有对象输入流，调用者负责关闭；要求精确等于 1。
        assertThat(fixture.audits.get()).isEqualTo(1);
        // 确认发生预期调用：读取指定文件的唯一清理任务，可选择加锁。
        verify(fixture.repository,atLeastOnce()).findTask(eq(1L),eq(true));
    }

    // 使用多组输入重复验证同一业务约束。
    @ParameterizedTest @EnumSource(Fault.class)
    // 测试 recordedCompletionReadThenCurrentAuthorityWithholdsView：当前有效授权必须优先于旧身份快照。
    void recordedCompletionReadThenCurrentAuthorityWithholdsView(Fault fault) {
        // 建立 fixture（测试业务样本）：Fixture 数据。
        var fixture=new Fixture("COMPLETED_RECEIPT");
        // 计算并保存 claim（本 worker 持有的任务领取凭据）：测试业务样本的本 worker 持有的任务领取凭据。
        Claim claim=fixture.claim();
        // 在当前租约下先持久累计一次删除许可，最多发出三次物理删除。
        fixture.service.reserveDelete(claim,fixture.authority,"trace");
        // 确认对象不存在后原子提交文件逻辑删除、清理完成状态和审计。
        fixture.service.complete(claim,"DELETE_CONFIRMED",fixture.authority,"trace");
        // 使用 audits 的 set 处理当前参数，结果用于本段业务约束校验。
        fixture.audits.set(0);
        // 在审计写入结束后注入撤权、换身份或数据库故障，验证最后一次权限复核。
        fixture.afterAudit=switch(fault) {
            // 将该枚举、文档格式或错误分类映射到本分支约定的处理值。
            case REVOKE -> () -> fixture.allowed.set(false);
            // 将该枚举、文档格式或错误分类映射到本分支约定的处理值。
            case IDENTITY -> () -> fixture.actor.set(8);
            // 将该枚举、文档格式或错误分类映射到本分支约定的处理值。
            case DEPENDENCY -> () -> fixture.broken.set(true);
        }
        ;
        // 执行本场景业务入口并核对指定错误码，确认失败不会伪装为成功。
        expect(fixture,code(fault),()->fixture.service.completedIfRecorded(claim,fixture.authority));
        // 检查打开私有对象输入流，调用者负责关闭；要求精确等于 1。
        assertThat(fixture.audits.get()).isEqualTo(1);
        // 确认发生预期调用：读取指定文件的唯一清理任务，可选择加锁。
        verify(fixture.repository,atLeastOnce()).findTask(eq(1L),eq(false));
    }

    // 使用多组输入重复验证同一业务约束。
    @ParameterizedTest @EnumSource(Fault.class)
    // 测试 completionAuditThenCurrentAuthorityPreventsSuccess：审计写入与实际权限和业务变更保持一致。
    void completionAuditThenCurrentAuthorityPreventsSuccess(Fault fault) {
        // 计算并保存 fixture（测试业务样本）：faulted("KNOWLEDGE_UPLOAD_CLEANUP_COMPLETED",fault)。
        var fixture=faulted("KNOWLEDGE_UPLOAD_CLEANUP_COMPLETED",fault);
        // 计算并保存 claim（本 worker 持有的任务领取凭据）：测试业务样本的本 worker 持有的任务领取凭据。
        Claim claim=fixture.claim();
        // 在当前租约下先持久累计一次删除许可，最多发出三次物理删除。
        fixture.service.reserveDelete(claim,fixture.authority,"trace");
        // 执行本场景业务入口并核对指定错误码，确认失败不会伪装为成功。
        expect(fixture,code(fault),()->fixture.service.complete(claim,"DELETE_CONFIRMED",fixture.authority,"trace"));
        // 检查打开私有对象输入流，调用者负责关闭；要求精确等于 1。
        assertThat(fixture.audits.get()).isEqualTo(1);
        // 确认发生预期调用：以精确身份和允许状态为条件登记文件逻辑删除。
        verify(fixture.repository).markDeleted(eq(1L),any());
        // 确认发生预期调用：保存清理任务状态、租约、累计尝试次数和结果。
        verify(fixture.repository).save(anyLong(),eq("COMPLETED"),eq(1),isNull(),isNull(),eq("DELETE_CONFIRMED"),isNull(),any(),any());
        // 确认发生预期调用：将明确操作、实际角色及状态变化写入审计记录。
        verify(fixture.repository).audit(eq("KNOWLEDGE_UPLOAD_CLEANUP_COMPLETED"),anyLong(),eq(1L),eq(7L),eq("PRODUCT_OPERATOR"),eq("trace"),eq("COMPLETED"),eq(1),eq("DELETE_CONFIRMED"),isNull());
    }

    // 提取或归一化稳定错误分类，避免暴露底层异常内容。
    ErrorCode code(Fault fault){
        // 返回fault==Fault.DEPENDENCY?ErrorCode.DEPENDENCY_UNAVAILABLE:ErrorCode.ACCESS_DENIED。
        return fault==Fault.DEPENDENCY?ErrorCode.DEPENDENCY_UNAVAILABLE:ErrorCode.ACCESS_DENIED;
    }
    // 按测试枚举选择最终权限复核时注入的故障。
    Fixture faulted(String watch,Fault fault){
        // 建立 fixture（测试业务样本）：Fixture 数据。
        var fixture=new Fixture(watch);
        // 在审计写入结束后注入撤权、换身份或数据库故障，验证最后一次权限复核。
        fixture.afterAudit=switch(fault) {
            // 将该枚举、文档格式或错误分类映射到本分支约定的处理值。
            case REVOKE -> () -> fixture.allowed.set(false);
            // 将该枚举、文档格式或错误分类映射到本分支约定的处理值。
            case IDENTITY -> () -> fixture.actor.set(8);
            // 将该枚举、文档格式或错误分类映射到本分支约定的处理值。
            case DEPENDENCY -> () -> fixture.broken.set(true);
        }
        ;
        // 返回测试业务样本。
        return fixture;
    }
    // 执行传入业务动作并核对期望错误类型或错误码。
    void expect(Fixture fixture,ErrorCode code,org.assertj.core.api.ThrowableAssert.ThrowingCallable work){
        // 执行应失败的业务动作，断言其异常类型和稳定错误分类。
        assertThatThrownBy(work).isInstanceOf(ApiException.class).satisfies(error->{
            // 检查((ApiException)error).errorCode()（稳定失败分类、稳定业务错误码）；要求精确等于 业务编码或错误码。
            assertThat(((ApiException)error).errorCode()).isEqualTo(code);
            // 检查error.getMessage()（稳定失败分类），下方断言限定预期状态或数据。
            assertThat(error.getMessage()).doesNotContain("private SQL detail");
        }
        );
    }

    // Fixture 的业务数据快照。
    static class Fixture {
        // 计算并保存 NOW（NOW）：LocalDateTime.of(2026,10,29,4,0)。
        static final LocalDateTime NOW=LocalDateTime.of(2026,10,29,4,0);
        // 建立 allowed（allowed）：线程可见的测试状态标记。
        final AtomicBoolean allowed=new AtomicBoolean(true),broken=new AtomicBoolean();
        // 建立 actor（当前操作身份）：AtomicLong 数据。
        final AtomicLong actor=new AtomicLong(7);
        // 建立 audits（audits）：AtomicInteger 数据。
        final AtomicInteger audits=new AtomicInteger();
        // 计算并保存 afterAudit（afterAudit）：()->{。
        Runnable afterAudit=()->{
        }
        ;
        // 创建 repository 的模拟依赖，用于限定外部交互和故障。
        final KnowledgeUploadCleanupRepository repository=mock(KnowledgeUploadCleanupRepository.class);
        // 创建 references 的模拟依赖，用于限定外部交互和故障。
        final KnowledgeUploadFileRepository references=mock(KnowledgeUploadFileRepository.class);
        // 建立 file（文件数据）：AtomicReference 数据。
        final AtomicReference<FileRow> file=new AtomicReference<>();
        // 建立 task（持久化的上传清理任务）：AtomicReference 数据。
        final AtomicReference<Task> task=new AtomicReference<>();
        // 声明或接收 service：当前接口依赖的业务服务。
        final KnowledgeUploadCleanupTransactions service;
        // 声明或接收 authority：每次访问时重新获取当前权限的回调。
        final java.util.function.Supplier<Actor> authority;
        // 构造读取或写入场景，按枚举配置目标缺失、审计回调及实时授权变化。
        Fixture(){
            // 复用本类型主构造器，补上默认解析器版本或超时配置。
            this("KNOWLEDGE_UPLOAD_CLEANUP_COMPLETED");
        }
        // 构造读取或写入场景，按枚举配置目标缺失、审计回调及实时授权变化。
        Fixture(String watch) {
            // 建立 principals（当前登录身份提供器）：()->Optional.of(new CurrentPrincipal(actor.get(),Set.of(),Set.of()))（当前操作身份）。
            CurrentPrincipalProvider principals=()->Optional.of(new CurrentPrincipal(actor.get(),Set.of(),Set.of()));
            // 建立 authorization（知识管理实时权限校验服务）：KnowledgeManagementAuthorization 数据。
            var authorization=new KnowledgeManagementAuthorization(id->mayManage()?"PRODUCT_OPERATOR":null,principals);
            // 更新 authority（每次访问时重新获取当前权限的回调）为()->{。
            authority=()->{
                // 计算并保存 manager（当前知识管理员身份）：读取当前登录用户的数据库知识管理角色，拒绝缓存权限冒充有效授权。
                var manager=authorization.requireManager();
                // 返回当前用户及数据库有效角色。
                return new Actor(manager.userId(),manager.role());
            }
            ;
            // 使用 文件数据 的 set 处理当前参数，结果用于本段业务约束校验。
            file.set(new FileRow(1,7,"synthetic","knowledge/9/2026/10/00000000-0000-0000-0000-000000000001.txt","unit.txt","text/plain",8,new byte[32],"FAILED",NOW.minusHours(1),null));
            // 模拟 限定上传所有者和配置桶读取文件，可选择加锁。
            when(repository.findOwned(eq(1L),eq(7L),eq("synthetic"),anyBoolean())).thenAnswer(i->{
                // 条件 "DETAIL".equals(watch)||"MISSING_DETAIL".equals(watch)) 决定当前分支。
                if("DETAIL".equals(watch)||"MISSING_DETAIL".equals(watch)){
                    // 使用 audits 的 incrementAndGet 处理当前参数，结果用于本段业务约束校验。
                    audits.incrementAndGet();
                    // 执行本次清理业务或租约检查回调。
                    afterAudit.run();
                    // 返回打开私有对象输入流，调用者负责关闭。
                    return "MISSING_DETAIL".equals(watch)?null:file.get();
                }
                // 返回打开私有对象输入流，调用者负责关闭。
                return file.get();
            }
            );
            // 模拟 按所有者与桶使用标识游标读取有限上传条目。
            when(repository.listOwned(eq(7L),eq("synthetic"),nullable(Long.class),anyInt())).thenAnswer(i->{
                // 条件 "LIST".equals(watch)) 决定当前分支。
                if("LIST".equals(watch)){
                    // 使用 audits 的 incrementAndGet 处理当前参数，结果用于本段业务约束校验。
                    audits.incrementAndGet();
                    // 执行本次清理业务或租约检查回调。
                    afterAudit.run();
                }
                // 返回固定样本或只读集合。
                return List.of(file.get());
            }
            );
            // 模拟 读取指定文件的唯一清理任务，可选择加锁。
            when(repository.findTask(eq(1L),anyBoolean())).thenAnswer(i->{
                // 计算并保存 current（本次读取的当前状态）：打开私有对象输入流，调用者负责关闭。
                Task current=task.get();
                // 根据本次读取的当前状态判断是否进入本分支（"VALIDATE".equals(watch)&&current!=null&&"RUNNING".equals(current.status()))）。
                if("VALIDATE".equals(watch)&&current!=null&&"RUNNING".equals(current.status())){
                    // 使用 audits 的 incrementAndGet 处理当前参数，结果用于本段业务约束校验。
                    audits.incrementAndGet();
                    // 执行本次清理业务或租约检查回调。
                    afterAudit.run();
                }
                // 根据本次读取的当前状态判断是否进入本分支（"COMPLETED_RECEIPT".equals(watch)&&current!=null&&"COMPLETED".equals(current.status()))）。
                if("COMPLETED_RECEIPT".equals(watch)&&current!=null&&"COMPLETED".equals(current.status())){
                    // 使用 audits 的 incrementAndGet 处理当前参数，结果用于本段业务约束校验。
                    audits.incrementAndGet();
                    // 执行本次清理业务或租约检查回调。
                    afterAudit.run();
                }
                // 根据本次读取的当前状态判断是否进入本分支（"CLAIM_COMPLETED".equals(watch)&&current!=null&&"COMPLETED".equals(current.status())&&Boolean.TRUE.equals(i.getArgument(1)))）。
                if("CLAIM_COMPLETED".equals(watch)&&current!=null&&"COMPLETED".equals(current.status())&&Boolean.TRUE.equals(i.getArgument(1))){
                    // 使用 audits 的 incrementAndGet 处理当前参数，结果用于本段业务约束校验。
                    audits.incrementAndGet();
                    // 执行本次清理业务或租约检查回调。
                    afterAudit.run();
                }
                // 返回本次读取的当前状态。
                return current;
            }
            );
            // 模拟 检查该任务与文件是否存在可用于重放的持久完成审计；本场景返回 成立。
            when(repository.hasCompletionReceipt(anyLong(),anyLong())).thenReturn(true);
            // 模拟 持久化的上传清理任务的 set 调用。
            doAnswer(i->{task.set(new Task(i.getArgument(0),1,7,i.getArgument(3),"PENDING",0,null,null,null,null,NOW,NOW,null));return null;}).when(repository).insert(anyLong(),anyLong(),anyLong(),anyString(),any());
            // 模拟 打开私有对象输入流，调用者负责关闭。
            doAnswer(i->{Task old=task.get();task.set(new Task(old.id(),1,7,old.fingerprint(),i.getArgument(1),i.getArgument(2),i.getArgument(3),i.getArgument(4),i.getArgument(5),i.getArgument(6),old.createdAt(),i.getArgument(8),i.getArgument(7)));return null;}).when(repository).save(anyLong(),anyString(),anyInt(),any(),any(),any(),any(),any(),any());
            // 模拟 以精确身份和允许状态为条件登记文件逻辑删除；按当前测试回调模拟处理中状态变化。
            when(repository.markDeleted(eq(1L),any())).thenAnswer(i->{file.set(new FileRow(1,7,"synthetic","knowledge/9/2026/10/00000000-0000-0000-0000-000000000001.txt","unit.txt","text/plain",8,new byte[32],"DELETED",file.get().createdAt(),NOW));return true;});
            // 注入当前依赖的失败或回调，覆盖下面的恢复与错误边界。
            doAnswer(inv->{
                // 条件 watch.equals(inv.getArgument(0))) 决定当前分支。
                if(watch.equals(inv.getArgument(0))){
                    // 使用 audits 的 incrementAndGet 处理当前参数，结果用于本段业务约束校验。
                    audits.incrementAndGet();
                    // 执行本次清理业务或租约检查回调。
                    afterAudit.run();
                }
                // 返回空值表示没有可确认的目标或提交结果，调用方必须按缺失分支处理。
                return null;
            }
            // 注入当前依赖的失败或回调，覆盖下面的恢复与错误边界。
            ).when(repository).audit(anyString(),anyLong(),anyLong(),anyLong(),nullable(String.class),nullable(String.class),nullable(String.class),anyInt(),nullable(String.class),nullable(String.class));
            // 更新 service（当前接口依赖的业务服务）为KnowledgeUploadCleanupTransactions 数据。
            service=new KnowledgeUploadCleanupTransactions(repository,references,new MinioProperties(true,"http://localhost:1","synthetic","synthetic-secret","synthetic"),Clock.fixed(NOW.toInstant(ZoneOffset.UTC),ZoneOffset.UTC));
        }
        // 校验领取条件后取得唯一、有限有效期的处理租约。
        Claim claim(){
            // 返回当前接口依赖的业务服务中的本 worker 持有的任务领取凭据。
            return service.claim(1,service.detail(1,authority).fingerprint(),authority,"trace");
        }
        // 检查当前用户是否具备知识索引任务管理权限。
        boolean mayManage(){
            // 条件 broken.get() 决定当前分支；条件触发则向上层传播本次失败，避免报告业务成功。
            if(broken.get())throw new DataAccessResourceFailureException("private SQL detail");
            // 返回打开私有对象输入流，调用者负责关闭。
            return allowed.get();
        }
    }
}
