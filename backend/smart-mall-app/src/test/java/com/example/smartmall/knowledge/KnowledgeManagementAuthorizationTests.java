// 知识管理模块：模块边界。
package com.example.smartmall.knowledge;

// 引入 *：AssertJ 结果与异常断言。
import static org.assertj.core.api.Assertions.*;
// 引入 *：Mockito 依赖模拟与交互验证。
import static org.mockito.Mockito.*;
// 引入 KnowledgeManagementAuthorization：以当前登录用户和数据库实时有效角色判定知识管理权限，并在操作完成前重新校验同一身份。
import com.example.smartmall.knowledge.application.KnowledgeManagementAuthorization;
// 引入 KnowledgeManagementAccess：KnowledgeManagementAccess的领域数据与业务约束。
import com.example.smartmall.knowledge.domain.KnowledgeManagementAccess;
// 引入 *：文件模块共享测试与业务类型。
import com.example.smartmall.shared.security.*;
// 引入 *：文件模块共享测试与业务类型。
import com.example.smartmall.shared.error.*;
// 引入 *：集合、可选值及数据校验。
import java.util.*;
// 引入 *：JUnit 测试生命周期与场景标记。
import org.junit.jupiter.api.*;

// 验证以当前登录用户和数据库实时有效角色判定知识管理权限，并在操作完成前重新校验同一身份的正常路径、边界与失败保护。
class KnowledgeManagementAuthorizationTests {
    // 创建 access 的模拟依赖，用于限定外部交互和故障。
    final KnowledgeManagementAccess access=mock(KnowledgeManagementAccess.class);
    // 创建 principals 的模拟依赖，用于限定外部交互和故障。
    final CurrentPrincipalProvider principals=mock(CurrentPrincipalProvider.class);
    // 建立 authorization（知识管理实时权限校验服务）：KnowledgeManagementAuthorization 数据。
    final KnowledgeManagementAuthorization authorization=new KnowledgeManagementAuthorization(access,principals);
    // 配置测试登录身份。
    @BeforeEach void principal(){
        // 模拟 读取当前线程中的登录身份，可缺失时由调用方拒绝继续；本场景返回 Optional.of(new CurrentPrincipal(7,Set.of("CACHED_ROLE"),Set.of("knowledge:manage")))。
        when(principals.current()).thenReturn(Optional.of(new CurrentPrincipal(7,Set.of("CACHED_ROLE"),Set.of("knowledge:manage"))));
    }
    // 测试 currentManagerRoleUsesShortReadCommittedReadTransaction：入口使用有界 READ_COMMITTED 短事务。
    @Test void currentManagerRoleUsesShortReadCommittedReadTransaction() throws Exception {
        // 计算并保存 transaction（事务配置）：com.example.smartmall.knowledge.infrastructure.JdbcKnowledgeManagementAccess.class。
        var transaction = com.example.smartmall.knowledge.infrastructure.JdbcKnowledgeManagementAccess.class
                // 通过反射定位业务入口，随后检查独立短事务和隔离级别。
                .getMethod("currentManagerRole", long.class)
                // 为当前构造或调用提供事务配置、反射读取的注解。
                .getAnnotation(org.springframework.transaction.annotation.Transactional.class);
        // 检查事务配置，下方断言限定预期状态或数据。
        assertThat(transaction).isNotNull();
        // 检查transaction.readOnly()（事务配置），下方断言限定预期状态或数据。
        assertThat(transaction.readOnly()).isTrue();
        // 检查transaction.propagation()（事务配置），下方断言限定预期状态或数据。
        assertThat(transaction.propagation())
                // 断言实际值精确等于 org.springframework.transaction.annotation.Propagation.REQUIRES_NEW（事务配置、反射读取的注解）。
                .isEqualTo(org.springframework.transaction.annotation.Propagation.REQUIRES_NEW);
        // 检查transaction.isolation()（事务配置），下方断言限定预期状态或数据。
        assertThat(transaction.isolation())
                // 断言实际值精确等于 org.springframework.transaction.annotation.Isolation.READ_COMMITTED（事务配置、反射读取的注解）。
                .isEqualTo(org.springframework.transaction.annotation.Isolation.READ_COMMITTED);
        // 检查事务配置的执行超时约束；要求精确等于 5。
        assertThat(transaction.timeout()).isEqualTo(5);
    }
    // 验证数据库实时角色优先于登录身份中缓存的角色。
    @Test void currentSqlRoleWinsOverCachedRole(){
        // 模拟 按数据库实时有效用户、角色与权限读取知识管理角色；本场景返回 "CUSTOMER_SERVICE"。
        when(access.currentManagerRole(7)).thenReturn("CUSTOMER_SERVICE");
        // 检查读取当前登录用户的数据库知识管理角色，拒绝缓存权限冒充有效授权；要求精确等于 Manager 数据。
        assertThat(authorization.requireManager()).isEqualTo(new KnowledgeManagementAuthorization.Manager(7,"CUSTOMER_SERVICE"));
    }
    // 验证当前登录身份缺失时返回未认证错误。
    @Test void missingPrincipalIsUnauthorized(){
        // 模拟 读取当前线程中的登录身份，可缺失时由调用方拒绝继续；本场景返回 Optional.empty()。
        when(principals.current()).thenReturn(Optional.empty());
        // 执行本场景业务入口并核对指定错误码，确认失败不会伪装为成功。
        expect(authorization::requireManager,ErrorCode.UNAUTHORIZED);
        // 确认被保护的依赖没有额外调用，失败路径不得产生后续副作用。
        verifyNoInteractions(access);
    }
    // 测试 cachedGrantCannotReplaceCurrentAuthority：当前有效授权必须优先于旧身份快照。
    @Test void cachedGrantCannotReplaceCurrentAuthority(){
        // 执行本场景业务入口并核对指定错误码，确认失败不会伪装为成功。
        expect(authorization::requireManager,ErrorCode.ACCESS_DENIED);
    }
    // 验证操作途中当前身份变化后不能使用早先授权继续完成操作。
    @Test void changedPrincipalCannotCompleteEarlierAdmission(){
        // 模拟 按数据库实时有效用户、角色与权限读取知识管理角色；本场景返回 "PRODUCT_OPERATOR"。
        when(access.currentManagerRole(7)).thenReturn("PRODUCT_OPERATOR");
        // 执行本场景业务入口并核对指定错误码，确认失败不会伪装为成功。
        expect(() -> authorization.recheck(new KnowledgeManagementAuthorization.Manager(8,"PRODUCT_OPERATOR")),ErrorCode.ACCESS_DENIED);
    }
    // 测试 authorizationDependencyFailureIsSanitized：故障保持明确错误与可恢复状态。
    @Test void authorizationDependencyFailureIsSanitized(){
        // 模拟 按数据库实时有效用户、角色与权限读取知识管理角色；本场景注入依赖失败。
        when(access.currentManagerRole(7)).thenThrow(new org.springframework.dao.DataAccessResourceFailureException("private SQL"));
        // 执行本场景业务入口并核对指定错误码，确认失败不会伪装为成功。
        expect(authorization::requireManager,ErrorCode.DEPENDENCY_UNAVAILABLE);
    }
    // 执行传入业务动作并核对期望错误类型或错误码。
    void expect(org.assertj.core.api.ThrowableAssert.ThrowingCallable action,ErrorCode code){
        // 执行应失败的业务动作，断言其异常类型和稳定错误分类。
        assertThatThrownBy(action).isInstanceOf(ApiException.class).satisfies(e -> assertThat(((ApiException)e).errorCode()).isEqualTo(code)).hasMessageNotContaining("private SQL");
    }
}
