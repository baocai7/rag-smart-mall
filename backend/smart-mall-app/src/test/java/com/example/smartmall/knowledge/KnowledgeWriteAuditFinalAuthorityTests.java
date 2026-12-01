// 知识管理模块：模块边界。
package com.example.smartmall.knowledge;

// 引入 *：AssertJ 结果与异常断言。
import static org.assertj.core.api.Assertions.*;
// 引入 *：Mockito 依赖模拟与交互验证。
import static org.mockito.Mockito.*;
// 引入 *：Mockito 依赖模拟与交互验证。
import static org.mockito.ArgumentMatchers.*;

// 引入 *：知识模块业务服务与内部结果类型。
import com.example.smartmall.knowledge.application.*;
// 引入 *：知识模块领域模型与持久化端口。
import com.example.smartmall.knowledge.domain.*;
// 引入 *：文件模块共享测试与业务类型。
import com.example.smartmall.shared.error.*;
// 引入 *：文件模块共享测试与业务类型。
import com.example.smartmall.shared.security.*;
// 引入 TraceIdGenerator：请求追踪标识读取与生成。
import com.example.smartmall.shared.trace.TraceIdGenerator;
// 引入 Clock：UTC 时间、时长和租约截止时间计算。
import java.time.Clock;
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

// 验证KnowledgeWriteAuditFinalAuthority的正常路径、边界与失败保护。
class KnowledgeWriteAuditFinalAuthorityTests {
    // Write 的业务数据快照。
    enum Write {
        // 声明 METADATA，承载当前方法或结果结构的对应业务数据。
        CREATE, METADATA, PRODUCT_BINDING, DISABLE, RETRY }

    // 使用多组输入重复验证同一业务约束。
    @ParameterizedTest @EnumSource(Write.class)
    // 测试 revocationDuringAuditPreventsSuccess：当前权限在处理中撤销时必须阻止成功结果。
    void revocationDuringAuditPreventsSuccess(Write write) {
        // 建立 fixture（测试业务样本）：Fixture 数据。
        var fixture=new Fixture(write);
        // 在审计写入结束后注入撤权、换身份或数据库故障，验证最后一次权限复核。
        fixture.afterAudit=()->fixture.allowed.set(false);
        // 执行本场景业务入口并核对指定错误码，确认失败不会伪装为成功。
        expect(fixture,ErrorCode.ACCESS_DENIED);
    }

    // 使用多组输入重复验证同一业务约束。
    @ParameterizedTest @EnumSource(Write.class)
    // 测试 changedIdentityDuringAuditPreventsSuccess：审计写入与实际权限和业务变更保持一致。
    void changedIdentityDuringAuditPreventsSuccess(Write write) {
        // 建立 fixture（测试业务样本）：Fixture 数据。
        var fixture=new Fixture(write);
        // 在审计写入结束后注入撤权、换身份或数据库故障，验证最后一次权限复核。
        fixture.afterAudit=()->fixture.actor.set(8);
        // 执行本场景业务入口并核对指定错误码，确认失败不会伪装为成功。
        expect(fixture,ErrorCode.ACCESS_DENIED);
    }

    // 使用多组输入重复验证同一业务约束。
    @ParameterizedTest @EnumSource(Write.class)
    // 测试 finalAuthorizationFailureIsSanitizedDependencyFailure：故障保持明确错误与可恢复状态。
    void finalAuthorizationFailureIsSanitizedDependencyFailure(Write write) {
        // 建立 fixture（测试业务样本）：Fixture 数据。
        var fixture=new Fixture(write);
        // 在审计写入结束后注入撤权、换身份或数据库故障，验证最后一次权限复核。
        fixture.afterAudit=()->fixture.broken.set(true);
        // 执行本场景业务入口并核对指定错误码，确认失败不会伪装为成功。
        expect(fixture,ErrorCode.DEPENDENCY_UNAVAILABLE);
    }

    // 执行传入业务动作并核对期望错误类型或错误码。
    private void expect(Fixture fixture,ErrorCode code) {
        // 执行应失败的业务动作，断言其异常类型和稳定错误分类。
        assertThatThrownBy(fixture::invoke).isInstanceOf(ApiException.class).satisfies(error->{
            // 检查((ApiException)error).errorCode()（稳定失败分类、稳定业务错误码）；要求精确等于 业务编码或错误码。
            assertThat(((ApiException)error).errorCode()).isEqualTo(code);
            // 检查error.getMessage()（稳定失败分类），下方断言限定预期状态或数据。
            assertThat(error.getMessage()).doesNotContain("private SQL detail");
        }
        );
        // 检查打开私有对象输入流，调用者负责关闭；要求精确等于 1。
        assertThat(fixture.audits.get()).isEqualTo(1);
    }

