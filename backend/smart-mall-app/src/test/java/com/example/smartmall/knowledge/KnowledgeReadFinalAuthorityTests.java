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

// 验证KnowledgeReadFinalAuthority的正常路径、边界与失败保护。
class KnowledgeReadFinalAuthorityTests {
    // Read 的业务数据快照。
    enum Read {
        // 声明 SOURCE_DETAIL，承载当前方法或结果结构的对应业务数据。
        SOURCE_LIST, SOURCE_DETAIL, VERSION_LIST, JOB_LIST, JOB_DETAIL }

    // 使用多组输入重复验证同一业务约束。
    @ParameterizedTest @EnumSource(Read.class)
    // 测试 committedRevocationAfterDataReadWithholdsResult：当前权限在处理中撤销时必须阻止结果泄露或成功提交。
    void committedRevocationAfterDataReadWithholdsResult(Read read) {
        // 建立 fixture（测试业务样本）：Fixture 数据。
        var fixture=new Fixture(read,false);
        // 使用 allowed 的 set 处理当前参数，结果用于本段业务约束校验。
        fixture.afterRead=()->fixture.allowed.set(false);
        // 执行本场景业务入口并核对指定错误码，确认失败不会伪装为成功。
        expect(fixture::invoke,ErrorCode.ACCESS_DENIED);
        // 检查打开私有对象输入流，调用者负责关闭；要求精确等于 1。
        assertThat(fixture.reads.get()).isEqualTo(1);
    }

    // 使用多组输入重复验证同一业务约束。
    @ParameterizedTest @EnumSource(Read.class)
    // 验证读取后当前身份发生变化时不返回已读敏感业务结果。
    void differentCurrentIdentityAfterDataReadWithholdsResult(Read read) {
        // 建立 fixture（测试业务样本）：Fixture 数据。
        var fixture=new Fixture(read,false);
        // 使用 当前操作身份 的 set 处理当前参数，结果用于本段业务约束校验。
        fixture.afterRead=()->fixture.actor.set(8);
        // 执行本场景业务入口并核对指定错误码，确认失败不会伪装为成功。
        expect(fixture::invoke,ErrorCode.ACCESS_DENIED);
        // 检查打开私有对象输入流，调用者负责关闭；要求精确等于 1。
        assertThat(fixture.reads.get()).isEqualTo(1);
    }

    // 使用多组输入重复验证同一业务约束。
    @ParameterizedTest @EnumSource(Read.class)
    // 测试 finalAuthorizationDatabaseFailureIsDependencyFailure：故障保持明确错误与可恢复状态。
    void finalAuthorizationDatabaseFailureIsDependencyFailure(Read read) {
        // 建立 fixture（测试业务样本）：Fixture 数据。
        var fixture=new Fixture(read,false);
        // 使用 broken 的 set 处理当前参数，结果用于本段业务约束校验。
        fixture.afterRead=()->fixture.broken.set(true);
        // 执行本场景业务入口并核对指定错误码，确认失败不会伪装为成功。
        expect(fixture::invoke,ErrorCode.DEPENDENCY_UNAVAILABLE);
        // 检查打开私有对象输入流，调用者负责关闭；要求精确等于 1。
        assertThat(fixture.reads.get()).isEqualTo(1);
    }

    // 使用多组输入重复验证同一业务约束。
    @ParameterizedTest @EnumSource(value=Read.class,names={"SOURCE_DETAIL","JOB_DETAIL"})
    // 测试 finalRevocationAlsoPrecedesMissingTargetResponse：当前权限在处理中撤销时必须阻止结果泄露或成功提交。
    void finalRevocationAlsoPrecedesMissingTargetResponse(Read read) {
        // 建立 fixture（测试业务样本）：Fixture 数据。
        var fixture=new Fixture(read,true);
        // 使用 allowed 的 set 处理当前参数，结果用于本段业务约束校验。
        fixture.afterRead=()->fixture.allowed.set(false);
        // 执行本场景业务入口并核对指定错误码，确认失败不会伪装为成功。
        expect(fixture::invoke,ErrorCode.ACCESS_DENIED);
        // 检查打开私有对象输入流，调用者负责关闭；要求精确等于 1。
        assertThat(fixture.reads.get()).isEqualTo(1);
    }

    // 执行传入业务动作并核对期望错误类型或错误码。
    private static void expect(org.assertj.core.api.ThrowableAssert.ThrowingCallable action,ErrorCode code) {
        // 执行应失败的业务动作，断言其异常类型和稳定错误分类。
        assertThatThrownBy(action).isInstanceOf(ApiException.class).satisfies(error->{
            // 检查((ApiException)error).errorCode()（稳定失败分类、稳定业务错误码）；要求精确等于 业务编码或错误码。
            assertThat(((ApiException)error).errorCode()).isEqualTo(code);
            // 检查error.getMessage()（稳定失败分类），下方断言限定预期状态或数据。
            assertThat(error.getMessage()).doesNotContain("private SQL detail");
        }
        );
    }

