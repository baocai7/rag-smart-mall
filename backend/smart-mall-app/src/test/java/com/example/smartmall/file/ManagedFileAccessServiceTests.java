// 文件管理模块：模块边界。
package com.example.smartmall.file;

// 引入 assertThat：AssertJ 结果与异常断言。
import static org.assertj.core.api.Assertions.assertThat;
// 引入 assertThatThrownBy：AssertJ 结果与异常断言。
import static org.assertj.core.api.Assertions.assertThatThrownBy;
// 引入 any：Mockito 依赖模拟与交互验证。
import static org.mockito.ArgumentMatchers.any;
// 引入 anyLong：Mockito 依赖模拟与交互验证。
import static org.mockito.ArgumentMatchers.anyLong;
// 引入 anyString：Mockito 依赖模拟与交互验证。
import static org.mockito.ArgumentMatchers.anyString;
// 引入 mock：Mockito 依赖模拟与交互验证。
import static org.mockito.Mockito.mock;
// 引入 never：Mockito 依赖模拟与交互验证。
import static org.mockito.Mockito.never;
// 引入 verify：Mockito 依赖模拟与交互验证。
import static org.mockito.Mockito.verify;
// 引入 when：Mockito 依赖模拟与交互验证。
import static org.mockito.Mockito.when;

// 引入 ManagedFileAccessService：查询管理员可访问的商品媒体，并在返回五分钟签名地址前复核数据库商品管理权限。
import com.example.smartmall.file.application.ManagedFileAccessService;
// 引入 FailedProductMediaRepository：失败商品媒体的所有权、引用及状态检查端口。
import com.example.smartmall.file.domain.FailedProductMediaRepository;
// 引入 FileObjectRepository：按前后台业务可见性读取商品媒体位置的端口。
import com.example.smartmall.file.domain.FileObjectRepository;
// 引入 ObjectUrlSigner：为私有对象生成限时访问地址的端口。
import com.example.smartmall.file.domain.ObjectUrlSigner;
// 引入 PublicFileObject：符合业务访问条件的文件存储桶与对象路径。
import com.example.smartmall.file.domain.PublicFileObject;
// 引入 ApiException：统一业务错误与对外错误码。
import com.example.smartmall.shared.error.ApiException;
// 引入 ErrorCode：统一业务错误与对外错误码。
import com.example.smartmall.shared.error.ErrorCode;
// 引入 CurrentPrincipal：当前用户身份与权限边界。
import com.example.smartmall.shared.security.CurrentPrincipal;
// 引入 CurrentPrincipalProvider：当前用户身份与权限边界。
import com.example.smartmall.shared.security.CurrentPrincipalProvider;
// 引入 URI：URI 提供的类型或方法支持。
import java.net.URI;
// 引入 Duration：UTC 时间、时长和租约截止时间计算。
import java.time.Duration;
// 引入 Optional：集合、可选值及数据校验。
import java.util.Optional;
// 引入 Set：集合、可选值及数据校验。
import java.util.Set;
// 引入 AtomicBoolean：线程调度、心跳与并发控制。
import java.util.concurrent.atomic.AtomicBoolean;
// 引入 BeforeEach：JUnit 测试生命周期与场景标记。
import org.junit.jupiter.api.BeforeEach;
// 引入 Test：JUnit 测试生命周期与场景标记。
import org.junit.jupiter.api.Test;
// 引入 DataAccessResourceFailureException：DataAccessResourceFailureException 提供的类型或方法支持。
import org.springframework.dao.DataAccessResourceFailureException;

// 验证查询管理员可访问的商品媒体，并在返回五分钟签名地址前复核数据库商品管理权限的正常路径、边界与失败保护。
class ManagedFileAccessServiceTests {
    // 创建 repository 的模拟依赖，用于限定外部交互和故障。
    final FileObjectRepository repository = mock(FileObjectRepository.class);
    // 创建 urlSigner 的模拟依赖，用于限定外部交互和故障。
    final ObjectUrlSigner urlSigner = mock(ObjectUrlSigner.class);
    // 创建 catalogAuthority 的模拟依赖，用于限定外部交互和故障。
    final FailedProductMediaRepository catalogAuthority = mock(FailedProductMediaRepository.class);
    // 创建 principals 的模拟依赖，用于限定外部交互和故障。
    final CurrentPrincipalProvider principals = mock(CurrentPrincipalProvider.class);
    // 建立 service（当前接口依赖的业务服务）：ManagedFileAccessService 数据。
    final ManagedFileAccessService service = new ManagedFileAccessService(
            // 声明或接收 urlSigner：临时下载地址签名器；principals：当前登录身份提供器。
            repository, urlSigner, catalogAuthority, principals);
    // 建立 file（文件数据）：符合业务访问条件的文件存储桶与对象路径。
    final PublicFileObject file = new PublicFileObject(99, "media-test", "products/cover.png");
    // 计算并保存 signed（signed）：校验基础字段和当前权限后创建知识源并写审计。
    final URI signed = URI.create("http://127.0.0.1:9000/media-test/products/cover.png?sig=test");

