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
// 引入 *：JUnit 测试生命周期与场景标记。
import org.junit.jupiter.api.*;

// 验证把文件状态、知识版本、索引任务和接收审计在短事务中一致登记，提供提交结果回查的正常路径、边界与失败保护。
class KnowledgeUploadRegistrationServiceTests {
    // 创建 versions 的模拟依赖，用于限定外部交互和故障。
    final KnowledgeVersionWriteRepository versions=mock(KnowledgeVersionWriteRepository.class);
    // 创建 jobs 的模拟依赖，用于限定外部交互和故障。
    final KnowledgeIndexJobWriteRepository jobs=mock(KnowledgeIndexJobWriteRepository.class);
    // 创建 files 的模拟依赖，用于限定外部交互和故障。
    final KnowledgeUploadFileService files=mock(KnowledgeUploadFileService.class);
    // 创建 authorization 的模拟依赖，用于限定外部交互和故障。
    final KnowledgeManagementAuthorization authorization=mock(KnowledgeManagementAuthorization.class);
    // 建立 actor（当前操作身份）：Manager 数据。
    final KnowledgeManagementAuthorization.Manager actor=new KnowledgeManagementAuthorization.Manager(7,"CUSTOMER_SERVICE");
    // 建立 service（当前接口依赖的业务服务）：KnowledgeUploadRegistrationService 数据。
    final KnowledgeUploadRegistrationService service=new KnowledgeUploadRegistrationService(versions,jobs,files,authorization);
    // 建立 file（文件数据）：包含上传者、桶、对象键和摘要的文件身份快照。
    final KnowledgeUploadFileService.FileRef file=new KnowledgeUploadFileService.FileRef(8,7,"synthetic","knowledge/9/unit.txt","unit.txt","text/plain",8,new byte[32]);
    // 建立 ticket（上传登记预留凭据）：固定知识源版本和上传文件身份的登记凭据。
    final KnowledgeUploadRegistrationService.Ticket ticket=new KnowledgeUploadRegistrationService.Ticket(9,4,10,11,"KB-UNIT",file,"unit-trace");
    // 为每个测试建立模拟依赖和有效默认样本。
    @BeforeEach void setup(){
        // 模拟 重新确认操作身份与当前有效权限，阻止撤权后返回数据或提交成功；本场景返回 当前操作身份。
        when(authorization.recheck(actor)).thenReturn(actor);
        // 模拟 读取未逻辑删除的源状态，可按登记操作要求加锁；本场景返回 SourceState 数据。
        when(versions.findSource(9,true)).thenReturn(new KnowledgeVersionWriteRepository.SourceState(9,"ENABLED",4));
        // 模拟 基于当前最大内容版本号分配下一版本并防止整数溢出；本场景返回 3。
        when(versions.nextVersionNo(9)).thenReturn(3);
    }
    // 验证上传预留凭据固定当时源版本、实际上传者和文件元数据。
    @Test void stageCapturesSourceVersionAndOwnedFile(){
        // 计算并保存 ticket（上传登记预留凭据）：当前接口依赖的业务服务中的索引流水线阶段。
        var ticket=service.stage(9,actor,file,"trace");
        // 检查上传登记预留凭据的知识源乐观锁版本；要求精确等于 4。
        assertThat(ticket.sourceVersion()).isEqualTo(4);
        // 检查上传登记预留凭据的文件数据；要求与原结果为同一对象 文件数据。
        assertThat(ticket.file()).isSameAs(file);
        // 确认发生预期调用：在短事务内预留上传元数据与后续登记凭据。
        verify(files).stage(file);
    }
    // 测试 finalRegistrationActivatesAndAuditsUnderSameCallerTransaction：审计写入与实际权限和业务变更保持一致。
    @Test void finalRegistrationActivatesAndAuditsUnderSameCallerTransaction(){
        // 计算并保存 result（本次处理结果）：原子登记文件激活、知识版本、索引任务和接收审计。
        var result=service.register(ticket,actor);
        // 检查本次处理结果的知识内容版本序号；要求精确等于 3。
        assertThat(result.versionNo()).isEqualTo(3);
        // 计算并保存 order（order）：inOrder(files,versions,jobs,authorization)（知识上传文件状态服务、知识版本仓储或查询结果、知识管理实时权限校验服务）。
        var order=inOrder(files,versions,jobs,authorization);
        // 确认按顺序调用：核对当前状态后激活目标记录。
        order.verify(files).activate(file);
        // 确认按顺序调用：把本次分配的标识及业务字段写入对应持久化记录。
        order.verify(versions).insert(eq(10L),eq(9L),eq(3),eq(8L),any());
        // 确认按顺序调用：把本次分配的标识及业务字段写入对应持久化记录。
        order.verify(jobs).insert(eq(11L),eq("KB-UNIT"),any(),eq(10L),eq(7L));
        // 确认按顺序调用：重新确认操作身份与当前有效权限，阻止撤权后返回数据或提交成功。
        order.verify(authorization).recheck(actor);
        // 确认按顺序调用：保存知识文件接收的版本、文件、任务、摘要及实际授权角色审计。
        order.verify(versions).auditReceived(eq(7L),eq("CUSTOMER_SERVICE"),eq("unit-trace"),eq(9L),eq(10L),eq(3),eq(8L),eq(11L),any(),eq(8L));
        // 确认按顺序调用：重新确认操作身份与当前有效权限，阻止撤权后返回数据或提交成功。
        order.verify(authorization).recheck(actor);
    }
    // 验证上传期间知识源版本变化后不得激活和登记旧凭据。
    @Test void sourceChangeDuringUploadPreventsActivation(){
        // 模拟 读取未逻辑删除的源状态，可按登记操作要求加锁；本场景返回 SourceState 数据。
        when(versions.findSource(9,true)).thenReturn(new KnowledgeVersionWriteRepository.SourceState(9,"ENABLED",5));
        // 执行本场景业务入口并核对指定错误码，确认失败不会伪装为成功。
        expect(() -> service.register(ticket,actor),ErrorCode.STATE_CONFLICT);
        // 确认被保护的依赖没有额外调用，失败路径不得产生后续副作用。
        verifyNoInteractions(files,jobs);
    }
    // 验证停用知识源不能接收新文件。
    @Test void disabledSourceCannotReceiveFile(){
        // 模拟 读取未逻辑删除的源状态，可按登记操作要求加锁；本场景返回 SourceState 数据。
        when(versions.findSource(9,true)).thenReturn(new KnowledgeVersionWriteRepository.SourceState(9,"DISABLED",4));
        // 执行本场景业务入口并核对指定错误码，确认失败不会伪装为成功。
        expect(() -> service.register(ticket,actor),ErrorCode.STATE_CONFLICT);
        // 确认被保护的依赖没有额外调用，失败路径不得产生后续副作用。
        verifyNoInteractions(files,jobs);
    }
    // 验证预留后发现内容重复时不创建第二个知识版本。
    @Test void duplicateAfterStagingCannotCreateSecondVersion(){
        // 模拟 检查同一知识源是否已登记相同内容摘要，避免重复版本；本场景返回 成立。
        when(versions.contentHashExists(eq(9L),any())).thenReturn(true);
        // 执行本场景业务入口并核对指定错误码，确认失败不会伪装为成功。
        expect(() -> service.register(ticket,actor),ErrorCode.STATE_CONFLICT);
        // 确认被保护的依赖没有额外调用，失败路径不得产生后续副作用。
        verifyNoInteractions(files,jobs);
    }
    // 测试 postWriteRevocationPreventsSuccessAudit：当前权限在处理中撤销时必须阻止结果泄露或成功提交。
    @Test void postWriteRevocationPreventsSuccessAudit(){
        // 模拟 重新确认操作身份与当前有效权限，阻止撤权后返回数据或提交成功；本场景返回 actor).thenThrow(new ApiException(ErrorCode.ACCESS_DENIED,"Denied")（当前操作身份）。
        when(authorization.recheck(actor)).thenReturn(actor).thenThrow(new ApiException(ErrorCode.ACCESS_DENIED,"Denied"));
        // 执行本场景业务入口并核对指定错误码，确认失败不会伪装为成功。
        expect(() -> service.register(ticket,actor),ErrorCode.ACCESS_DENIED);
        // 确认发生预期调用：把本次分配的标识及业务字段写入对应持久化记录。
        verify(jobs).insert(anyLong(),anyString(),any(),anyLong(),anyLong());
        // 确认绝不调用：保存知识文件接收的版本、文件、任务、摘要及实际授权角色审计。
        verify(versions,never()).auditReceived(anyLong(),anyString(),anyString(),anyLong(),anyLong(),anyInt(),anyLong(),anyLong(),any(),anyLong());
    }
    // 测试 revocationDuringReceiptAuditPreventsSuccess：当前权限在处理中撤销时必须阻止成功结果。
    @Test void revocationDuringReceiptAuditPreventsSuccess(){
        // 模拟 重新确认操作身份与当前有效权限，阻止撤权后返回数据或提交成功；本场景返回 actor).thenReturn(actor).thenThrow(new ApiException(ErrorCode.ACCESS_DENIED,"Denied")（当前操作身份）。
        when(authorization.recheck(actor)).thenReturn(actor).thenReturn(actor).thenThrow(new ApiException(ErrorCode.ACCESS_DENIED,"Denied"));
        // 执行本场景业务入口并核对指定错误码，确认失败不会伪装为成功。
        expect(() -> service.register(ticket,actor),ErrorCode.ACCESS_DENIED);
        // 确认发生预期调用：保存知识文件接收的版本、文件、任务、摘要及实际授权角色审计。
        verify(versions).auditReceived(eq(7L),eq("CUSTOMER_SERVICE"),eq("unit-trace"),eq(9L),eq(10L),eq(3),eq(8L),eq(11L),any(),eq(8L));
    }
    // 测试 finalAuthorizationFailureAfterReceiptAuditIsSanitized：审计写入与实际权限和业务变更保持一致。
    @Test void finalAuthorizationFailureAfterReceiptAuditIsSanitized(){
        // 模拟 重新确认操作身份与当前有效权限，阻止撤权后返回数据或提交成功；本场景返回 本次业务参数的组合结果。
        when(authorization.recheck(actor)).thenReturn(actor).thenReturn(actor).thenThrow(new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE,"Knowledge management is currently unavailable."));
        // 执行本场景业务入口并核对指定错误码，确认失败不会伪装为成功。
        expect(() -> service.register(ticket,actor),ErrorCode.DEPENDENCY_UNAVAILABLE);
        // 确认发生预期调用：保存知识文件接收的版本、文件、任务、摘要及实际授权角色审计。
        verify(versions).auditReceived(anyLong(),anyString(),anyString(),anyLong(),anyLong(),anyInt(),anyLong(),anyLong(),any(),anyLong());
    }
    // 验证提交回查使用原已分配的内容版本号，不重新取当前最大版本。
    @Test void recoveredReceiptUsesAssignedVersionNotCurrentMaximum(){
        // 模拟 核实该文件仍属于同一用户、内容和对象位置未改变且已经激活；本场景返回 成立。
        when(files.activeOwned(file)).thenReturn(true);
        // 模拟 核对知识版本、索引任务与接收审计的身份及摘要是否一致提交；本场景返回 成立。
        when(versions.registered(eq(10L),eq(9L),eq(8L),eq(11L),eq(7L),any(),eq("unit-trace"))).thenReturn(true);
        // 模拟 直接读取已提交知识版本号，不受其他后续接收版本影响；本场景返回 3。
        when(versions.receivedVersionNo(10)).thenReturn(3);
        // 检查当前接口依赖的业务服务中的已经提交的登记回执；要求精确等于 3。
        assertThat(service.committed(ticket).versionNo()).isEqualTo(3);
        // 确认绝不调用：基于当前最大内容版本号分配下一版本并防止整数溢出。
        verify(versions,never()).nextVersionNo(anyLong());
    }
    // 验证只有 ACTIVE 文件但缺少匹配登记审计时不能声称接收已提交。
    @Test void activeFileWithoutMatchingReceiptIsNotReportedAsCommitted(){
        // 模拟 核实该文件仍属于同一用户、内容和对象位置未改变且已经激活；本场景返回 成立。
        when(files.activeOwned(file)).thenReturn(true);
        // 检查当前接口依赖的业务服务中的已经提交的登记回执，下方断言限定预期状态或数据。
        assertThat(service.committed(ticket)).isNull();
        // 确认绝不调用：直接读取已提交知识版本号，不受其他后续接收版本影响。
        verify(versions,never()).receivedVersionNo(anyLong());
    }
    // 测试 missingPreflightThenCurrentGrantRevocationIsDeniedNotNotFound：当前权限在处理中撤销时必须阻止结果泄露或成功提交。
    @Test void missingPreflightThenCurrentGrantRevocationIsDeniedNotNotFound(){
        // 建立 after（操作后快照）：线程可见的测试状态标记。
        var after=new java.util.concurrent.atomic.AtomicBoolean();
        // 模拟 读取未逻辑删除的源状态，可按登记操作要求加锁；按当前测试回调模拟处理中状态变化。
        when(versions.findSource(9,false)).thenAnswer(i->{after.set(true);return null;});
        // 模拟 重新确认操作身份与当前有效权限，阻止撤权后返回数据或提交成功；按当前测试回调模拟处理中状态变化。
        when(authorization.recheck(actor)).thenAnswer(i->{if(after.get())throw new ApiException(ErrorCode.ACCESS_DENIED,"Denied");return actor;});
        // 执行本场景业务入口并核对指定错误码，确认失败不会伪装为成功。
        expect(()->service.preflight(9,actor),ErrorCode.ACCESS_DENIED);
        // 确认被保护的依赖没有额外调用，失败路径不得产生后续副作用。
        verifyNoInteractions(files);
    }
    // 当前授权仍有效而目标缺失时返回原有未找到错误。
    @Test void missingPreflightWhenStillAuthorizedIsNotFound(){
        // 模拟 读取未逻辑删除的源状态，可按登记操作要求加锁；本场景返回 空值。
        when(versions.findSource(9,false)).thenReturn(null);
        // 执行本场景业务入口并核对指定错误码，确认失败不会伪装为成功。
        expect(()->service.preflight(9,actor),ErrorCode.RESOURCE_NOT_FOUND);
        // 确认被保护的依赖没有额外调用，失败路径不得产生后续副作用。
        verifyNoInteractions(files);
    }
    // 权限复核后仍保留原有目标缺失消息，不把真实缺失替换为泛化错误。
    @Test void missingPreflightKeepsOriginalNotFoundMessage(){
        // 模拟 读取未逻辑删除的源状态，可按登记操作要求加锁；本场景返回 空值。
        when(versions.findSource(9,false)).thenReturn(null);
        // 执行应失败的业务动作，断言其异常类型和稳定错误分类。
        assertThatThrownBy(()->service.preflight(9,actor)).isInstanceOf(ApiException.class)
                // 断言固定错误消息为 "Knowledge source was not found."。
                .hasMessage("Knowledge source was not found.");
    }
    // 测试 missingStageThenCurrentGrantRevocationIsDeniedNotNotFound：当前权限在处理中撤销时必须阻止结果泄露或成功提交。
    @Test void missingStageThenCurrentGrantRevocationIsDeniedNotNotFound(){
        // 建立 after（操作后快照）：线程可见的测试状态标记。
        var after=new java.util.concurrent.atomic.AtomicBoolean();
        // 模拟 读取未逻辑删除的源状态，可按登记操作要求加锁；按当前测试回调模拟处理中状态变化。
        when(versions.findSource(9,true)).thenAnswer(i->{after.set(true);return null;});
        // 模拟 重新确认操作身份与当前有效权限，阻止撤权后返回数据或提交成功；按当前测试回调模拟处理中状态变化。
        when(authorization.recheck(actor)).thenAnswer(i->{if(after.get())throw new ApiException(ErrorCode.ACCESS_DENIED,"Denied");return actor;});
        // 执行本场景业务入口并核对指定错误码，确认失败不会伪装为成功。
        expect(()->service.stage(9,actor,file,"trace"),ErrorCode.ACCESS_DENIED);
        // 确认被保护的依赖没有额外调用，失败路径不得产生后续副作用。
        verifyNoInteractions(files);
    }
    // 测试 missingRegisterThenCurrentGrantRevocationIsDeniedNotNotFound：当前权限在处理中撤销时必须阻止结果泄露或成功提交。
    @Test void missingRegisterThenCurrentGrantRevocationIsDeniedNotNotFound(){
        // 建立 after（操作后快照）：线程可见的测试状态标记。
        var after=new java.util.concurrent.atomic.AtomicBoolean();
        // 模拟 读取未逻辑删除的源状态，可按登记操作要求加锁；按当前测试回调模拟处理中状态变化。
        when(versions.findSource(9,true)).thenAnswer(i->{after.set(true);return null;});
        // 模拟 重新确认操作身份与当前有效权限，阻止撤权后返回数据或提交成功；按当前测试回调模拟处理中状态变化。
        when(authorization.recheck(actor)).thenAnswer(i->{if(after.get())throw new ApiException(ErrorCode.ACCESS_DENIED,"Denied");return actor;});
        // 执行本场景业务入口并核对指定错误码，确认失败不会伪装为成功。
        expect(()->service.register(ticket,actor),ErrorCode.ACCESS_DENIED);
        // 确认被保护的依赖没有额外调用，失败路径不得产生后续副作用。
        verifyNoInteractions(files,jobs);
    }
    // 测试 missingPreflightThenAuthorizationLookupFailureIsUnavailable：依赖故障应返回稳定不可用错误且不伪造成功。
    @Test void missingPreflightThenAuthorizationLookupFailureIsUnavailable(){
        // 建立 after（操作后快照）：线程可见的测试状态标记。
        var after=new java.util.concurrent.atomic.AtomicBoolean();
        // 模拟 读取未逻辑删除的源状态，可按登记操作要求加锁；按当前测试回调模拟处理中状态变化。
        when(versions.findSource(9,false)).thenAnswer(i->{after.set(true);return null;});
        // 模拟 重新确认操作身份与当前有效权限，阻止撤权后返回数据或提交成功；按当前测试回调模拟处理中状态变化。
        when(authorization.recheck(actor)).thenAnswer(i->{if(after.get())throw new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE,"Knowledge management is currently unavailable.");return actor;});
        // 执行本场景业务入口并核对指定错误码，确认失败不会伪装为成功。
        expect(()->service.preflight(9,actor),ErrorCode.DEPENDENCY_UNAVAILABLE);
    }
    // 验证有效知识源预检只核验权限和源状态，不修改文件。
    @Test void foundPreflightDoesNotTouchFiles(){
        // 模拟 读取未逻辑删除的源状态，可按登记操作要求加锁；本场景返回 SourceState 数据。
        when(versions.findSource(9,false)).thenReturn(new KnowledgeVersionWriteRepository.SourceState(9,"ENABLED",4));
        // 上传前检查当前权限和知识源可用性。
        service.preflight(9,actor);
        // 确认被保护的依赖没有额外调用，失败路径不得产生后续副作用。
        verifyNoInteractions(files);
    }
    // 执行传入业务动作并核对期望错误类型或错误码。
    void expect(org.assertj.core.api.ThrowableAssert.ThrowingCallable action,ErrorCode code){
        // 执行应失败的业务动作，断言其异常类型和稳定错误分类。
        assertThatThrownBy(action).isInstanceOf(ApiException.class).satisfies(e -> assertThat(((ApiException)e).errorCode()).isEqualTo(code));
    }
}