    // Fixture 的业务数据快照。
    private static class Fixture {
        // 建立 allowed（allowed）：线程可见的测试状态标记。
        final AtomicBoolean allowed=new AtomicBoolean(true),broken=new AtomicBoolean();
        // 建立 actor（当前操作身份）：AtomicLong 数据。
        final AtomicLong actor=new AtomicLong(7);
        // 建立 reads（reads）：AtomicInteger 数据。
        final AtomicInteger reads=new AtomicInteger();
        // 计算并保存 afterRead（afterRead）：()->{。
        Runnable afterRead=()->{
        }
        ;
        // 声明或接收 read：本次实际读取的字节数。
        final Read read;
        // 声明或接收 sources：知识源查询结果。
        final KnowledgeSourceQueryService sources;
        // 声明或接收 versions：知识版本仓储或查询结果。
        final KnowledgeVersionQueryService versions;
        // 声明 jobs，承载当前方法或结果结构的对应业务数据。
        final KnowledgeIndexJobQueryService jobs;
        // 构造读取或写入场景，按枚举配置目标缺失、审计回调及实时授权变化。
        Fixture(Read read,boolean missing) {
            // 保存构造依赖：本次实际读取的字节数。
            this.read=read;
            // 建立 principals（当前登录身份提供器）：()->Optional.of(new CurrentPrincipal(actor.get(),Set.of(),Set.of()))（当前操作身份）。
            CurrentPrincipalProvider principals=()->Optional.of(new CurrentPrincipal(actor.get(),Set.of(),Set.of()));
            // 建立 authorization（知识管理实时权限校验服务）：KnowledgeManagementAuthorization 数据。
            var authorization=new KnowledgeManagementAuthorization(id->mayManage()?"PRODUCT_OPERATOR":null,principals);
            // 更新 sources（知识源查询结果）为固定样本或只读集合。
            sources=new KnowledgeSourceQueryService(query->{observed();return new KnowledgeSourcePage(List.of(),0,1,20);},
                    // 在模拟目标读取时触发授权变化，并按场景返回缺失或业务快照。
                    id->{
                        // 补充当前映射的固定值或格式文本，保持接口及存储约定一致。
                        observed();
                        // 返回missing?null:new KnowledgeSourceSummary(1,"S",null,"FAQ","Private title",null,"ENABLED",0,1,1,null)（知识标题）。
                        return missing?null:new KnowledgeSourceSummary(1,"S",null,"FAQ","Private title",null,"ENABLED",0,1,1,null);
                    }
                    // 为当前构造或调用提供知识管理实时权限校验服务。
                    ,authorization);
            // 更新 versions（知识版本仓储或查询结果）为固定样本或只读集合。
            versions=new KnowledgeVersionQueryService(query->{observed();return new KnowledgeVersionPage(List.of(),0,1,20);},authorization);
            // 创建 repository 的模拟依赖，用于限定外部交互和故障。
            var repository=mock(KnowledgeIndexJobRepository.class);
            // 模拟 检查当前用户是否具备知识索引任务管理权限；按当前测试回调模拟处理中状态变化。
            when(repository.mayManage(anyLong())).thenAnswer(inv->mayManage());
            // 模拟 根据业务可见性与可选条件查询总数和一页数据；按当前测试回调模拟处理中状态变化。
            when(repository.findPage(any())).thenAnswer(inv->{observed();return new KnowledgeIndexJobPage(List.of(),0,1,20);});
            // 模拟 按业务可见性读取指定索引任务详情；按当前测试回调模拟处理中状态变化。
            when(repository.findDetail(anyLong())).thenAnswer(inv->{observed();return missing?null:new KnowledgeIndexJobSummary(1,"JOB",1,"PARSE","FAILED",0,0,3,null,null,null,null,null,null);});
            // 更新 jobs（jobs）为KnowledgeIndexJobQueryService 数据。
            jobs=new KnowledgeIndexJobQueryService(repository,principals,new TraceIdGenerator(),Clock.systemUTC());
        }
        // 检查当前用户是否具备知识索引任务管理权限。
        boolean mayManage() {
            // 条件 broken.get() 决定当前分支；条件触发则向上层传播本次失败，避免报告业务成功。
            if(broken.get())throw new DataAccessResourceFailureException("private SQL detail");
            // 返回打开私有对象输入流，调用者负责关闭。
            return allowed.get();
        }
        // 为被测读取路径注入数据读取后的授权变化。
        void observed(){
            // 使用 reads 的 incrementAndGet 处理当前参数，结果用于本段业务约束校验。
            reads.incrementAndGet();
            // 执行本次清理业务或租约检查回调。
            afterRead.run();
        }
        // 按测试参数选择具体业务入口调用。
        void invoke() {
            // 按当前操作或故障注入类型选择对应业务路径。
            switch(read) {
                // 将该枚举、文档格式或错误分类映射到本分支约定的处理值。
                case SOURCE_LIST -> sources.list(null,null,null,null);
                // 将该枚举、文档格式或错误分类映射到本分支约定的处理值。
                case SOURCE_DETAIL -> sources.detail("1");
                // 将该枚举、文档格式或错误分类映射到本分支约定的处理值。
                case VERSION_LIST -> versions.list("1",null,null,null);
                // 将该枚举、文档格式或错误分类映射到本分支约定的处理值。
                case JOB_LIST -> jobs.list(null,null,null,null,null);
                // 将该枚举、文档格式或错误分类映射到本分支约定的处理值。
                case JOB_DETAIL -> jobs.detail("1");
            }
        }
    }
}