    // 为每个测试建立模拟依赖和有效默认样本。
    @BeforeEach void setup() {
        // 模拟 读取当前线程中的登录身份，可缺失时由调用方拒绝继续；本场景返回 Optional.of(new CurrentPrincipal(7, Set.of(), Set.of()))。
        when(principals.current()).thenReturn(Optional.of(new CurrentPrincipal(7, Set.of(), Set.of())));
        // 模拟 从当前有效用户、角色和权限关联检查商品管理授权；本场景返回 成立。
        when(catalogAuthority.canManageCatalog(7)).thenReturn(true);
        // 模拟 读取被未删除商品引用且可供后台管理的有效媒体；本场景返回 Optional.of(file)（文件数据）。
        when(repository.findManagedProductMedia(99)).thenReturn(Optional.of(file));
        // 模拟 按给定有效期生成私有对象 GET 签名地址；本场景返回 signed。
        when(urlSigner.signGet(anyString(), anyString(), any(Duration.class))).thenReturn(signed);
    }

    // 测试 createProductMediaUrlUsesShortReadCommittedReadTransaction：入口使用有界 READ_COMMITTED 短事务。
    @Test void createProductMediaUrlUsesShortReadCommittedReadTransaction() throws Exception {
        // 计算并保存 transaction（事务配置）：通过反射读取指定业务入口，以核对事务边界注解。
        var transaction = ManagedFileAccessService.class.getMethod("createProductMediaUrl", long.class)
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

    // 测试 missingFileThenCurrentGrantRevocationIsDeniedNotFound：当前权限在处理中撤销时必须阻止结果泄露或成功提交。
    @Test void missingFileThenCurrentGrantRevocationIsDeniedNotFound() {
        // 建立 after（操作后快照）：线程可见的测试状态标记。
        var after = new AtomicBoolean();
        // 模拟 从当前有效用户、角色和权限关联检查商品管理授权；按当前测试回调模拟处理中状态变化。
        when(catalogAuthority.canManageCatalog(7)).thenAnswer(i -> !after.get());
        // 模拟 读取被未删除商品引用且可供后台管理的有效媒体。
        when(repository.findManagedProductMedia(99)).thenAnswer(i -> {
            // 使用 操作后快照 的 set 处理当前参数，结果用于本段业务约束校验。
            after.set(true);
            // 返回Optional.empty()。
            return Optional.empty();
        }
        );
        // 执行本场景业务入口并核对指定错误码，确认失败不会伪装为成功。
        expect(() -> service.createProductMediaUrl(99), ErrorCode.ACCESS_DENIED);
        // 确认绝不调用：按给定有效期生成私有对象 GET 签名地址。
        verify(urlSigner, never()).signGet(anyString(), anyString(), any(Duration.class));
    }

    // 测试 contentThenCurrentGrantRevocationWithholdsTheUrl：当前权限在处理中撤销时必须阻止结果泄露或成功提交。
    @Test void contentThenCurrentGrantRevocationWithholdsTheUrl() {
        // 建立 after（操作后快照）：线程可见的测试状态标记。
        var after = new AtomicBoolean();
        // 模拟 从当前有效用户、角色和权限关联检查商品管理授权；按当前测试回调模拟处理中状态变化。
        when(catalogAuthority.canManageCatalog(7)).thenAnswer(i -> !after.get());
        // 模拟 读取被未删除商品引用且可供后台管理的有效媒体。
        when(repository.findManagedProductMedia(99)).thenAnswer(i -> {
            // 使用 操作后快照 的 set 处理当前参数，结果用于本段业务约束校验。
            after.set(true);
            // 返回Optional.of(file)（文件数据）。
            return Optional.of(file);
        }
        );
        // 执行本场景业务入口并核对指定错误码，确认失败不会伪装为成功。
        expect(() -> service.createProductMediaUrl(99), ErrorCode.ACCESS_DENIED);
        // 确认绝不调用：按给定有效期生成私有对象 GET 签名地址。
        verify(urlSigner, never()).signGet(anyString(), anyString(), any(Duration.class));
    }

    // 验证缺少登录用户时在查找媒体前返回未认证错误。
    @Test void missingPrincipalIsUnauthorizedBeforeFind() {
        // 模拟 读取当前线程中的登录身份，可缺失时由调用方拒绝继续；本场景返回 Optional.empty()。
        when(principals.current()).thenReturn(Optional.empty());
        // 执行本场景业务入口并核对指定错误码，确认失败不会伪装为成功。
        expect(() -> service.createProductMediaUrl(99), ErrorCode.UNAUTHORIZED);
        // 确认绝不调用：读取被未删除商品引用且可供后台管理的有效媒体。
        verify(repository, never()).findManagedProductMedia(anyLong());
        // 确认绝不调用：从当前有效用户、角色和权限关联检查商品管理授权。
        verify(catalogAuthority, never()).canManageCatalog(anyLong());
    }

    // 验证当前授权不足时不查找媒体元数据。
    @Test void missingGrantIsDeniedBeforeFind() {
        // 模拟 从当前有效用户、角色和权限关联检查商品管理授权；本场景返回 不成立。
        when(catalogAuthority.canManageCatalog(7)).thenReturn(false);
        // 执行本场景业务入口并核对指定错误码，确认失败不会伪装为成功。
        expect(() -> service.createProductMediaUrl(99), ErrorCode.ACCESS_DENIED);
        // 确认绝不调用：读取被未删除商品引用且可供后台管理的有效媒体。
        verify(repository, never()).findManagedProductMedia(anyLong());
    }

    // 测试 contentAuthorizationDatabaseFailureIsSanitized：故障保持明确错误与可恢复状态。
    @Test void contentAuthorizationDatabaseFailureIsSanitized() {
        // 模拟 从当前有效用户、角色和权限关联检查商品管理授权；本场景注入依赖失败。
        when(catalogAuthority.canManageCatalog(7)).thenThrow(new DataAccessResourceFailureException("private SQL"));
        // 执行应失败的业务动作，断言其异常类型和稳定错误分类。
        assertThatThrownBy(() -> service.createProductMediaUrl(99)).isInstanceOf(ApiException.class)
                // 断言对外错误消息不包含本场景注入的内部敏感诊断。
                .hasMessageNotContaining("private SQL")
                // 对返回对象执行更细的业务断言 e -> assertThat(((ApiException) e).errorCode()).isEqualTo(ErrorCode.DEPENDENCY_UNAVAILABLE（稳定业务错误码）。
                .satisfies(e -> assertThat(((ApiException) e).errorCode()).isEqualTo(ErrorCode.DEPENDENCY_UNAVAILABLE));
        // 确认绝不调用：读取被未删除商品引用且可供后台管理的有效媒体。
        verify(repository, never()).findManagedProductMedia(anyLong());
    }

    // 测试 findDatabaseFailureIsSanitized：故障保持明确错误与可恢复状态。
    @Test void findDatabaseFailureIsSanitized() {
        // 模拟 读取被未删除商品引用且可供后台管理的有效媒体；本场景注入依赖失败。
        when(repository.findManagedProductMedia(99)).thenThrow(new DataAccessResourceFailureException("private SQL"));
        // 执行应失败的业务动作，断言其异常类型和稳定错误分类。
        assertThatThrownBy(() -> service.createProductMediaUrl(99)).isInstanceOf(ApiException.class)
                // 断言对外错误消息不包含本场景注入的内部敏感诊断。
                .hasMessageNotContaining("private SQL")
                // 对返回对象执行更细的业务断言 e -> assertThat(((ApiException) e).errorCode()).isEqualTo(ErrorCode.DEPENDENCY_UNAVAILABLE（稳定业务错误码）。
                .satisfies(e -> assertThat(((ApiException) e).errorCode()).isEqualTo(ErrorCode.DEPENDENCY_UNAVAILABLE));
        // 确认绝不调用：按给定有效期生成私有对象 GET 签名地址。
        verify(urlSigner, never()).signGet(anyString(), anyString(), any(Duration.class));
    }

    // 测试 identityChangeOnRecheckIsDenied：身份改变时不得继续原用户操作。
    @Test void identityChangeOnRecheckIsDenied() {
        // 模拟 读取被未删除商品引用且可供后台管理的有效媒体。
        when(repository.findManagedProductMedia(99)).thenAnswer(i -> {
            // 模拟 读取当前线程中的登录身份，可缺失时由调用方拒绝继续；本场景返回 Optional.of(new CurrentPrincipal(8, Set.of(), Set.of()))。
            when(principals.current()).thenReturn(Optional.of(new CurrentPrincipal(8, Set.of(), Set.of())));
            // 模拟 从当前有效用户、角色和权限关联检查商品管理授权；本场景返回 成立。
            when(catalogAuthority.canManageCatalog(8)).thenReturn(true);
            // 返回Optional.of(file)（文件数据）。
            return Optional.of(file);
        }
        );
        // 执行本场景业务入口并核对指定错误码，确认失败不会伪装为成功。
        expect(() -> service.createProductMediaUrl(99), ErrorCode.ACCESS_DENIED);
        // 确认绝不调用：按给定有效期生成私有对象 GET 签名地址。
        verify(urlSigner, never()).signGet(anyString(), anyString(), any(Duration.class));
    }

    // 执行传入业务动作并核对期望错误类型或错误码。
    void expect(org.assertj.core.api.ThrowableAssert.ThrowingCallable action, ErrorCode code) {
        // 执行应失败的业务动作，断言其异常类型和稳定错误分类。
        assertThatThrownBy(action).isInstanceOf(ApiException.class)
                // 对返回对象执行更细的业务断言 e -> assertThat(((ApiException) e).errorCode()).isEqualTo(code（稳定业务错误码、业务编码或错误码）。
                .satisfies(e -> assertThat(((ApiException) e).errorCode()).isEqualTo(code));
    }
}
