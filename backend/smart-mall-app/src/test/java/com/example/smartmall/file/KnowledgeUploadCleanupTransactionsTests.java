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
// 引入 *：文件模块共享测试与业务类型。
import com.example.smartmall.shared.error.*;
// 引入 *：UTC 时间、时长和租约截止时间计算。
import java.time.*;
// 引入 *：集合、可选值及数据校验。
import java.util.*;
// 引入 Supplier：集合、可选值及数据校验。
import java.util.function.Supplier;
// 引入 AtomicBoolean：线程调度、心跳与并发控制。
import java.util.concurrent.atomic.AtomicBoolean;
// 引入 AtomicReference：线程调度、心跳与并发控制。
import java.util.concurrent.atomic.AtomicReference;
// 引入 *：JUnit 测试生命周期与场景标记。
import org.junit.jupiter.api.*;

// 验证在短事务内校验上传所有者、当前权限、文件指纹和租约，登记清理意图、删除预算与最终审计回执的正常路径、边界与失败保护。
class KnowledgeUploadCleanupTransactionsTests {
    // 计算并保存 NOW（NOW）：LocalDateTime.of(2026,10,29,4,0)。
    static final LocalDateTime NOW=LocalDateTime.of(2026,10,29,4,0);
    // 创建 repository 的模拟依赖，用于限定外部交互和故障。
    final KnowledgeUploadCleanupRepository repository=mock(KnowledgeUploadCleanupRepository.class);
    // 创建 references 的模拟依赖，用于限定外部交互和故障。
    final KnowledgeUploadFileRepository references=mock(KnowledgeUploadFileRepository.class);
    // 计算并保存 clock（可替换的时间来源）：Clock.fixed(NOW.toInstant(ZoneOffset.UTC),ZoneOffset.UTC)。
    final Clock clock=Clock.fixed(NOW.toInstant(ZoneOffset.UTC),ZoneOffset.UTC);
    // 建立 service（当前接口依赖的业务服务）：KnowledgeUploadCleanupTransactions 数据。
    final KnowledgeUploadCleanupTransactions service=new KnowledgeUploadCleanupTransactions(repository,references,new MinioProperties(true,"http://localhost:1","synthetic","synthetic-secret","synthetic"),clock);
    // 建立 file（文件数据）：AtomicReference 数据。
    final AtomicReference<FileRow> file=new AtomicReference<>();
    // 建立 task（持久化的上传清理任务）：AtomicReference 数据。
    final AtomicReference<Task> task=new AtomicReference<>();
    // 建立 authority（每次访问时重新获取当前权限的回调）：()->new Actor(7,"CUSTOMER_SERVICE")。
    final Supplier<Actor> authority=()->new Actor(7,"CUSTOMER_SERVICE");
    // 为每个测试建立模拟依赖和有效默认样本。
    @BeforeEach void setup(){
        // 使用 文件数据 的 set 处理当前参数，结果用于本段业务约束校验。
        file.set(file("FAILED",NOW.minusHours(1),null));
        // 模拟 限定上传所有者和配置桶读取文件，可选择加锁；按当前测试回调模拟处理中状态变化。
        when(repository.findOwned(eq(1L),eq(7L),eq("synthetic"),anyBoolean())).thenAnswer(i->file.get());
        // 模拟 读取指定文件的唯一清理任务，可选择加锁；按当前测试回调模拟处理中状态变化。
        when(repository.findTask(eq(1L),anyBoolean())).thenAnswer(i->task.get());
        // 模拟 持久化的上传清理任务的 set 调用。
        doAnswer(i->{task.set(new Task(i.getArgument(0),1,7,i.getArgument(3),"PENDING",0,null,null,null,null,NOW,NOW,null));return null;}).when(repository).insert(anyLong(),anyLong(),anyLong(),anyString(),any());
        // 模拟 打开私有对象输入流，调用者负责关闭。
        doAnswer(i->{Task old=task.get();task.set(new Task(old.id(),1,7,old.fingerprint(),i.getArgument(1),i.getArgument(2),i.getArgument(3),i.getArgument(4),i.getArgument(5),i.getArgument(6),old.createdAt(),i.getArgument(8),i.getArgument(7)));return null;}).when(repository).save(anyLong(),anyString(),anyInt(),any(),any(),any(),any(),any(),any());
        // 模拟 将已过静默期且满足清理条件的上传中记录推进失败态；按当前测试回调模拟处理中状态变化。
        when(repository.failUploading(1)).thenAnswer(i->{file.set(file("FAILED",file.get().createdAt(),null));return true;});
        // 模拟 以精确身份和允许状态为条件登记文件逻辑删除；按当前测试回调模拟处理中状态变化。
        when(repository.markDeleted(eq(1L),any())).thenAnswer(i->{file.set(file("DELETED",file.get().createdAt(),NOW));return true;});
    }
    // 测试 claimPersistsIntentAndLeaseWithCurrentRoleAudits：租约领取、失效与旧持有者隔离符合约定。
    @Test void claimPersistsIntentAndLeaseWithCurrentRoleAudits(){
        // 计算并保存 claim（本 worker 持有的任务领取凭据）：claim()（本 worker 持有的任务领取凭据）。
        var claim=claim();
        // 检查打开私有对象输入流，调用者负责关闭；要求精确等于 "RUNNING"。
        assertThat(task.get().status()).isEqualTo("RUNNING");
        // 检查打开私有对象输入流，调用者负责关闭；要求精确等于 NOW.plusSeconds(60)。
        assertThat(task.get().leaseUntil()).isEqualTo(NOW.plusSeconds(60));
        // 检查本 worker 持有的任务领取凭据的上传文件所有者标识；要求精确等于 7。
        assertThat(claim.owner()).isEqualTo(7);
        // 确认发生预期调用：将明确操作、实际角色及状态变化写入审计记录。
        verify(repository).audit(eq("KNOWLEDGE_UPLOAD_CLEANUP_REQUESTED"),anyLong(),eq(1L),eq(7L),eq("CUSTOMER_SERVICE"),eq("trace"),eq("PENDING"),eq(0),isNull(),isNull());
        // 确认发生预期调用：将明确操作、实际角色及状态变化写入审计记录。
        verify(repository).audit(eq("KNOWLEDGE_UPLOAD_CLEANUP_CLAIMED"),anyLong(),eq(1L),eq(7L),eq("CUSTOMER_SERVICE"),eq("trace"),eq("RUNNING"),eq(0),isNull(),isNull());
    }
    // 测试 revocationAfterClaimedAuditPreventsSuccess：当前权限在处理中撤销时必须阻止成功结果。
    @Test void revocationAfterClaimedAuditPreventsSuccess(){
        // 建立 denied（denied）：线程可见的测试状态标记。
        var denied=new AtomicBoolean();
        // 计算并保存 current（本次读取的当前状态）：()->{。
        Supplier<Actor> current=()->{
            // 条件 denied.get() 决定当前分支；条件触发则当前数据库有效权限不足。
            if(denied.get())throw new ApiException(ErrorCode.ACCESS_DENIED,"Denied");
            // 返回当前用户及数据库有效角色。
            return new Actor(7,"CUSTOMER_SERVICE");
        }
        ;
        // 模拟 inv的 getArgument 调用。
        doAnswer(inv->{if("KNOWLEDGE_UPLOAD_CLEANUP_CLAIMED".equals(inv.getArgument(0)))denied.set(true);return null;}).when(repository).audit(anyString(),anyLong(),anyLong(),anyLong(),nullable(String.class),nullable(String.class),nullable(String.class),anyInt(),nullable(String.class),nullable(String.class));
        // 执行本场景业务入口并核对指定错误码，确认失败不会伪装为成功。
        expect(() -> service.claim(1,service.detail(1,current).fingerprint(),current,"trace"),ErrorCode.ACCESS_DENIED);
        // 确认发生预期调用：将明确操作、实际角色及状态变化写入审计记录。
        verify(repository).audit(eq("KNOWLEDGE_UPLOAD_CLEANUP_CLAIMED"),anyLong(),eq(1L),eq(7L),eq("CUSTOMER_SERVICE"),eq("trace"),eq("RUNNING"),eq(0),isNull(),isNull());
    }
    // 测试 finalAuthorizationFailureAfterClaimedAuditIsSanitized：审计写入与实际权限和业务变更保持一致。
    @Test void finalAuthorizationFailureAfterClaimedAuditIsSanitized(){
        // 建立 broken（broken）：线程可见的测试状态标记。
        var broken=new AtomicBoolean();
        // 计算并保存 current（本次读取的当前状态）：()->{。
        Supplier<Actor> current=()->{
            // 条件 broken.get() 决定当前分支；条件触发则依赖故障，返回固定消息避免暴露内部细节。
            if(broken.get())throw new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE,"Knowledge upload cleanup is currently unavailable.");
            // 返回当前用户及数据库有效角色。
            return new Actor(7,"CUSTOMER_SERVICE");
        }
        ;
        // 模拟 inv的 getArgument 调用。
        doAnswer(inv->{if("KNOWLEDGE_UPLOAD_CLEANUP_CLAIMED".equals(inv.getArgument(0)))broken.set(true);return null;}).when(repository).audit(anyString(),anyLong(),anyLong(),anyLong(),nullable(String.class),nullable(String.class),nullable(String.class),anyInt(),nullable(String.class),nullable(String.class));
        // 执行本场景业务入口并核对指定错误码，确认失败不会伪装为成功。
        expect(() -> service.claim(1,service.detail(1,current).fingerprint(),current,"trace"),ErrorCode.DEPENDENCY_UNAVAILABLE);
        // 确认发生预期调用：将明确操作、实际角色及状态变化写入审计记录。
        verify(repository).audit(eq("KNOWLEDGE_UPLOAD_CLEANUP_CLAIMED"),anyLong(),eq(1L),eq(7L),eq("CUSTOMER_SERVICE"),eq("trace"),eq("RUNNING"),eq(0),isNull(),isNull());
    }
    // 验证未经过十分钟静默期的失败知识上传不能进入清理。
    @Test void quietPeriodPreventsStartingRecentFailedUpload(){
        // 使用 文件数据 的 set 处理当前参数，结果用于本段业务约束校验。
        file.set(file("FAILED",NOW.minusMinutes(9),null));
        // 执行本场景业务入口并核对指定错误码，确认失败不会伪装为成功。
        expect(this::claim);
        // 确认绝不调用：把本次分配的标识及业务字段写入对应持久化记录。
        verify(repository,never()).insert(anyLong(),anyLong(),anyLong(),anyString(),any());
    }
    // 验证即使没有业务引用，ACTIVE 文件仍禁止恢复清理。
    @Test void activeFileIsAlwaysProtectedEvenWithoutReferences(){
        // 使用 文件数据 的 set 处理当前参数，结果用于本段业务约束校验。
        file.set(file("ACTIVE",NOW.minusHours(1),null));
        // 执行本场景业务入口并核对指定错误码，确认失败不会伪装为成功。
        expect(this::claim);
        // 确认绝不调用：把本次分配的标识及业务字段写入对应持久化记录。
        verify(repository,never()).insert(anyLong(),anyLong(),anyLong(),anyString(),any());
    }
    // 验证任意业务引用都会阻止创建清理意图。
    @Test void anyReferenceBlocksAdmission(){
        // 模拟 检查文件标识或对象路径是否已被任一业务引用，存在引用时禁止清理；本场景返回 成立。
        when(references.hasReferences(anyLong(),anyString())).thenReturn(true);
        // 执行本场景业务入口并核对指定错误码，确认失败不会伪装为成功。
        expect(this::claim);
        // 确认绝不调用：把本次分配的标识及业务字段写入对应持久化记录。
        verify(repository,never()).insert(anyLong(),anyLong(),anyLong(),anyString(),any());
    }
    // 验证过期上传中记录必须先提交 FAILED 状态，再进入清理执行。
    @Test void staleUploadingIsFailedBeforeIntentExecution(){
        // 使用 文件数据 的 set 处理当前参数，结果用于本段业务约束校验。
        file.set(file("UPLOADING",NOW.minusHours(1),null));
        // 校验领取条件后取得唯一、有限有效期的处理租约。
        claim();
        // 确认发生预期调用：将已过静默期且满足清理条件的上传中记录推进失败态。
        verify(repository).failUploading(1);
        // 检查打开私有对象输入流，调用者负责关闭；要求精确等于 "FAILED"。
        assertThat(file.get().status()).isEqualTo("FAILED");
    }
    // 验证确认指纹与当前文件快照不匹配时不能创建清理任务。
    @Test void mismatchedFingerprintCannotCreateIntent(){
        // 执行应失败的业务动作，断言其异常类型和稳定错误分类。
        assertThatThrownBy(()->service.claim(1,"f".repeat(64),authority,"trace")).isInstanceOf(ApiException.class);
        // 确认绝不调用：把本次分配的标识及业务字段写入对应持久化记录。
        verify(repository,never()).insert(anyLong(),anyLong(),anyLong(),anyString(),any());
    }
    // 测试 concurrentRequestCannotTakeUnexpiredLease：租约领取、失效与旧持有者隔离符合约定。
    @Test void concurrentRequestCannotTakeUnexpiredLease(){
        // 校验领取条件后取得唯一、有限有效期的处理租约。
        claim();
        // 执行本场景业务入口并核对指定错误码，确认失败不会伪装为成功。
        expect(this::claim);
        // 检查打开私有对象输入流，调用者负责关闭，下方断言限定预期状态或数据。
        assertThat(task.get().attempts()).isZero();
    }
    // 测试 expiredLeaseGetsNewTokenAndOldOwnerCannotReserveDelete：租约领取、失效与旧持有者隔离符合约定。
    @Test void expiredLeaseGetsNewTokenAndOldOwnerCannotReserveDelete(){
        // 计算并保存 first（第一次处理结果）：claim()（本 worker 持有的任务领取凭据）。
        var first=claim();
        // 计算并保存 old（old）：打开私有对象输入流，调用者负责关闭。
        Task old=task.get();
        // 使用 持久化的上传清理任务 的 set 处理当前参数，结果用于本段业务约束校验。
        task.set(new Task(old.id(),1,7,old.fingerprint(),"RUNNING",0,old.token(),NOW,null,null,NOW,NOW,null));
        // 计算并保存 second（第二次处理结果）：claim()（本 worker 持有的任务领取凭据）。
        var second=claim();
        // 检查第二次处理结果的本次清理租约的唯一凭据，下方断言限定预期状态或数据。
        assertThat(second.token()).isNotEqualTo(first.token());
        // 执行本场景业务入口并核对指定错误码，确认失败不会伪装为成功。
        expect(()->service.reserveDelete(first,authority,"trace"));
    }
    // 验证物理删除许可跨重试累计，达到三次后不再发出许可。
    @Test void deletionPermitsAreCumulativeAndStopAtThree(){
        // 计算并保存 claim（本 worker 持有的任务领取凭据）：claim()（本 worker 持有的任务领取凭据）。
        var claim=claim();
        // 按明确的起止边界逐项遍历，检查当前页、字符、片段或向量下标。
        for(int i=0;i<3;i++)assertThat(service.reserveDelete(claim,authority,"trace")).isTrue();
        // 检查在当前租约下先持久累计一次删除许可，最多发出三次物理删除，下方断言限定预期状态或数据。
        assertThat(service.reserveDelete(claim,authority,"trace")).isFalse();
        // 检查打开私有对象输入流，调用者负责关闭；要求精确等于 3。
        assertThat(task.get().attempts()).isEqualTo(3);
        // 检查打开私有对象输入流，调用者负责关闭；要求精确等于 "REVIEW_REQUIRED"。
        assertThat(task.get().status()).isEqualTo("REVIEW_REQUIRED");
    }
    // 测试 revocationAfterDeleteAttemptAuditPreventsSuccess：当前权限在处理中撤销时必须阻止成功结果。
    @Test void revocationAfterDeleteAttemptAuditPreventsSuccess(){
        // 建立 denied（denied）：线程可见的测试状态标记。
        var denied=new AtomicBoolean();
        // 计算并保存 current（本次读取的当前状态）：()->{。
        Supplier<Actor> current=()->{
            // 条件 denied.get() 决定当前分支；条件触发则当前数据库有效权限不足。
            if(denied.get())throw new ApiException(ErrorCode.ACCESS_DENIED,"Denied");
            // 返回当前用户及数据库有效角色。
            return new Actor(7,"CUSTOMER_SERVICE");
        }
        ;
        // 计算并保存 claim（本 worker 持有的任务领取凭据）：当前接口依赖的业务服务中的本 worker 持有的任务领取凭据。
        var claim=service.claim(1,service.detail(1,current).fingerprint(),current,"trace");
        // 模拟 inv的 getArgument 调用。
        doAnswer(inv->{if("KNOWLEDGE_UPLOAD_DELETE_ATTEMPT_REGISTERED".equals(inv.getArgument(0)))denied.set(true);return null;}).when(repository).audit(anyString(),anyLong(),anyLong(),anyLong(),nullable(String.class),nullable(String.class),nullable(String.class),anyInt(),nullable(String.class),nullable(String.class));
        // 执行本场景业务入口并核对指定错误码，确认失败不会伪装为成功。
        expect(() -> service.reserveDelete(claim,current,"trace"),ErrorCode.ACCESS_DENIED);
        // 确认发生预期调用：将明确操作、实际角色及状态变化写入审计记录。
        verify(repository).audit(eq("KNOWLEDGE_UPLOAD_DELETE_ATTEMPT_REGISTERED"),anyLong(),eq(1L),eq(7L),eq("CUSTOMER_SERVICE"),eq("trace"),eq("RUNNING"),eq(1),isNull(),isNull());
    }
    // 测试 finalAuthorizationFailureAfterDeleteAttemptAuditIsSanitized：审计写入与实际权限和业务变更保持一致。
    @Test void finalAuthorizationFailureAfterDeleteAttemptAuditIsSanitized(){
        // 建立 broken（broken）：线程可见的测试状态标记。
        var broken=new AtomicBoolean();
        // 计算并保存 current（本次读取的当前状态）：()->{。
        Supplier<Actor> current=()->{
            // 条件 broken.get() 决定当前分支；条件触发则依赖故障，返回固定消息避免暴露内部细节。
            if(broken.get())throw new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE,"Knowledge upload cleanup is currently unavailable.");
            // 返回当前用户及数据库有效角色。
            return new Actor(7,"CUSTOMER_SERVICE");
        }
        ;
        // 计算并保存 claim（本 worker 持有的任务领取凭据）：当前接口依赖的业务服务中的本 worker 持有的任务领取凭据。
        var claim=service.claim(1,service.detail(1,current).fingerprint(),current,"trace");
        // 模拟 inv的 getArgument 调用。
        doAnswer(inv->{if("KNOWLEDGE_UPLOAD_DELETE_ATTEMPT_REGISTERED".equals(inv.getArgument(0)))broken.set(true);return null;}).when(repository).audit(anyString(),anyLong(),anyLong(),anyLong(),nullable(String.class),nullable(String.class),nullable(String.class),anyInt(),nullable(String.class),nullable(String.class));
        // 执行本场景业务入口并核对指定错误码，确认失败不会伪装为成功。
        expect(() -> service.reserveDelete(claim,current,"trace"),ErrorCode.DEPENDENCY_UNAVAILABLE);
        // 确认发生预期调用：将明确操作、实际角色及状态变化写入审计记录。
        verify(repository).audit(eq("KNOWLEDGE_UPLOAD_DELETE_ATTEMPT_REGISTERED"),anyLong(),eq(1L),eq(7L),eq("CUSTOMER_SERVICE"),eq("trace"),eq("RUNNING"),eq(1),isNull(),isNull());
    }
    // 验证领取后新增业务引用会阻止获得物理删除许可。
    @Test void referencesAddedAfterClaimPreventNetworkPermit(){
        // 计算并保存 claim（本 worker 持有的任务领取凭据）：claim()（本 worker 持有的任务领取凭据）。
        var claim=claim();
        // 模拟 检查文件标识或对象路径是否已被任一业务引用，存在引用时禁止清理；本场景返回 成立。
        when(references.hasReferences(anyLong(),anyString())).thenReturn(true);
        // 执行本场景业务入口并核对指定错误码，确认失败不会伪装为成功。
        expect(()->service.validate(claim,authority));
        // 检查打开私有对象输入流，调用者负责关闭，下方断言限定预期状态或数据。
        assertThat(task.get().attempts()).isZero();
    }
    // 测试 completionHasOneAtomicMetadataStateAndActualRoleAudit：审计写入与实际权限和业务变更保持一致。
    @Test void completionHasOneAtomicMetadataStateAndActualRoleAudit(){
        // 计算并保存 claim（本 worker 持有的任务领取凭据）：claim()（本 worker 持有的任务领取凭据）。
        var claim=claim();
        // 在当前租约下先持久累计一次删除许可，最多发出三次物理删除。
        service.reserveDelete(claim,authority,"trace");
        // 确认对象不存在后原子提交文件逻辑删除、清理完成状态和审计。
        service.complete(claim,"DELETE_CONFIRMED",authority,"trace");
        // 检查打开私有对象输入流，调用者负责关闭；要求精确等于 "DELETED"。
        assertThat(file.get().status()).isEqualTo("DELETED");
        // 检查打开私有对象输入流，调用者负责关闭；要求精确等于 "COMPLETED"。
        assertThat(task.get().status()).isEqualTo("COMPLETED");
        // 确认发生预期调用：将明确操作、实际角色及状态变化写入审计记录。
        verify(repository).audit(eq("KNOWLEDGE_UPLOAD_CLEANUP_COMPLETED"),anyLong(),eq(1L),eq(7L),eq("CUSTOMER_SERVICE"),eq("trace"),eq("COMPLETED"),eq(1),eq("DELETE_CONFIRMED"),isNull());
    }
    // 测试 revocationAfterCompletionAuditPreventsSuccess：当前权限在处理中撤销时必须阻止成功结果。
    @Test void revocationAfterCompletionAuditPreventsSuccess(){
        // 建立 denied（denied）：线程可见的测试状态标记。
        var denied=new AtomicBoolean();
        // 计算并保存 current（本次读取的当前状态）：()->{。
        Supplier<Actor> current=()->{
            // 条件 denied.get() 决定当前分支；条件触发则当前数据库有效权限不足。
            if(denied.get())throw new ApiException(ErrorCode.ACCESS_DENIED,"Denied");
            // 返回当前用户及数据库有效角色。
            return new Actor(7,"CUSTOMER_SERVICE");
        }
        ;
        // 计算并保存 claim（本 worker 持有的任务领取凭据）：当前接口依赖的业务服务中的本 worker 持有的任务领取凭据。
        var claim=service.claim(1,service.detail(1,current).fingerprint(),current,"trace");
        // 在当前租约下先持久累计一次删除许可，最多发出三次物理删除。
        service.reserveDelete(claim,current,"trace");
        // 模拟 inv的 getArgument 调用。
        doAnswer(inv->{if("KNOWLEDGE_UPLOAD_CLEANUP_COMPLETED".equals(inv.getArgument(0)))denied.set(true);return null;}).when(repository).audit(anyString(),anyLong(),anyLong(),anyLong(),nullable(String.class),nullable(String.class),nullable(String.class),anyInt(),nullable(String.class),nullable(String.class));
        // 执行本场景业务入口并核对指定错误码，确认失败不会伪装为成功。
        expect(() -> service.complete(claim,"DELETE_CONFIRMED",current,"trace"),ErrorCode.ACCESS_DENIED);
        // 确认发生预期调用：将明确操作、实际角色及状态变化写入审计记录。
        verify(repository).audit(eq("KNOWLEDGE_UPLOAD_CLEANUP_COMPLETED"),anyLong(),eq(1L),eq(7L),eq("CUSTOMER_SERVICE"),eq("trace"),eq("COMPLETED"),eq(1),eq("DELETE_CONFIRMED"),isNull());
    }
    // 测试 finalAuthorizationFailureAfterCompletionAuditIsSanitized：审计写入与实际权限和业务变更保持一致。
    @Test void finalAuthorizationFailureAfterCompletionAuditIsSanitized(){
        // 建立 broken（broken）：线程可见的测试状态标记。
        var broken=new AtomicBoolean();
        // 计算并保存 current（本次读取的当前状态）：()->{。
        Supplier<Actor> current=()->{
            // 条件 broken.get() 决定当前分支；条件触发则依赖故障，返回固定消息避免暴露内部细节。
            if(broken.get())throw new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE,"Knowledge upload cleanup is currently unavailable.");
            // 返回当前用户及数据库有效角色。
            return new Actor(7,"CUSTOMER_SERVICE");
        }
        ;
        // 计算并保存 claim（本 worker 持有的任务领取凭据）：当前接口依赖的业务服务中的本 worker 持有的任务领取凭据。
        var claim=service.claim(1,service.detail(1,current).fingerprint(),current,"trace");
        // 在当前租约下先持久累计一次删除许可，最多发出三次物理删除。
        service.reserveDelete(claim,current,"trace");
        // 模拟 inv的 getArgument 调用。
        doAnswer(inv->{if("KNOWLEDGE_UPLOAD_CLEANUP_COMPLETED".equals(inv.getArgument(0)))broken.set(true);return null;}).when(repository).audit(anyString(),anyLong(),anyLong(),anyLong(),nullable(String.class),nullable(String.class),nullable(String.class),anyInt(),nullable(String.class),nullable(String.class));
        // 执行本场景业务入口并核对指定错误码，确认失败不会伪装为成功。
        expect(() -> service.complete(claim,"DELETE_CONFIRMED",current,"trace"),ErrorCode.DEPENDENCY_UNAVAILABLE);
        // 确认发生预期调用：将明确操作、实际角色及状态变化写入审计记录。
        verify(repository).audit(eq("KNOWLEDGE_UPLOAD_CLEANUP_COMPLETED"),anyLong(),eq(1L),eq(7L),eq("CUSTOMER_SERVICE"),eq("trace"),eq("COMPLETED"),eq(1),eq("DELETE_CONFIRMED"),isNull());
    }
    // 验证仅有完成状态但缺少持久审计回执时不能作为成功重放。
    @Test void completedStateWithoutDurableReceiptCannotBeReplayed(){
        // 计算并保存 claim（本 worker 持有的任务领取凭据）：claim()（本 worker 持有的任务领取凭据）。
        var claim=claim();
        // 确认对象不存在后原子提交文件逻辑删除、清理完成状态和审计。
        service.complete(claim,"ABSENT_CONFIRMED",authority,"trace");
        // 执行本场景业务入口并核对指定错误码，确认失败不会伪装为成功。
        expect(this::claim);
    }
    // 提供上传测试文件或映射数据库文件元数据。
    FileRow file(String status,LocalDateTime created,LocalDateTime deleted){
        // 返回FileRow 数据。
        return new FileRow(1,7,"synthetic","knowledge/9/2026/10/00000000-0000-0000-0000-000000000001.txt","unit.txt","text/plain",8,new byte[32],status,created,deleted);
    }
    // 对文件身份、内容和元数据计算指纹，绑定本次明确清理确认。
    String fingerprint(){
        // 返回当前接口依赖的业务服务中的查询详情。
        return service.detail(1,authority).fingerprint();
    }
    // 校验领取条件后取得唯一、有限有效期的处理租约。
    Claim claim(){
        // 返回当前接口依赖的业务服务中的本 worker 持有的任务领取凭据。
        return service.claim(1,fingerprint(),authority,"trace");
    }
    // 执行传入业务动作并核对期望错误类型或错误码。
    void expect(org.assertj.core.api.ThrowableAssert.ThrowingCallable work){
        // 执行本场景业务入口并核对指定错误码，确认失败不会伪装为成功。
        expect(work,ErrorCode.STATE_CONFLICT);
    }
    // 执行传入业务动作并核对期望错误类型或错误码。
    void expect(org.assertj.core.api.ThrowableAssert.ThrowingCallable work,ErrorCode code){
        // 执行应失败的业务动作，断言其异常类型和稳定错误分类。
        assertThatThrownBy(work).isInstanceOf(ApiException.class).satisfies(e->assertThat(((ApiException)e).errorCode()).isEqualTo(code));
    }
}
