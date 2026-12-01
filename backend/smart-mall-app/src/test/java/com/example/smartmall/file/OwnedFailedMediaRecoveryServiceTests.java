// 文件管理模块：模块边界。
package com.example.smartmall.file;
// 引入 *：AssertJ 结果与异常断言。
import static org.assertj.core.api.Assertions.*;
// 引入 *：Mockito 依赖模拟与交互验证。
import static org.mockito.Mockito.*;
// 引入 *：文件模块业务服务与内部结果类型。
import com.example.smartmall.file.application.*;
// 引入 FailedProductMediaRepository：失败商品媒体的所有权、引用及状态检查端口。
import com.example.smartmall.file.domain.FailedProductMediaRepository;
// 引入 MinioProperties：绑定对象存储配置，给连接、写入和读取设置有限超时，并在启用时检查必需字段。
import com.example.smartmall.file.infrastructure.storage.MinioProperties;
// 引入 *：文件模块共享测试与业务类型。
import com.example.smartmall.shared.error.*;
// 引入 *：文件模块共享测试与业务类型。
import com.example.smartmall.shared.security.*;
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
// 引入 Isolation：Spring 事务边界与隔离控制。
import org.springframework.transaction.annotation.Isolation;
// 引入 Propagation：Spring 事务边界与隔离控制。
import org.springframework.transaction.annotation.Propagation;
// 引入 Transactional：Spring 事务边界与隔离控制。
import org.springframework.transaction.annotation.Transactional;
// 验证从登录身份和数据库对象路径限定恢复范围，要求显式确认并在处理后复核权限的正常路径、边界与失败保护。
class OwnedFailedMediaRecoveryServiceTests {
    // 创建 principal 的模拟依赖，用于限定外部交互和故障。
    final CurrentPrincipalProvider principal=mock(CurrentPrincipalProvider.class);
    // 创建 repo 的模拟依赖，用于限定外部交互和故障。
    final FailedProductMediaRepository repo=mock(FailedProductMediaRepository.class);
    // 创建 core 的模拟依赖，用于限定外部交互和故障。
    final FailedProductMediaRecoveryService core=mock(FailedProductMediaRecoveryService.class);
    // 建立 service（当前接口依赖的业务服务）：OwnedFailedMediaRecoveryService 数据。
    final OwnedFailedMediaRecoveryService service=new OwnedFailedMediaRecoveryService(principal,repo,core,new MinioProperties(true,"http://localhost","synthetic","synthetic","bucket"));
    // 重新读取当前登录用户及数据库有效权限。
    void actor(){
        // 模拟 读取当前线程中的登录身份，可缺失时由调用方拒绝继续；本场景返回 Optional.of(new CurrentPrincipal(7,Set.of("PLATFORM_ADMIN"),Set.of("catalog:manage")))。
        when(principal.current()).thenReturn(Optional.of(new CurrentPrincipal(7,Set.of("PLATFORM_ADMIN"),Set.of("catalog:manage"))));
    }
    // 辅助断言指定业务错误并检查调用范围。
    void error(Runnable action,ErrorCode code){
        // 执行应失败的业务动作，断言其异常类型和稳定错误分类。
        assertThatThrownBy(action::run).isInstanceOf(ApiException.class).satisfies(e->assertThat(((ApiException)e).errorCode()).isEqualTo(code));
    }
    // 测试 recoverUsesShortReadCommittedWriteTransaction：入口使用有界 READ_COMMITTED 短事务。
    @Test void recoverUsesShortReadCommittedWriteTransaction() throws Exception {
        // 计算并保存 transaction（事务配置）：通过反射读取指定业务入口，以核对事务边界注解。
        var transaction = OwnedFailedMediaRecoveryService.class.getMethod("recover", long.class, boolean.class)
                // 补充当前映射的固定值或格式文本，保持接口及存储约定一致。
                .getAnnotation(Transactional.class);
        // 检查事务配置，下方断言限定预期状态或数据。
        assertThat(transaction).isNotNull();
        // 检查transaction.readOnly()（事务配置），下方断言限定预期状态或数据。
        assertThat(transaction.readOnly()).isFalse();
        // 检查transaction.propagation()（事务配置）；要求精确等于 Propagation.REQUIRES_NEW。
        assertThat(transaction.propagation()).isEqualTo(Propagation.REQUIRES_NEW);
        // 检查transaction.isolation()（事务配置）；要求精确等于 Isolation.READ_COMMITTED。
        assertThat(transaction.isolation()).isEqualTo(Isolation.READ_COMMITTED);
        // 检查事务配置的执行超时约束；要求精确等于 10。
        assertThat(transaction.timeout()).isEqualTo(10);
    }
    // 验证当前登录身份缺失时返回未认证错误。
    @Test void missingPrincipalIsUnauthorized(){
        // 模拟 读取当前线程中的登录身份，可缺失时由调用方拒绝继续；本场景返回 Optional.empty()。
        when(principal.current()).thenReturn(Optional.empty());
        // 核对当前所有者、显式确认及失败文件状态后恢复清理。
        error(()->service.recover(1,true),ErrorCode.UNAUTHORIZED);
        // 确认被保护的依赖没有额外调用，失败路径不得产生后续副作用。
        verifyNoInteractions(repo,core);
    }
    // 测试 forgedPermissionsCannotReplaceFreshDatabaseGrant：当前数据库权限决定是否允许操作。
    @Test void forgedPermissionsCannotReplaceFreshDatabaseGrant(){
        // 重新读取当前登录用户及数据库有效权限。
        actor();
        // 模拟 从当前有效用户、角色和权限关联检查商品管理授权；本场景返回 不成立。
        when(repo.canManageCatalog(7)).thenReturn(false);
        // 核对当前所有者、显式确认及失败文件状态后恢复清理。
        error(()->service.recover(1,true),ErrorCode.ACCESS_DENIED);
        // 确认被保护的依赖没有额外调用，失败路径不得产生后续副作用。
        verifyNoInteractions(core);
    }
    // 验证没有用户显式确认时不得查询或执行恢复。
    @Test void explicitConfirmationIsRequiredBeforeLookup(){
        // 核对当前所有者、显式确认及失败文件状态后恢复清理。
        error(()->service.recover(1,false),ErrorCode.VALIDATION_FAILED);
        // 核对当前所有者、显式确认及失败文件状态后恢复清理。
        error(()->service.recover(0,true),ErrorCode.VALIDATION_FAILED);
        // 确认被保护的依赖没有额外调用，失败路径不得产生后续副作用。
        verifyNoInteractions(principal,repo,core);
    }
    // 验证其他创建者的失败媒体在当前用户范围中表现为不存在。
    @Test void anotherCreatorIsHidden(){
        // 重新读取当前登录用户及数据库有效权限。
        actor();
        // 模拟 从当前有效用户、角色和权限关联检查商品管理授权；本场景返回 成立。
        when(repo.canManageCatalog(7)).thenReturn(true);
        // 模拟 只返回指定创建者在配置桶内的商品媒体对象路径；本场景返回 Optional.empty()。
        when(repo.findOwnedKey(1,7,"bucket")).thenReturn(Optional.empty());
        // 核对当前所有者、显式确认及失败文件状态后恢复清理。
        error(()->service.recover(1,true),ErrorCode.RESOURCE_NOT_FOUND);
        // 确认被保护的依赖没有额外调用，失败路径不得产生后续副作用。
        verifyNoInteractions(core);
    }
    // 测试 missingFileThenCurrentGrantRevocationIsDeniedNotFound：当前权限在处理中撤销时必须阻止结果泄露或成功提交。
    @Test void missingFileThenCurrentGrantRevocationIsDeniedNotFound(){
        // 重新读取当前登录用户及数据库有效权限。
        actor();
        // 建立 after（操作后快照）：线程可见的测试状态标记。
        var after=new AtomicBoolean();
        // 模拟 从当前有效用户、角色和权限关联检查商品管理授权；按当前测试回调模拟处理中状态变化。
        when(repo.canManageCatalog(7)).thenAnswer(i->!after.get());
        // 模拟 只返回指定创建者在配置桶内的商品媒体对象路径；按当前测试回调模拟处理中状态变化。
        when(repo.findOwnedKey(1,7,"bucket")).thenAnswer(i->{after.set(true);return Optional.empty();});
        // 核对当前所有者、显式确认及失败文件状态后恢复清理。
        error(()->service.recover(1,true),ErrorCode.ACCESS_DENIED);
        // 确认被保护的依赖没有额外调用，失败路径不得产生后续副作用。
        verifyNoInteractions(core);
    }
    // 测试 missingFileThenIdentityChangeIsDeniedNotFound：身份改变时不得继续原用户操作。
    @Test void missingFileThenIdentityChangeIsDeniedNotFound(){
        // 建立 id（记录标识）：AtomicLong 数据。
        var id=new AtomicLong(7);
        // 模拟 读取当前线程中的登录身份，可缺失时由调用方拒绝继续；按当前测试回调模拟处理中状态变化。
        when(principal.current()).thenAnswer(i->Optional.of(new CurrentPrincipal(id.get(),Set.of("PLATFORM_ADMIN"),Set.of("catalog:manage"))));
        // 模拟 从当前有效用户、角色和权限关联检查商品管理授权；本场景返回 成立。
        when(repo.canManageCatalog(anyLong())).thenReturn(true);
        // 模拟 只返回指定创建者在配置桶内的商品媒体对象路径；按当前测试回调模拟处理中状态变化。
        when(repo.findOwnedKey(1,7,"bucket")).thenAnswer(i->{id.set(8);return Optional.empty();});
        // 核对当前所有者、显式确认及失败文件状态后恢复清理。
        error(()->service.recover(1,true),ErrorCode.ACCESS_DENIED);
        // 确认被保护的依赖没有额外调用，失败路径不得产生后续副作用。
        verifyNoInteractions(core);
    }
    // 验证恢复范围始终由当前用户和数据库存储路径确定。
    @Test void scopeAlwaysComesFromPrincipalAndStoredKey(){
        // 重新读取当前登录用户及数据库有效权限。
        actor();
        // 模拟 从当前有效用户、角色和权限关联检查商品管理授权；本场景返回 成立。
        when(repo.canManageCatalog(7)).thenReturn(true);
        // 模拟 只返回指定创建者在配置桶内的商品媒体对象路径；本场景返回 Optional.of("server-key")（桶内对象路径）。
        when(repo.findOwnedKey(1,7,"bucket")).thenReturn(Optional.of("server-key"));
        // 模拟 核对当前所有者、显式确认及失败文件状态后恢复清理；本场景返回 FailedProductMediaRecoveryService.Result.DELETED。
        when(core.recover(1,7,"server-key")).thenReturn(FailedProductMediaRecoveryService.Result.DELETED);
        // 检查核对当前所有者、显式确认及失败文件状态后恢复清理；要求精确等于 FailedProductMediaRecoveryService.Result.DELETED。
        assertThat(service.recover(1,true)).isEqualTo(FailedProductMediaRecoveryService.Result.DELETED);
        // 确认发生预期调用：核对当前所有者、显式确认及失败文件状态后恢复清理。
        verify(core).recover(1,7,"server-key");
    }
    // 测试 coreFailureNeverBecomesSuccess：故障保持明确错误与可恢复状态。
    @Test void coreFailureNeverBecomesSuccess(){
        // 重新读取当前登录用户及数据库有效权限。
        actor();
        // 模拟 从当前有效用户、角色和权限关联检查商品管理授权；本场景返回 成立。
        when(repo.canManageCatalog(7)).thenReturn(true);
        // 模拟 只返回指定创建者在配置桶内的商品媒体对象路径；本场景返回 Optional.of("server-key")（桶内对象路径）。
        when(repo.findOwnedKey(1,7,"bucket")).thenReturn(Optional.of("server-key"));
        // 模拟 核对当前所有者、显式确认及失败文件状态后恢复清理；本场景注入依赖失败。
        when(core.recover(1,7,"server-key")).thenThrow(new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE,"unavailable"));
        // 核对当前所有者、显式确认及失败文件状态后恢复清理。
        error(()->service.recover(1,true),ErrorCode.DEPENDENCY_UNAVAILABLE);
    }
    // 测试 recoverWriteThenCurrentGrantRevocationWithholdsResult：当前权限在处理中撤销时必须阻止结果泄露或成功提交。
    @Test void recoverWriteThenCurrentGrantRevocationWithholdsResult(){
        // 重新读取当前登录用户及数据库有效权限。
        actor();
        // 建立 after（操作后快照）：线程可见的测试状态标记。
        var after=new AtomicBoolean();
        // 模拟 从当前有效用户、角色和权限关联检查商品管理授权；按当前测试回调模拟处理中状态变化。
        when(repo.canManageCatalog(7)).thenAnswer(i->!after.get());
        // 模拟 只返回指定创建者在配置桶内的商品媒体对象路径；本场景返回 Optional.of("server-key")（桶内对象路径）。
        when(repo.findOwnedKey(1,7,"bucket")).thenReturn(Optional.of("server-key"));
        // 模拟 核对当前所有者、显式确认及失败文件状态后恢复清理；按当前测试回调模拟处理中状态变化。
        when(core.recover(1,7,"server-key")).thenAnswer(i->{after.set(true);return FailedProductMediaRecoveryService.Result.DELETED;});
        // 核对当前所有者、显式确认及失败文件状态后恢复清理。
        error(()->service.recover(1,true),ErrorCode.ACCESS_DENIED);
        // 确认发生预期调用：核对当前所有者、显式确认及失败文件状态后恢复清理。
        verify(core).recover(1,7,"server-key");
    }
    // 测试 recoverWriteThenIdentityChangeWithholdsResult：身份改变时不得继续原用户操作。
    @Test void recoverWriteThenIdentityChangeWithholdsResult(){
        // 建立 id（记录标识）：AtomicLong 数据。
        var id=new AtomicLong(7);
        // 模拟 读取当前线程中的登录身份，可缺失时由调用方拒绝继续；按当前测试回调模拟处理中状态变化。
        when(principal.current()).thenAnswer(i->Optional.of(new CurrentPrincipal(id.get(),Set.of("PLATFORM_ADMIN"),Set.of("catalog:manage"))));
        // 模拟 从当前有效用户、角色和权限关联检查商品管理授权；本场景返回 成立。
        when(repo.canManageCatalog(anyLong())).thenReturn(true);
        // 模拟 只返回指定创建者在配置桶内的商品媒体对象路径；本场景返回 Optional.of("server-key")（桶内对象路径）。
        when(repo.findOwnedKey(1,7,"bucket")).thenReturn(Optional.of("server-key"));
        // 模拟 核对当前所有者、显式确认及失败文件状态后恢复清理；按当前测试回调模拟处理中状态变化。
        when(core.recover(1,7,"server-key")).thenAnswer(i->{id.set(8);return FailedProductMediaRecoveryService.Result.DELETED;});
        // 核对当前所有者、显式确认及失败文件状态后恢复清理。
        error(()->service.recover(1,true),ErrorCode.ACCESS_DENIED);
        // 确认发生预期调用：核对当前所有者、显式确认及失败文件状态后恢复清理。
        verify(core).recover(1,7,"server-key");
    }
    // 测试 recoverWriteThenAuthorizationDependencyFailureIsNotSuccess：故障保持明确错误与可恢复状态。
    @Test void recoverWriteThenAuthorizationDependencyFailureIsNotSuccess(){
        // 重新读取当前登录用户及数据库有效权限。
        actor();
        // 模拟 从当前有效用户、角色和权限关联检查商品管理授权；本场景返回 true).thenThrow(new DataAccessResourceFailureException("private SQL detail")（查询详情）。
        when(repo.canManageCatalog(7)).thenReturn(true).thenThrow(new DataAccessResourceFailureException("private SQL detail"));
        // 模拟 只返回指定创建者在配置桶内的商品媒体对象路径；本场景返回 Optional.of("server-key")（桶内对象路径）。
        when(repo.findOwnedKey(1,7,"bucket")).thenReturn(Optional.of("server-key"));
        // 模拟 核对当前所有者、显式确认及失败文件状态后恢复清理；本场景返回 FailedProductMediaRecoveryService.Result.DELETED。
        when(core.recover(1,7,"server-key")).thenReturn(FailedProductMediaRecoveryService.Result.DELETED);
        // 执行应失败的业务动作，断言其异常类型和稳定错误分类。
        assertThatThrownBy(()->service.recover(1,true)).isInstanceOf(DataAccessResourceFailureException.class).hasMessageNotContaining("Catalog permission");
        // 确认发生预期调用：核对当前所有者、显式确认及失败文件状态后恢复清理。
        verify(core).recover(1,7,"server-key");
    }
}