    // Fixture 的业务数据快照。
    static class Fixture {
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
        // 声明或接收 write：搜索索引写入与校验结果。
        final Write write;
        // 声明或接收 sources：知识源查询结果。
        final KnowledgeSourceWriteService sources;
        // 声明 jobs，承载当前方法或结果结构的对应业务数据。
        final KnowledgeIndexJobQueryService jobs;
        // 构造读取或写入场景，按枚举配置目标缺失、审计回调及实时授权变化。
        Fixture(Write write) {
            // 保存构造依赖：搜索索引写入与校验结果。
            this.write=write;
            // 建立 principals（当前登录身份提供器）：()->Optional.of(new CurrentPrincipal(actor.get(),Set.of(),Set.of()))（当前操作身份）。
            CurrentPrincipalProvider principals=()->Optional.of(new CurrentPrincipal(actor.get(),Set.of(),Set.of()));
            // 建立 authorization（知识管理实时权限校验服务）：KnowledgeManagementAuthorization 数据。
            var authorization=new KnowledgeManagementAuthorization(id->mayManage()?"PRODUCT_OPERATOR":null,principals);
            // 创建 sourceRepository 的模拟依赖，用于限定外部交互和故障。
            var sourceRepository=mock(KnowledgeSourceWriteRepository.class);
            // 模拟 读取未删除知识源及历史版本数量和生效版本摘要；本场景返回 知识源基础信息、乐观锁版本和内容版本统计。
            when(sourceRepository.findById(anyLong())).thenReturn(new KnowledgeSourceSummary(1,"SOURCE",null,"FAQ","Title",null,"ENABLED",0,0,null,null));
            // 模拟 检查商品存在且未被逻辑删除；本场景返回 成立。
            when(sourceRepository.productAvailable(anyLong())).thenReturn(true);
            // 模拟 在尚未接收版本且乐观锁匹配时调整知识源商品绑定；本场景返回 成立。
            when(sourceRepository.updateProduct(anyLong(),any(),anyInt())).thenReturn(true);
            // 模拟 仅在未接收内容版本时按乐观锁更新知识源类型、标题和说明；本场景返回 成立。
            when(sourceRepository.updateMetadata(anyLong(),anyString(),anyString(),any(),anyInt())).thenReturn(true);
            // 模拟 按乐观锁启停知识源，停用时同时阻止未完成索引任务继续；本场景返回 成立。
            when(sourceRepository.updateStatus(anyLong(),anyString(),anyInt())).thenReturn(true);
            // 注入当前依赖的失败或回调，覆盖下面的恢复与错误边界。
            doAnswer(inv->{recorded();return null;}).when(sourceRepository).auditSource(anyLong(),anyString(),anyString(),anyString(),any(),any());
            // 更新 sources（知识源查询结果）为KnowledgeSourceWriteService 数据。
            sources=new KnowledgeSourceWriteService(sourceRepository,authorization,new TraceIdGenerator(),Clock.systemUTC());
            // 创建 repository 的模拟依赖，用于限定外部交互和故障。
            var repository=mock(KnowledgeIndexJobRepository.class);
            // 模拟 检查当前用户是否具备知识索引任务管理权限；按当前测试回调模拟处理中状态变化。
            when(repository.mayManage(anyLong())).thenAnswer(inv->mayManage());
            // 模拟 读取可用于重试判定的任务状态和预算；本场景返回 决定任务是否可重试的状态与预算快照。
            when(repository.findRetryState(1)).thenReturn(new KnowledgeIndexJobRetryState("FAILED",1,3));
            // 模拟 仅在预期计数和可重试状态匹配时安排下次执行；本场景返回 成立。
            when(repository.scheduleRetry(anyLong(),anyInt(),any())).thenReturn(true);
            // 注入当前依赖的失败或回调，覆盖下面的恢复与错误边界。
            doAnswer(inv->{recorded();return null;}).when(repository).auditRetry(anyLong(),anyString(),anyLong(),anyInt(),any());
            // 更新 jobs（jobs）为KnowledgeIndexJobQueryService 数据。
            jobs=new KnowledgeIndexJobQueryService(repository,principals,new TraceIdGenerator(),Clock.systemUTC());
        }
        // 检查当前用户是否具备知识索引任务管理权限。
        boolean mayManage(){
            // 条件 broken.get() 决定当前分支；条件触发则向上层传播本次失败，避免报告业务成功。
            if(broken.get())throw new DataAccessResourceFailureException("private SQL detail");
            // 返回打开私有对象输入流，调用者负责关闭。
            return allowed.get();
        }
        // 在审计写入时设置身份或授权变化以验证最后复核。
        void recorded(){
            // 使用 audits 的 incrementAndGet 处理当前参数，结果用于本段业务约束校验。
            audits.incrementAndGet();
            // 执行本次清理业务或租约检查回调。
            afterAudit.run();
        }
        // 按测试参数选择具体业务入口调用。
        void invoke() {
            // 按当前操作或故障注入类型选择对应业务路径。
            switch(write) {
                // 将该枚举、文档格式或错误分类映射到本分支约定的处理值。
                case CREATE -> sources.create("NEW_SOURCE",null,"FAQ","Title",null);
                // 将该枚举、文档格式或错误分类映射到本分支约定的处理值。
                case METADATA -> sources.updateMetadata(1,"FAQ","Updated",null,0);
                // 将该枚举、文档格式或错误分类映射到本分支约定的处理值。
                case PRODUCT_BINDING -> sources.updateProduct(1,"2",0);
                // 将该枚举、文档格式或错误分类映射到本分支约定的处理值。
                case DISABLE -> sources.updateStatus(1,"DISABLED",0);
                // 将该枚举、文档格式或错误分类映射到本分支约定的处理值。
                case RETRY -> jobs.retry("1");
            }
        }
    }
}
