// 文件管理模块：模块边界。
package com.example.smartmall.file;

// 引入 *：AssertJ 结果与异常断言。
import static org.assertj.core.api.Assertions.*;
// 引入 *：Mockito 依赖模拟与交互验证。
import static org.mockito.Mockito.*;
// 引入 FailedProductMediaRecoveryService：在锁定的失败商品媒体记录上核对所有者、对象路径、静默期和引用，删除对象后标记元数据已删除。
import com.example.smartmall.file.application.FailedProductMediaRecoveryService;
// 引入 FailedProductMediaRepository：失败商品媒体的所有权、引用及状态检查端口。
import com.example.smartmall.file.domain.FailedProductMediaRepository;
// 引入 ObjectStorage：按存储桶和对象路径读写私有文件的端口，读取流由调用者关闭。
import com.example.smartmall.file.domain.ObjectStorage;
// 引入 MinioProperties：绑定对象存储配置，给连接、写入和读取设置有限超时，并在启用时检查必需字段。
import com.example.smartmall.file.infrastructure.storage.MinioProperties;
// 引入 ApiException：统一业务错误与对外错误码。
import com.example.smartmall.shared.error.ApiException;
// 引入 ErrorCode：统一业务错误与对外错误码。
import com.example.smartmall.shared.error.ErrorCode;
// 引入 *：UTC 时间、时长和租约截止时间计算。
import java.time.*;
// 引入 Optional：集合、可选值及数据校验。
import java.util.Optional;
// 引入 Test：JUnit 测试生命周期与场景标记。
import org.junit.jupiter.api.Test;

// 验证在锁定的失败商品媒体记录上核对所有者、对象路径、静默期和引用，删除对象后标记元数据已删除的正常路径、边界与失败保护。
class FailedProductMediaRecoveryServiceTests {
    // 计算并保存 NOW（NOW）：校验请求或文件内容并转换为业务可用的数据结构。
    static final Instant NOW=Instant.parse("2026-10-26T05:00:00Z");
    // 服务端生成对象路径的严格格式白名单，拒绝删除任意客户端路径。
    static final String KEY="product-media/2026/10/12345678-1234-1234-1234-123456789abc.png";
    // 创建 repo 的模拟依赖，用于限定外部交互和故障。
    final FailedProductMediaRepository repo=mock(FailedProductMediaRepository.class);
    // 创建 storage 的模拟依赖，用于限定外部交互和故障。
    final ObjectStorage storage=mock(ObjectStorage.class);
    // 建立 props（props）：MinioProperties 数据。
    final MinioProperties props=new MinioProperties(true,"http://127.0.0.1:9000","synthetic","synthetic","bucket");
    // 建立 service（当前接口依赖的业务服务）：FailedProductMediaRecoveryService 数据。
    final FailedProductMediaRecoveryService service=new FailedProductMediaRecoveryService(repo,storage,props,Clock.fixed(NOW,ZoneOffset.UTC));
    // 构造带完整文件或发布身份的候选快照。
    FailedProductMediaRepository.Candidate candidate(String state,Instant created,boolean deleted){
        // 返回Candidate 数据。
        return new FailedProductMediaRepository.Candidate(1,2,"bucket",KEY,state,created,deleted);
    }
    // 为恢复服务配置合法候选文件及无引用状态。
    void stub(FailedProductMediaRepository.Candidate file){
        // 模拟 按文件身份限定并加行锁读取待恢复媒体；本场景返回 Optional.of(file)（文件数据）。
        when(repo.lock(1,2,"bucket")).thenReturn(Optional.of(file));
    }
    // 构造当前状态、身份快照或并发版本不符合预期的冲突错误。
    void conflict(){
        // 执行应失败的业务动作，断言其异常类型和稳定错误分类。
        assertThatThrownBy(()->service.recover(1,2,KEY)).isInstanceOf(ApiException.class).satisfies(e->assertThat(((ApiException)e).errorCode()).isEqualTo(ErrorCode.STATE_CONFLICT));
    }

