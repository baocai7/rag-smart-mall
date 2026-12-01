// 文件管理模块：模块边界。
package com.example.smartmall.file;

// 引入 *：AssertJ 结果与异常断言。
import static org.assertj.core.api.Assertions.*;
// 引入 *：Mockito 依赖模拟与交互验证。
import static org.mockito.Mockito.*;
// 引入 *：Mockito 依赖模拟与交互验证。
import static org.mockito.ArgumentMatchers.*;
// 引入 *：文件模块业务服务与内部结果类型。
import com.example.smartmall.file.application.*;
// 引入 *：文件模块业务服务与内部结果类型。
import com.example.smartmall.file.application.KnowledgeUploadCleanupTransactions.*;
// 引入 *：文件模块领域模型与持久化端口。
import com.example.smartmall.file.domain.*;
// 引入 *：文件模块共享测试与业务类型。
import com.example.smartmall.shared.error.*;
// 引入 Supplier：集合、可选值及数据校验。
import java.util.function.Supplier;
// 引入 *：JUnit 测试生命周期与场景标记。
import org.junit.jupiter.api.*;

// 验证在事务外观察并删除私有知识上传对象，用短事务租约、累计删除许可和持久回执处理重试与响应丢失的正常路径、边界与失败保护。
class KnowledgeUploadCleanupServiceTests {
    // 创建 transactions 的模拟依赖，用于限定外部交互和故障。
    final KnowledgeUploadCleanupTransactions transactions=mock(KnowledgeUploadCleanupTransactions.class);
    // 创建 presence 的模拟依赖，用于限定外部交互和故障。
    final PrivateObjectPresence presence=mock(PrivateObjectPresence.class);
    // 创建 storage 的模拟依赖，用于限定外部交互和故障。
    final ObjectStorage storage=mock(ObjectStorage.class);
    // 建立 service（当前接口依赖的业务服务）：KnowledgeUploadCleanupService 数据。
    final KnowledgeUploadCleanupService service=new KnowledgeUploadCleanupService(transactions,presence,storage);
    // 建立 authority（每次访问时重新获取当前权限的回调）：()->new Actor(7,"CUSTOMER_SERVICE")。
    final Supplier<Actor> authority=()->new Actor(7,"CUSTOMER_SERVICE");
    // 建立 claim（本 worker 持有的任务领取凭据）：绑定清理任务、文件指纹与租约 token 的领取凭据。
    final Claim claim=new Claim(1,2,7,"a".repeat(64),"unit-token",null);
    // 建立 result（本次处理结果）：不暴露私有路径的上传清理视图。
    final View result=new View("1","unit.txt","text/plain",8,"DELETED",null,"COMPLETED",1,"DELETE_CONFIRMED",null,false,java.util.List.of("FILE_STATE_PROTECTED"),"a".repeat(64),null,null);
    // 为每个测试建立模拟依赖和有效默认样本。
    @BeforeEach void setup(){
        // 模拟 校验领取条件后取得唯一、有限有效期的处理租约；本场景返回 本 worker 持有的任务领取凭据。
        when(transactions.claim(1,claim.fingerprint(),authority,"trace")).thenReturn(claim);
        // 模拟 检查操作身份、目标或持久租约是否满足当前动作要求；本场景返回 Address 数据。
        when(transactions.validate(claim,authority)).thenReturn(new Address("synthetic","key"));
        // 模拟 在当前租约下先持久累计一次删除许可，最多发出三次物理删除；本场景返回 成立。
        when(transactions.reserveDelete(claim,authority,"trace")).thenReturn(true);
        // 模拟 确认对象不存在后原子提交文件逻辑删除、清理完成状态和审计；本场景返回 本次处理结果。
        when(transactions.complete(eq(claim),anyString(),eq(authority),eq("trace"))).thenReturn(result);
    }
    // 验证对象已不存在时直接登记确认缺失，不消耗物理删除许可。
    @Test void absentObjectCompletesWithoutDeletionPermit(){
        // 模拟 探测对象是否存在，仅明确的不存在结果返回 false；本场景返回 不成立。
        when(presence.exists("synthetic","key")).thenReturn(false);
        // 检查run()；要求与原结果为同一对象 本次处理结果。
        assertThat(run()).isSameAs(result);
        // 确认发生预期调用：确认对象不存在后原子提交文件逻辑删除、清理完成状态和审计。
        verify(transactions).complete(claim,"ABSENT_CONFIRMED",authority,"trace");
        // 确认绝不调用：在当前租约下先持久累计一次删除许可，最多发出三次物理删除。
        verify(transactions,never()).reserveDelete(any(),any(),anyString());
        // 确认被保护的依赖没有额外调用，失败路径不得产生后续副作用。
        verifyNoInteractions(storage);
    }
    // 验证对象存在时先持久登记一次删除许可，物理删除后再次核实不存在才完成。
    @Test void presentObjectGetsOneDurablePermitAndVerifiedDeletion(){
        // 模拟 探测对象是否存在，仅明确的不存在结果返回 false；本场景返回 true,false。
        when(presence.exists("synthetic","key")).thenReturn(true,false);
        // 检查run()；要求与原结果为同一对象 本次处理结果。
        assertThat(run()).isSameAs(result);
        // 计算并保存 order（order）：inOrder(transactions,storage)（知识上传清理短事务服务、私有对象存储接口）。
        var order=inOrder(transactions,storage);
        // 确认按顺序调用：在当前租约下先持久累计一次删除许可，最多发出三次物理删除。
        order.verify(transactions).reserveDelete(claim,authority,"trace");
        // 确认按顺序调用：删除精确指定的对象或标记文件元数据已删除。
        order.verify(storage).delete("synthetic","key");
        // 确认按顺序调用：确认对象不存在后原子提交文件逻辑删除、清理完成状态和审计。
        order.verify(transactions).complete(claim,"DELETE_CONFIRMED",authority,"trace");
    }
    // 验证删除响应丢失后通过对象不存在确认结果，避免重复发出第二次删除。
    @Test void lostDeleteAcknowledgementIsResolvedByAbsenceWithoutSecondDelete(){
        // 模拟 探测对象是否存在，仅明确的不存在结果返回 false；本场景返回 true,false。
        when(presence.exists("synthetic","key")).thenReturn(true,false);
        // 注入当前依赖的失败或回调，覆盖下面的恢复与错误边界。
        doThrow(new IllegalStateException("private storage failure")).when(storage).delete(anyString(),anyString());
        // 检查run()；要求与原结果为同一对象 本次处理结果。
        assertThat(run()).isSameAs(result);
        // 确认只调用一次：删除精确指定的对象或标记文件元数据已删除。
        verify(storage,times(1)).delete(anyString(),anyString());
        // 确认发生预期调用：确认对象不存在后原子提交文件逻辑删除、清理完成状态和审计。
        verify(transactions).complete(claim,"ABSENT_CONFIRMED",authority,"trace");
    }
    // 验证存在性探测失败时保留待处理意图，不发起对象删除。
    @Test void failedObservationPreservesPendingIntentAndDoesNotDelete(){
        // 模拟 探测对象是否存在，仅明确的不存在结果返回 false；本场景注入依赖失败。
        when(presence.exists(anyString(),anyString())).thenThrow(new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE,"private observation failure"));
        // 执行本场景业务入口并核对指定错误码，确认失败不会伪装为成功。
        expect(ErrorCode.DEPENDENCY_UNAVAILABLE);
        // 确认被保护的依赖没有额外调用，失败路径不得产生后续副作用。
        verifyNoInteractions(storage);
        // 确认发生预期调用：只释放精确匹配的旧租约，保留失败分类并按剩余预算回到待处理或人工复核。
        verify(transactions).defer(claim,"DEPENDENCY_UNAVAILABLE","trace");
    }
    // 测试 exhaustedBudgetNeverIssuesAnotherDelete：失败重试和对象删除次数不能超过持久化预算。
    @Test void exhaustedBudgetNeverIssuesAnotherDelete(){
        // 模拟 探测对象是否存在，仅明确的不存在结果返回 false；本场景返回 成立。
        when(presence.exists(anyString(),anyString())).thenReturn(true);
        // 模拟 在当前租约下先持久累计一次删除许可，最多发出三次物理删除；本场景返回 不成立。
        when(transactions.reserveDelete(claim,authority,"trace")).thenReturn(false);
        // 执行本场景业务入口并核对指定错误码，确认失败不会伪装为成功。
        expect(ErrorCode.STATE_CONFLICT);
        // 确认被保护的依赖没有额外调用，失败路径不得产生后续副作用。
        verifyNoInteractions(storage);
    }
    // 测试 revokedAuthorityAfterObservationPreventsDelete：当前有效授权必须优先于旧身份快照。
    @Test void revokedAuthorityAfterObservationPreventsDelete(){
        // 模拟 探测对象是否存在，仅明确的不存在结果返回 false；本场景返回 成立。
        when(presence.exists(anyString(),anyString())).thenReturn(true);
        // 模拟 在当前租约下先持久累计一次删除许可，最多发出三次物理删除；本场景注入依赖失败。
        when(transactions.reserveDelete(claim,authority,"trace")).thenThrow(new ApiException(ErrorCode.ACCESS_DENIED,"Denied"));
        // 执行本场景业务入口并核对指定错误码，确认失败不会伪装为成功。
        expect(ErrorCode.ACCESS_DENIED);
        // 确认被保护的依赖没有额外调用，失败路径不得产生后续副作用。
        verifyNoInteractions(storage);
    }
    // 测试 auditFailureAfterPhysicalDeletionDoesNotSendAnotherDelete：审计失败不能被包装为业务成功。
    @Test void auditFailureAfterPhysicalDeletionDoesNotSendAnotherDelete(){
        // 模拟 探测对象是否存在，仅明确的不存在结果返回 false；本场景返回 true,false。
        when(presence.exists(anyString(),anyString())).thenReturn(true,false);
        // 模拟 确认对象不存在后原子提交文件逻辑删除、清理完成状态和审计；本场景注入依赖失败。
        when(transactions.complete(eq(claim),anyString(),eq(authority),eq("trace"))).thenThrow(new org.springframework.dao.DataAccessResourceFailureException("private audit failure"));
        // 执行本场景业务入口并核对指定错误码，确认失败不会伪装为成功。
        expect(ErrorCode.DEPENDENCY_UNAVAILABLE);
        // 确认只调用一次：删除精确指定的对象或标记文件元数据已删除。
        verify(storage,times(1)).delete(anyString(),anyString());
        // 确认只调用一次：确认对象不存在后原子提交文件逻辑删除、清理完成状态和审计。
        verify(transactions,times(1)).complete(eq(claim),anyString(),eq(authority),eq("trace"));
    }
    // 验证完成提交应答丢失时回查持久回执，避免重新删除或撤回已完成结果。
    @Test void lostCompletionCommitAcknowledgementUsesPersistedReceipt(){
        // 模拟 探测对象是否存在，仅明确的不存在结果返回 false；本场景返回 true,false。
        when(presence.exists(anyString(),anyString())).thenReturn(true,false);
        // 模拟 确认对象不存在后原子提交文件逻辑删除、清理完成状态和审计；本场景注入依赖失败。
        when(transactions.complete(eq(claim),anyString(),eq(authority),eq("trace"))).thenThrow(new org.springframework.transaction.TransactionSystemException("private commit failure"));
        // 模拟 异常后回查持久完成审计，防止响应丢失造成重复删除；本场景返回 本次处理结果。
        when(transactions.completedIfRecorded(claim,authority)).thenReturn(result);
        // 检查run()；要求与原结果为同一对象 本次处理结果。
        assertThat(run()).isSameAs(result);
        // 确认绝不调用：只释放精确匹配的旧租约，保留失败分类并按剩余预算回到待处理或人工复核。
        verify(transactions,never()).defer(any(),anyString(),anyString());
    }
    // 测试 revokedAuthorityAfterRecordedCompletionWithholdsReceipt：当前有效授权必须优先于旧身份快照。
    @Test void revokedAuthorityAfterRecordedCompletionWithholdsReceipt(){
        // 模拟 探测对象是否存在，仅明确的不存在结果返回 false；本场景返回 true,false。
        when(presence.exists(anyString(),anyString())).thenReturn(true,false);
        // 模拟 确认对象不存在后原子提交文件逻辑删除、清理完成状态和审计；本场景注入依赖失败。
        when(transactions.complete(eq(claim),anyString(),eq(authority),eq("trace"))).thenThrow(new org.springframework.transaction.TransactionSystemException("private commit failure"));
        // 模拟 异常后回查持久完成审计，防止响应丢失造成重复删除；本场景注入依赖失败。
        when(transactions.completedIfRecorded(claim,authority)).thenThrow(new ApiException(ErrorCode.ACCESS_DENIED,"Denied"));
        // 执行本场景业务入口并核对指定错误码，确认失败不会伪装为成功。
        expect(ErrorCode.ACCESS_DENIED);
        // 确认发生预期调用：只释放精确匹配的旧租约，保留失败分类并按剩余预算回到待处理或人工复核。
        verify(transactions).defer(claim,"ACCESS_DENIED","trace");
    }
    // 验证已完成清理的自然重放直接复用有效回执，不访问对象存储。
    @Test void alreadyCompletedNaturalReplayNeverContactsStorage(){
        // 模拟 校验领取条件后取得唯一、有限有效期的处理租约；本场景返回 绑定清理任务、文件指纹与租约 token 的领取凭据。
        when(transactions.claim(1,claim.fingerprint(),authority,"trace")).thenReturn(new Claim(1,2,7,claim.fingerprint(),null,result));
        // 检查run()；要求与原结果为同一对象 本次处理结果。
        assertThat(run()).isSameAs(result);
        // 确认被保护的依赖没有额外调用，失败路径不得产生后续副作用。
        verifyNoInteractions(presence,storage);
    }
    // 验证删除返回后对象仍存在时，不能声称清理完成。
    @Test void objectStillPresentAfterDeleteIsNotReportedCompleted(){
        // 模拟 探测对象是否存在，仅明确的不存在结果返回 false；本场景返回 成立。
        when(presence.exists(anyString(),anyString())).thenReturn(true);
        // 执行本场景业务入口并核对指定错误码，确认失败不会伪装为成功。
        expect(ErrorCode.DEPENDENCY_UNAVAILABLE);
        // 确认绝不调用：确认对象不存在后原子提交文件逻辑删除、清理完成状态和审计。
        verify(transactions,never()).complete(any(),anyString(),any(),anyString());
        // 确认只调用一次：删除精确指定的对象或标记文件元数据已删除。
        verify(storage,times(1)).delete(anyString(),anyString());
    }
    // 调用当前测试的知识上传清理入口。
    View run(){
        // 返回基于确认的文件指纹执行有租约和预算保护的上传清理。
        return service.cleanup(1,claim.fingerprint(),authority,"trace");
    }
    // 执行传入业务动作并核对期望错误类型或错误码。
    void expect(ErrorCode code){
        // 执行应失败的业务动作，断言其异常类型和稳定错误分类。
        assertThatThrownBy(this::run).isInstanceOf(ApiException.class).satisfies(e->assertThat(((ApiException)e).errorCode()).isEqualTo(code)).hasMessageNotContaining("private");
    }
}
