// 文件管理模块：模块边界。
package com.example.smartmall.file;
// 引入 *：AssertJ 结果与异常断言。
import static org.assertj.core.api.Assertions.*;
// 引入 *：Mockito 依赖模拟与交互验证。
import static org.mockito.Mockito.*;
// 引入 OwnedFailedMediaQueryService：分页列出当前用户在配置桶中创建的失败商品媒体，仅返回有限文件元数据。
import com.example.smartmall.file.application.OwnedFailedMediaQueryService;
// 引入 FailedProductMediaRepository：失败商品媒体的所有权、引用及状态检查端口。
import com.example.smartmall.file.domain.FailedProductMediaRepository;
// 引入 MinioProperties：绑定对象存储配置，给连接、写入和读取设置有限超时，并在启用时检查必需字段。
import com.example.smartmall.file.infrastructure.storage.MinioProperties;
// 引入 *：文件模块共享测试与业务类型。
import com.example.smartmall.shared.security.*;
// 引入 *：文件模块共享测试与业务类型。
import com.example.smartmall.shared.error.*;
// 引入 Instant：UTC 时间、时长和租约截止时间计算。
import java.time.Instant;
// 引入 *：集合、可选值及数据校验。
import java.util.*;
// 引入 AtomicBoolean：线程调度、心跳与并发控制。
import java.util.concurrent.atomic.AtomicBoolean;
// 引入 AtomicLong：线程调度、心跳与并发控制。
import java.util.concurrent.atomic.AtomicLong;
// 引入 Test：JUnit 测试生命周期与场景标记。
import org.junit.jupiter.api.Test;
// 引入 DataAccessResourceFailureException：DataAccessResourceFailureException 提供的类型或方法支持。
import org.springframework.dao.DataAccessResourceFailureException;
// 验证分页列出当前用户在配置桶中创建的失败商品媒体，仅返回有限文件元数据的正常路径、边界与失败保护。
class OwnedFailedMediaQueryServiceTests {
    // 创建 principal 的模拟依赖，用于限定外部交互和故障。
    final CurrentPrincipalProvider principal=mock(CurrentPrincipalProvider.class);
    // 创建 repo 的模拟依赖，用于限定外部交互和故障。
    final FailedProductMediaRepository repo=mock(FailedProductMediaRepository.class);
    // 建立 props（props）：MinioProperties 数据。
    final MinioProperties props=new MinioProperties(false,null,null,null,"bucket");
    // 建立 service（当前接口依赖的业务服务）：OwnedFailedMediaQueryService 数据。
    final OwnedFailedMediaQueryService service=new OwnedFailedMediaQueryService(principal,repo,props);
    // 重新读取当前登录用户及数据库有效权限。
    void actor(){
        // 模拟 读取当前线程中的登录身份，可缺失时由调用方拒绝继续；本场景返回 Optional.of(new CurrentPrincipal(7,Set.of("PLATFORM_ADMIN"),Set.of("catalog:manage")))。
        when(principal.current()).thenReturn(Optional.of(new CurrentPrincipal(7,Set.of("PLATFORM_ADMIN"),Set.of("catalog:manage"))));
        // 模拟 从当前有效用户、角色和权限关联检查商品管理授权；本场景返回 成立。
        when(repo.canManageCatalog(7)).thenReturn(true);
    }
    // 辅助断言指定业务错误并检查调用范围。
    void error(Runnable action,ErrorCode code){
        // 执行应失败的业务动作，断言其异常类型和稳定错误分类。
        assertThatThrownBy(action::run).isInstanceOf(ApiException.class).satisfies(e->assertThat(((ApiException)e).errorCode()).isEqualTo(code));
    }
    // 验证失败媒体列表缺少登录身份时必须拒绝。
    @Test void authenticationIsRequired(){
        // 模拟 读取当前线程中的登录身份，可缺失时由调用方拒绝继续；本场景返回 Optional.empty()。
        when(principal.current()).thenReturn(Optional.empty());
        // 按已校验的范围和分页边界返回业务列表。
        error(()->service.list(1,10),ErrorCode.UNAUTHORIZED);
        // 确认被保护的依赖没有额外调用，失败路径不得产生后续副作用。
        verifyNoInteractions(repo);
    }
    // 验证数据库中的当前权限优先于缓存身份声明。
    @Test void currentDatabaseGrantOverridesCachedClaim(){
        // 重新读取当前登录用户及数据库有效权限。
        actor();
        // 模拟 从当前有效用户、角色和权限关联检查商品管理授权；本场景返回 不成立。
        when(repo.canManageCatalog(7)).thenReturn(false);
        // 按已校验的范围和分页边界返回业务列表。
        error(()->service.list(1,10),ErrorCode.ACCESS_DENIED);
        // 确认绝不调用：统计指定创建者与桶中的未删除失败商品媒体。
        verify(repo,never()).countOwnedFailed(anyLong(),anyString());
    }
    // 测试 invalidBoundsDoNotTouchIdentityOrDatabase：非法输入在触及后续业务副作用前被拒绝。
    @Test void invalidBoundsDoNotTouchIdentityOrDatabase(){
        // 逐项处理int 数据，当前项为 q（原始查询参数）。
        for(int[] q:new int[][]{{0,10},{201,10},{1,0},{1,51}})error(()->service.list(q[0],q[1]),ErrorCode.VALIDATION_FAILED);
        // 确认被保护的依赖没有额外调用，失败路径不得产生后续副作用。
        verifyNoInteractions(principal,repo);
    }
    // 验证失败媒体仅返回允许元数据，未知 MIME 统一回退为通用类型。
    @Test void projectionIsMetadataOnlyAndUnknownMimeDoesNotLeak(){
        // 重新读取当前登录用户及数据库有效权限。
        actor();
        // 模拟 统计指定创建者与桶中的未删除失败商品媒体；本场景返回 2L。
        when(repo.countOwnedFailed(7,"bucket")).thenReturn(2L);
        // 模拟 按创建时间和标识倒序分页读取当前所有者失败媒体元数据；本场景返回 固定样本或只读集合。
        when(repo.findOwnedFailed(7,"bucket",1,10)).thenReturn(List.of(new FailedProductMediaRepository.FailedSummary(1,Instant.EPOCH,69,"image/png"),new FailedProductMediaRepository.FailedSummary(2,Instant.EPOCH,10,"synthetic-sensitive-mime")));
        // 计算并保存 page（页码）：按已校验的范围和分页边界返回业务列表。
        var page=service.list(1,10);
        // 检查页码的总量；要求精确等于 2。
        assertThat(page.total()).isEqualTo(2);
        // 检查页码中的本页返回条目；要求精确等于 "1"。
        assertThat(page.items().get(0).fileId()).isEqualTo("1");
        // 检查页码中的本页返回条目；要求精确等于 "FAILED"。
        assertThat(page.items().get(0).status()).isEqualTo("FAILED");
        // 检查页码中的本页返回条目；要求精确等于 "application/octet-stream"。
        assertThat(page.items().get(1).contentType()).isEqualTo("application/octet-stream");
        // 执行应失败的业务动作，断言其异常类型和稳定错误分类。
        assertThatThrownBy(()->page.items().clear()).isInstanceOf(UnsupportedOperationException.class);
    }
    // 测试 maximumBoundedPageIsAllowedWithoutStorage：查询或后台处理数量始终有界。
    @Test void maximumBoundedPageIsAllowedWithoutStorage(){
        // 重新读取当前登录用户及数据库有效权限。
        actor();
        // 模拟 按创建时间和标识倒序分页读取当前所有者失败媒体元数据；本场景返回 固定样本或只读集合。
        when(repo.findOwnedFailed(7,"bucket",200,50)).thenReturn(List.of());
        // 检查按已校验的范围和分页边界返回业务列表，下方断言限定预期状态或数据。
        assertThat(service.list(200,50).items()).isEmpty();
        // 确认发生预期调用：按创建时间和标识倒序分页读取当前所有者失败媒体元数据。
        verify(repo).findOwnedFailed(7,"bucket",200,50);
    }
    // 测试 countFailureCannotBecomeZero：故障保持明确错误与可恢复状态。
    @Test void countFailureCannotBecomeZero(){
        // 重新读取当前登录用户及数据库有效权限。
        actor();
        // 模拟 统计指定创建者与桶中的未删除失败商品媒体；本场景注入依赖失败。
        when(repo.countOwnedFailed(7,"bucket")).thenThrow(new org.springframework.dao.DataAccessResourceFailureException("synthetic"));
        // 执行应失败的业务动作，断言其异常类型和稳定错误分类。
        assertThatThrownBy(()->service.list(1,10)).isInstanceOf(org.springframework.dao.DataAccessResourceFailureException.class);
    }
    // 测试 pageFailureCannotBecomeEmptySuccess：故障保持明确错误与可恢复状态。
    @Test void pageFailureCannotBecomeEmptySuccess(){
        // 重新读取当前登录用户及数据库有效权限。
        actor();
        // 模拟 统计指定创建者与桶中的未删除失败商品媒体；本场景返回 10L。
        when(repo.countOwnedFailed(7,"bucket")).thenReturn(10L);
        // 模拟 按创建时间和标识倒序分页读取当前所有者失败媒体元数据；本场景注入依赖失败。
        when(repo.findOwnedFailed(7,"bucket",1,10)).thenThrow(new org.springframework.dao.DataAccessResourceFailureException("synthetic"));
        // 执行应失败的业务动作，断言其异常类型和稳定错误分类。
        assertThatThrownBy(()->service.list(1,10)).isInstanceOf(org.springframework.dao.DataAccessResourceFailureException.class);
    }
    // 测试 missingBucketScopeIsUnavailable：依赖故障应返回稳定不可用错误且不伪造成功。
    @Test void missingBucketScopeIsUnavailable(){
        // 重新读取当前登录用户及数据库有效权限。
        actor();
        // 建立 missing（missing）：OwnedFailedMediaQueryService 数据。
        var missing=new OwnedFailedMediaQueryService(principal,repo,new MinioProperties(false,null,null,null,null));
        // 按已校验的范围和分页边界返回业务列表。
        error(()->missing.list(1,10),ErrorCode.DEPENDENCY_UNAVAILABLE);
        // 确认绝不调用：统计指定创建者与桶中的未删除失败商品媒体。
        verify(repo,never()).countOwnedFailed(anyLong(),any());
    }
    // 测试 listReadThenCurrentGrantRevocationWithholdsPage：当前权限在处理中撤销时必须阻止结果泄露或成功提交。
    @Test void listReadThenCurrentGrantRevocationWithholdsPage(){
        // 重新读取当前登录用户及数据库有效权限。
        actor();
        // 建立 after（操作后快照）：线程可见的测试状态标记。
        var after=new AtomicBoolean();
        // 模拟 从当前有效用户、角色和权限关联检查商品管理授权；按当前测试回调模拟处理中状态变化。
        when(repo.canManageCatalog(7)).thenAnswer(i->!after.get());
        // 模拟 统计指定创建者与桶中的未删除失败商品媒体；本场景返回 1L。
        when(repo.countOwnedFailed(7,"bucket")).thenReturn(1L);
        // 模拟 按创建时间和标识倒序分页读取当前所有者失败媒体元数据；按当前测试回调模拟处理中状态变化。
        when(repo.findOwnedFailed(7,"bucket",1,10)).thenAnswer(i->{after.set(true);return List.of(new FailedProductMediaRepository.FailedSummary(1,Instant.EPOCH,8,"image/png"));});
        // 按已校验的范围和分页边界返回业务列表。
        error(()->service.list(1,10),ErrorCode.ACCESS_DENIED);
    }
    // 测试 listReadThenIdentityChangeWithholdsPage：身份改变时不得继续原用户操作。
    @Test void listReadThenIdentityChangeWithholdsPage(){
        // 建立 id（记录标识）：AtomicLong 数据。
        var id=new AtomicLong(7);
        // 模拟 读取当前线程中的登录身份，可缺失时由调用方拒绝继续；按当前测试回调模拟处理中状态变化。
        when(principal.current()).thenAnswer(i->Optional.of(new CurrentPrincipal(id.get(),Set.of("PLATFORM_ADMIN"),Set.of("catalog:manage"))));
        // 模拟 从当前有效用户、角色和权限关联检查商品管理授权；本场景返回 成立。
        when(repo.canManageCatalog(anyLong())).thenReturn(true);
        // 模拟 统计指定创建者与桶中的未删除失败商品媒体；本场景返回 0L。
        when(repo.countOwnedFailed(7,"bucket")).thenReturn(0L);
        // 模拟 按创建时间和标识倒序分页读取当前所有者失败媒体元数据；按当前测试回调模拟处理中状态变化。
        when(repo.findOwnedFailed(7,"bucket",1,10)).thenAnswer(i->{id.set(8);return List.of();});
        // 按已校验的范围和分页边界返回业务列表。
        error(()->service.list(1,10),ErrorCode.ACCESS_DENIED);
    }
    // 测试 listReadThenAuthorizationDependencyFailureIsNotEmptySuccess：故障保持明确错误与可恢复状态。
    @Test void listReadThenAuthorizationDependencyFailureIsNotEmptySuccess(){
        // 重新读取当前登录用户及数据库有效权限。
        actor();
        // 模拟 从当前有效用户、角色和权限关联检查商品管理授权；本场景返回 true).thenThrow(new DataAccessResourceFailureException("private SQL detail")（查询详情）。
        when(repo.canManageCatalog(7)).thenReturn(true).thenThrow(new DataAccessResourceFailureException("private SQL detail"));
        // 模拟 统计指定创建者与桶中的未删除失败商品媒体；本场景返回 0L。
        when(repo.countOwnedFailed(7,"bucket")).thenReturn(0L);
        // 模拟 按创建时间和标识倒序分页读取当前所有者失败媒体元数据；本场景返回 固定样本或只读集合。
        when(repo.findOwnedFailed(7,"bucket",1,10)).thenReturn(List.of());
        // 执行应失败的业务动作，断言其异常类型和稳定错误分类。
        assertThatThrownBy(()->service.list(1,10)).isInstanceOf(DataAccessResourceFailureException.class).hasMessageNotContaining("Catalog permission");
    }
}