    // 测试 refusesInvalidIdentityAndUnsafeKeysBeforeRepositoryOrStorage：非法输入在触及后续业务副作用前被拒绝。
    @Test void refusesInvalidIdentityAndUnsafeKeysBeforeRepositoryOrStorage(){
        // 逐项处理String 数据，当前项为 key（桶内对象路径）。
        for(String key:new String[]{"../outside","product-media/2026/13/12345678-1234-1234-1234-123456789abc.png",KEY+"?signature=x",KEY.replace(".png","xpng")})assertThatThrownBy(()->service.recover(1,2,key)).isInstanceOf(ApiException.class);
        // 执行应失败的业务动作，断言其异常类型和稳定错误分类。
        assertThatThrownBy(()->service.recover(0,2,KEY)).isInstanceOf(ApiException.class);
        // 执行应失败的业务动作，断言其异常类型和稳定错误分类。
        assertThatThrownBy(()->service.recover(1,0,KEY)).isInstanceOf(ApiException.class);
        // 确认被保护的依赖没有额外调用，失败路径不得产生后续副作用。
        verifyNoInteractions(repo,storage);
    }
    // 验证文件不属于精确所有者和桶范围时不访问对象存储。
    @Test void scopeMissNeverTouchesStorage(){
        // 模拟 按文件身份限定并加行锁读取待恢复媒体；本场景返回 Optional.empty()。
        when(repo.lock(1,2,"bucket")).thenReturn(Optional.empty());
        // 执行应失败的业务动作，断言其异常类型和稳定错误分类。
        assertThatThrownBy(()->service.recover(1,2,KEY)).isInstanceOf(ApiException.class).satisfies(e->assertThat(((ApiException)e).errorCode()).isEqualTo(ErrorCode.RESOURCE_NOT_FOUND));
        // 确认被保护的依赖没有额外调用，失败路径不得产生后续副作用。
        verifyNoInteractions(storage);
    }
    // 验证有效文件、上传中记录、近期失败及不一致删除态都不能误清理。
    @Test void activeUploadingRecentAndInconsistentDeletedRecordsAreProtected(){
        // 逐项处理Candidate 数据，当前项为 file（文件数据）。
        for(var file:new FailedProductMediaRepository.Candidate[]{candidate("ACTIVE",NOW.minusSeconds(600),false),candidate("UPLOADING",NOW.minusSeconds(600),false),candidate("FAILED",NOW.minusSeconds(299),false),candidate("FAILED",NOW.minusSeconds(600),true),candidate("DELETED",NOW.minusSeconds(600),false)}){
            // 为当前构造或调用提供文件数据。
            stub(file);
            // 构造当前状态、身份快照或并发版本不符合预期的冲突错误。
            conflict();
        }
        // 确认被保护的依赖没有额外调用，失败路径不得产生后续副作用。
        verifyNoInteractions(storage);
    }
    // 验证只有服务端存储路径与预期精确相等时才能删除。
    @Test void exactObjectKeyIsRequired(){
        // 使用 NOW 的 minusSeconds 处理当前参数，结果用于本段业务约束校验。
        stub(candidate("FAILED",NOW.minusSeconds(600),false));
        // 执行应失败的业务动作，断言其异常类型和稳定错误分类。
        assertThatThrownBy(()->service.recover(1,2,KEY.replace(".png",".pdf"))).isInstanceOf(ApiException.class);
        // 确认被保护的依赖没有额外调用，失败路径不得产生后续副作用。
        verifyNoInteractions(storage);
    }
    // 验证任何业务引用都会阻止对象物理删除。
    @Test void referencesPreventIrreversibleDeletion(){
        // 使用 NOW 的 minusSeconds 处理当前参数，结果用于本段业务约束校验。
        stub(candidate("FAILED",NOW.minusSeconds(600),false));
        // 模拟 检查文件标识或对象路径是否已被任一业务引用，存在引用时禁止清理；本场景返回 成立。
        when(repo.hasReferences(1,KEY)).thenReturn(true);
        // 构造当前状态、身份快照或并发版本不符合预期的冲突错误。
        conflict();
        // 确认被保护的依赖没有额外调用，失败路径不得产生后续副作用。
        verifyNoInteractions(storage);
    }
    // 测试 failedStorageLeavesMetadataRetryable：重试幂等性、退避时刻或允许条件符合约定。
    @Test void failedStorageLeavesMetadataRetryable(){
        // 计算并保存 file（文件数据）：candidate("FAILED",NOW.minusSeconds(600),false)（待处理候选快照）。
        var file=candidate("FAILED",NOW.minusSeconds(600),false);
        // 为当前构造或调用提供文件数据。
        stub(file);
        // 注入当前依赖的失败或回调，覆盖下面的恢复与错误边界。
        doThrow(new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE,"unavailable")).when(storage).delete("bucket",KEY);
        // 执行应失败的业务动作，断言其异常类型和稳定错误分类。
        assertThatThrownBy(()->service.recover(1,2,KEY)).isInstanceOf(ApiException.class);
        // 确认绝不调用：以精确身份和允许状态为条件登记文件逻辑删除。
        verify(repo,never()).markDeleted(any());
    }
    // 测试 successfulDeletePrecedesMetadataAndExactQuietBoundaryIsEligible：输入或处理数量的边界按约定生效。
    @Test void successfulDeletePrecedesMetadataAndExactQuietBoundaryIsEligible(){
        // 计算并保存 file（文件数据）：candidate("FAILED",NOW.minusSeconds(300),false)（待处理候选快照）。
        var file=candidate("FAILED",NOW.minusSeconds(300),false);
        // 为当前构造或调用提供文件数据。
        stub(file);
        // 模拟 以精确身份和允许状态为条件登记文件逻辑删除；本场景返回 成立。
        when(repo.markDeleted(file)).thenReturn(true);
        // 检查核对当前所有者、显式确认及失败文件状态后恢复清理；要求精确等于 FailedProductMediaRecoveryService.Result.DELETED。
        assertThat(service.recover(1,2,KEY)).isEqualTo(FailedProductMediaRecoveryService.Result.DELETED);
        // 计算并保存 order（order）：inOrder(storage,repo)（私有对象存储接口）。
        var order=inOrder(storage,repo);
        // 确认按顺序调用：删除精确指定的对象或标记文件元数据已删除。
        order.verify(storage).delete("bucket",KEY);
        // 确认按顺序调用：以精确身份和允许状态为条件登记文件逻辑删除。
        order.verify(repo).markDeleted(file);
    }
    // 测试 metadataConflictCanRetryIdempotentStorageDelete：重试幂等性、退避时刻或允许条件符合约定。
    @Test void metadataConflictCanRetryIdempotentStorageDelete(){
        // 计算并保存 file（文件数据）：candidate("FAILED",NOW.minusSeconds(600),false)（待处理候选快照）。
        var file=candidate("FAILED",NOW.minusSeconds(600),false);
        // 为当前构造或调用提供文件数据。
        stub(file);
        // 模拟 以精确身份和允许状态为条件登记文件逻辑删除；本场景返回 false,true。
        when(repo.markDeleted(file)).thenReturn(false,true);
        // 构造当前状态、身份快照或并发版本不符合预期的冲突错误。
        conflict();
        // 检查核对当前所有者、显式确认及失败文件状态后恢复清理；要求精确等于 FailedProductMediaRecoveryService.Result.DELETED。
        assertThat(service.recover(1,2,KEY)).isEqualTo(FailedProductMediaRecoveryService.Result.DELETED);
        // 确认按声明次数调用：删除精确指定的对象或标记文件元数据已删除。
        verify(storage,times(2)).delete("bucket",KEY);
    }
    // 验证已匹配的删除元数据幂等返回，不重复删除对象。
    @Test void matchingDeletedMetadataDoesNotIssueAnotherDelete(){
        // 使用 NOW 的 minusSeconds 处理当前参数，结果用于本段业务约束校验。
        stub(candidate("DELETED",NOW.minusSeconds(600),true));
        // 检查核对当前所有者、显式确认及失败文件状态后恢复清理；要求精确等于 FailedProductMediaRecoveryService.Result.ALREADY_MARKED_DELETED。
        assertThat(service.recover(1,2,KEY)).isEqualTo(FailedProductMediaRecoveryService.Result.ALREADY_MARKED_DELETED);
        // 确认被保护的依赖没有额外调用，失败路径不得产生后续副作用。
        verifyNoInteractions(storage);
    }
}
