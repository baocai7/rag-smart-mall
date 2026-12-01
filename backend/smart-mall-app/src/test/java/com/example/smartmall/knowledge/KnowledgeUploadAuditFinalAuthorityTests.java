// 知识管理模块：模块边界。
package com.example.smartmall.knowledge;

// 引入 *：AssertJ 结果与异常断言。
import static org.assertj.core.api.Assertions.*;
// 引入 *：Mockito 依赖模拟与交互验证。
import static org.mockito.Mockito.*;
// 引入 *：Mockito 依赖模拟与交互验证。
import static org.mockito.ArgumentMatchers.*;

// 引入 KnowledgeUploadFileService：加入调用方的知识上传事务，只允许匹配且未被引用的上传文件改变状态。
import com.example.smartmall.file.application.KnowledgeUploadFileService;
// 引入 *：知识模块业务服务与内部结果类型。
import com.example.smartmall.knowledge.application.*;
// 引入 *：知识模块领域模型与持久化端口。
import com.example.smartmall.knowledge.domain.*;
// 引入 *：文件模块共享测试与业务类型。
import com.example.smartmall.shared.error.*;
// 引入 *：文件模块共享测试与业务类型。
import com.example.smartmall.shared.security.*;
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

// 验证KnowledgeUploadAuditFinalAuthority的正常路径、边界与失败保护。
class KnowledgeUploadAuditFinalAuthorityTests {
    // Fault 的业务数据快照。
    enum Fault {
        // 声明 IDENTITY，承载当前方法或结果结构的对应业务数据。
        REVOKE, IDENTITY, DEPENDENCY }

    // 使用多组输入重复验证同一业务约束。
    @ParameterizedTest @EnumSource(Fault.class)
    // 测试 receiptAuditThenCurrentAuthorityPreventsSuccess：审计写入与实际权限和业务变更保持一致。
    void receiptAuditThenCurrentAuthorityPreventsSuccess(Fault fault) {
        // 建立 fixture（测试业务样本）：Fixture 数据。
        var fixture=new Fixture();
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
        // 计算并保存 code（业务编码或错误码）：fault==Fault.DEPENDENCY?ErrorCode.DEPENDENCY_UNAVAILABLE:ErrorCode.ACCESS_DENIED。
        ErrorCode code=fault==Fault.DEPENDENCY?ErrorCode.DEPENDENCY_UNAVAILABLE:ErrorCode.ACCESS_DENIED;
        // 执行应失败的业务动作，断言其异常类型和稳定错误分类。
        assertThatThrownBy(() -> fixture.service.register(fixture.ticket,fixture.admitted()))
                // 断言异常或对象类型为 ApiException.class).satisfies(error->{（稳定失败分类）。
                .isInstanceOf(ApiException.class).satisfies(error->{
                    // 检查((ApiException)error).errorCode()（稳定失败分类、稳定业务错误码）；要求精确等于 业务编码或错误码。
                    assertThat(((ApiException)error).errorCode()).isEqualTo(code);
                    // 检查error.getMessage()（稳定失败分类），下方断言限定预期状态或数据。
                    assertThat(error.getMessage()).doesNotContain("private SQL detail");
                }
                );
        // 检查打开私有对象输入流，调用者负责关闭；要求精确等于 1。
        assertThat(fixture.audits.get()).isEqualTo(1);
        // 确认发生预期调用：核对当前状态后激活目标记录。
        verify(fixture.files).activate(fixture.file);
        // 确认发生预期调用：把本次分配的标识及业务字段写入对应持久化记录。
        verify(fixture.jobs).insert(eq(11L),eq("KB-UNIT"),any(),eq(10L),eq(7L));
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
        // 创建 files 的模拟依赖，用于限定外部交互和故障。
        final KnowledgeUploadFileService files=mock(KnowledgeUploadFileService.class);
        // 创建 versions 的模拟依赖，用于限定外部交互和故障。
        final KnowledgeVersionWriteRepository versions=mock(KnowledgeVersionWriteRepository.class);
        // 创建 jobs 的模拟依赖，用于限定外部交互和故障。
        final KnowledgeIndexJobWriteRepository jobs=mock(KnowledgeIndexJobWriteRepository.class);
        // 建立 file（文件数据）：包含上传者、桶、对象键和摘要的文件身份快照。
        final KnowledgeUploadFileService.FileRef file=new KnowledgeUploadFileService.FileRef(8,7,"synthetic","knowledge/9/unit.txt","unit.txt","text/plain",8,new byte[32]);
        // 建立 ticket（上传登记预留凭据）：固定知识源版本和上传文件身份的登记凭据。
        final KnowledgeUploadRegistrationService.Ticket ticket=new KnowledgeUploadRegistrationService.Ticket(9,4,10,11,"KB-UNIT",file,"unit-trace");
        // 声明或接收 service：当前接口依赖的业务服务。
        final KnowledgeUploadRegistrationService service;
        // 构造读取或写入场景，按枚举配置目标缺失、审计回调及实时授权变化。
        Fixture() {
            // 建立 principals（当前登录身份提供器）：()->Optional.of(new CurrentPrincipal(actor.get(),Set.of(),Set.of()))（当前操作身份）。
            CurrentPrincipalProvider principals=()->Optional.of(new CurrentPrincipal(actor.get(),Set.of(),Set.of()));
            // 建立 authorization（知识管理实时权限校验服务）：KnowledgeManagementAuthorization 数据。
            var authorization=new KnowledgeManagementAuthorization(id->mayManage()?"PRODUCT_OPERATOR":null,principals);
            // 模拟 读取未逻辑删除的源状态，可按登记操作要求加锁；本场景返回 SourceState 数据。
            when(versions.findSource(9,true)).thenReturn(new KnowledgeVersionWriteRepository.SourceState(9,"ENABLED",4));
            // 模拟 基于当前最大内容版本号分配下一版本并防止整数溢出；本场景返回 3。
            when(versions.nextVersionNo(9)).thenReturn(3);
            // 模拟 audits的 incrementAndGet 调用。
            doAnswer(inv->{audits.incrementAndGet();afterAudit.run();return null;}).when(versions).auditReceived(anyLong(),anyString(),anyString(),anyLong(),anyLong(),anyInt(),anyLong(),anyLong(),any(),anyLong());
            // 更新 service（当前接口依赖的业务服务）为KnowledgeUploadRegistrationService 数据。
            service=new KnowledgeUploadRegistrationService(versions,jobs,files,authorization);
        }
        // 构造操作开始时有效的管理身份快照。
        KnowledgeManagementAuthorization.Manager admitted(){
            // 返回Manager 数据。
            return new KnowledgeManagementAuthorization.Manager(7,"PRODUCT_OPERATOR");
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
