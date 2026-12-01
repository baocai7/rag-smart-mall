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
// 引入 eq：Mockito 依赖模拟与交互验证。
import static org.mockito.ArgumentMatchers.eq;
// 引入 doAnswer：Mockito 依赖模拟与交互验证。
import static org.mockito.Mockito.doAnswer;
// 引入 doThrow：Mockito 依赖模拟与交互验证。
import static org.mockito.Mockito.doThrow;
// 引入 mock：Mockito 依赖模拟与交互验证。
import static org.mockito.Mockito.mock;
// 引入 never：Mockito 依赖模拟与交互验证。
import static org.mockito.Mockito.never;
// 引入 verify：Mockito 依赖模拟与交互验证。
import static org.mockito.Mockito.verify;
// 引入 when：Mockito 依赖模拟与交互验证。
import static org.mockito.Mockito.when;

// 引入 FileObjectLifecycleService：用独立事务记录文件 UPLOADING、ACTIVE、FAILED 和 DELETED 状态，外层失败时仍保留真实上传状态。
import com.example.smartmall.file.application.FileObjectLifecycleService;
// 引入 ProductMediaUploadService：校验文件名、大小、扩展名、MIME 和文件魔数，计算摘要后上传私有对象并维护失败补偿状态。
import com.example.smartmall.file.application.ProductMediaUploadService;
// 引入 FailedProductMediaRepository：失败商品媒体的所有权、引用及状态检查端口。
import com.example.smartmall.file.domain.FailedProductMediaRepository;
// 引入 FileObjectIdGenerator：文件元数据唯一标识生成端口。
import com.example.smartmall.file.domain.FileObjectIdGenerator;
// 引入 ObjectStorage：按存储桶和对象路径读写私有文件的端口，读取流由调用者关闭。
import com.example.smartmall.file.domain.ObjectStorage;
// 引入 MinioProperties：绑定对象存储配置，给连接、写入和读取设置有限超时，并在启用时检查必需字段。
import com.example.smartmall.file.infrastructure.storage.MinioProperties;
// 引入 ApiException：统一业务错误与对外错误码。
import com.example.smartmall.shared.error.ApiException;
// 引入 ErrorCode：统一业务错误与对外错误码。
import com.example.smartmall.shared.error.ErrorCode;
// 引入 CurrentPrincipal：当前用户身份与权限边界。
import com.example.smartmall.shared.security.CurrentPrincipal;
// 引入 CurrentPrincipalProvider：当前用户身份与权限边界。
import com.example.smartmall.shared.security.CurrentPrincipalProvider;
// 引入 Path：本地临时文件、字符编码及字节处理。
import java.nio.file.Path;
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
// 引入 MockMultipartFile：MockMultipartFile 提供的类型或方法支持。
import org.springframework.mock.web.MockMultipartFile;

// 验证校验文件名、大小、扩展名、MIME 和文件魔数，计算摘要后上传私有对象并维护失败补偿状态的正常路径、边界与失败保护。
class ProductMediaUploadServiceTests {

    // 计算并保存 FILE_ID（FILE_ID）：9_800_001L。
    private static final long FILE_ID = 9_800_001L;
    // 计算并保存 ACTOR_ID（ACTOR_ID）：9_800_002L。
    private static final long ACTOR_ID = 9_800_002L;

    // 创建 idGenerator 的模拟依赖，用于限定外部交互和故障。
    private final FileObjectIdGenerator idGenerator = mock(FileObjectIdGenerator.class);
    // 创建 lifecycleService 的模拟依赖，用于限定外部交互和故障。
    private final FileObjectLifecycleService lifecycleService = mock(FileObjectLifecycleService.class);
    // 创建 objectStorage 的模拟依赖，用于限定外部交互和故障。
    private final ObjectStorage objectStorage = mock(ObjectStorage.class);
    // 创建 catalogAuthority 的模拟依赖，用于限定外部交互和故障。
    private final FailedProductMediaRepository catalogAuthority = mock(FailedProductMediaRepository.class);
    // 创建 principals 的模拟依赖，用于限定外部交互和故障。
    private final CurrentPrincipalProvider principals = mock(CurrentPrincipalProvider.class);
    // 声明或接收 service：当前接口依赖的业务服务。
    private ProductMediaUploadService service;

    // 每个测试前建立本场景独立初始状态。
    @BeforeEach
    // 为每个测试建立互相隔离的模拟依赖和有效默认样本。
    void setUp() {
        // 模拟 生成新的文件元数据唯一标识；本场景返回 FILE_ID。
        when(idGenerator.nextId()).thenReturn(FILE_ID);
        // 模拟 读取当前线程中的登录身份，可缺失时由调用方拒绝继续；本场景返回 Optional.of(new CurrentPrincipal(ACTOR_ID, Set.of(), Set.of()))。
        when(principals.current()).thenReturn(Optional.of(new CurrentPrincipal(ACTOR_ID, Set.of(), Set.of())));
        // 模拟 从当前有效用户、角色和权限关联检查商品管理授权；本场景返回 成立。
        when(catalogAuthority.canManageCatalog(ACTOR_ID)).thenReturn(true);
        // 更新 service（当前接口依赖的业务服务）为ProductMediaUploadService 数据。
        service = new ProductMediaUploadService(
                // 传入或输出文件标识生成器。
                idGenerator,
                // 传入或输出文件状态迁移服务。
                lifecycleService,
                // 传入或输出私有对象存储接口。
                objectStorage,
                // 提供当前测试或业务映射需要的具体数据样本：MinioProperties 数据。
                new MinioProperties(
                        // 使用本地测试端点、样本访问配置和测试桶，不读取真实存储凭证。
                        true, "http://127.0.0.1:9000", "access", "secret", "media-test"),
                // 传入或输出数据库中的当前商品管理权限。
                catalogAuthority,
                // 传入或输出当前登录身份提供器。
                principals);
    }

    // 标记独立业务场景测试。
    @Test
    // 测试 uploadUsesShortReadCommittedWriteTransaction：入口使用有界 READ_COMMITTED 短事务。
    void uploadUsesShortReadCommittedWriteTransaction() throws Exception {
        // 计算并保存 transaction（事务配置）：ProductMediaUploadService.class。
        var transaction = ProductMediaUploadService.class
                // 通过反射定位业务入口，随后检查独立短事务和隔离级别。
                .getMethod("upload", org.springframework.web.multipart.MultipartFile.class, long.class)
                // 为当前构造或调用提供事务配置、反射读取的注解。
                .getAnnotation(org.springframework.transaction.annotation.Transactional.class);
        // 检查事务配置，下方断言限定预期状态或数据。
        assertThat(transaction).isNotNull();
        // 检查transaction.readOnly()（事务配置），下方断言限定预期状态或数据。
        assertThat(transaction.readOnly()).isFalse();
        // 检查transaction.propagation()（事务配置），下方断言限定预期状态或数据。
        assertThat(transaction.propagation())
                // 断言实际值精确等于 org.springframework.transaction.annotation.Propagation.REQUIRES_NEW（事务配置、反射读取的注解）。
                .isEqualTo(org.springframework.transaction.annotation.Propagation.REQUIRES_NEW);
        // 检查transaction.isolation()（事务配置），下方断言限定预期状态或数据。
        assertThat(transaction.isolation())
                // 断言实际值精确等于 org.springframework.transaction.annotation.Isolation.READ_COMMITTED（事务配置、反射读取的注解）。
                .isEqualTo(org.springframework.transaction.annotation.Isolation.READ_COMMITTED);
        // 检查事务配置的执行超时约束；要求精确等于 10。
        assertThat(transaction.timeout()).isEqualTo(10);
    }

    // 标记独立业务场景测试。
    @Test
    // 测试 storageFailureMarksMetadataFailed：故障保持明确错误与可恢复状态。
    void storageFailureMarksMetadataFailed() {
        // 注入当前依赖的失败或回调，覆盖下面的恢复与错误边界。
        doThrow(new ApiException(
                // 指定本场景预期的稳定错误分类：依赖故障，返回固定消息避免暴露内部细节。
                ErrorCode.DEPENDENCY_UNAVAILABLE, "File storage is temporarily unavailable."))
                // 注入当前依赖的失败或回调，覆盖下面的恢复与错误边界。
                .when(objectStorage)
                // 核对上传调用使用服务端配置桶、生成对象键、临时文件及已验证 MIME。
                .put(eq("media-test"), anyString(), any(Path.class), eq("image/png"));

        // 执行应失败的业务动作，断言其异常类型和稳定错误分类。
        assertThatThrownBy(() -> service.upload(png(), ACTOR_ID))
                // 断言异常或对象类型为 ApiException.class。
                .isInstanceOf(ApiException.class)
                // 对返回对象执行更细的业务断言 exception -> assertThat(((ApiException) exception).errorCode(（本次捕获的异常、稳定业务错误码）。
                .satisfies(exception -> assertThat(((ApiException) exception).errorCode())
                        // 断言实际值精确等于 ErrorCode.DEPENDENCY_UNAVAILABLE。
                        .isEqualTo(ErrorCode.DEPENDENCY_UNAVAILABLE));

        // 确认发生预期调用：先保存 UPLOADING 文件元数据，记录对象身份、摘要及操作用户。
        verify(lifecycleService).createUploading(
                // 使用精确值或类型匹配器限定模拟依赖的文件身份、内容与调用参数。
                eq(FILE_ID), eq("media-test"), anyString(), eq("cover.png"),
                // 使用精确值或类型匹配器限定模拟依赖的文件身份、内容与调用参数。
                eq("image/png"), eq((long) pngBytes().length), any(byte[].class), eq(ACTOR_ID));
        // 确认发生预期调用：在当前状态和租约约束下登记处理失败。
        verify(lifecycleService).fail(FILE_ID);
    }

    // 标记独立业务场景测试。
    @Test
    // 测试 activationFailureDeletesUploadedObjectAndMarksMetadataFailed：故障保持明确错误与可恢复状态。
    void activationFailureDeletesUploadedObjectAndMarksMetadataFailed() {
        // 注入当前依赖的失败或回调，覆盖下面的恢复与错误边界。
        doThrow(new ApiException(ErrorCode.STATE_CONFLICT, "activation failed"))
                // 注入当前依赖的失败或回调，覆盖下面的恢复与错误边界。
                .when(lifecycleService).activate(FILE_ID);

        // 执行应失败的业务动作，断言其异常类型和稳定错误分类。
        assertThatThrownBy(() -> service.upload(png(), ACTOR_ID))
                // 断言异常或对象类型为 ApiException.class。
                .isInstanceOf(ApiException.class)
                // 对返回对象执行更细的业务断言 exception -> assertThat(((ApiException) exception).errorCode(（本次捕获的异常、稳定业务错误码）。
                .satisfies(exception -> assertThat(((ApiException) exception).errorCode())
                        // 断言实际值精确等于 ErrorCode.STATE_CONFLICT。
                        .isEqualTo(ErrorCode.STATE_CONFLICT));

        // 确认发生预期调用：删除精确指定的对象或标记文件元数据已删除。
        verify(objectStorage).delete(eq("media-test"), anyString());
        // 确认发生预期调用：在当前状态和租约约束下登记处理失败。
        verify(lifecycleService).fail(FILE_ID);
    }

    // 标记独立业务场景测试。
    @Test
    // 测试 invalidFilenameIsRejectedBeforeAuthorization：非法输入在触及后续业务副作用前被拒绝。
    void invalidFilenameIsRejectedBeforeAuthorization() {
        // 执行本场景业务入口并核对指定错误码，确认失败不会伪装为成功。
        expect(() -> service.upload(png("../cover.png"), ACTOR_ID), ErrorCode.BUSINESS_RULE_VIOLATION);
        // 确认绝不调用：从当前有效用户、角色和权限关联检查商品管理授权。
        verify(catalogAuthority, never()).canManageCatalog(anyLong());
        // 确认绝不调用：先保存 UPLOADING 文件元数据，记录对象身份、摘要及操作用户。
        verify(lifecycleService, never()).createUploading(
                // 使用精确值或类型匹配器限定模拟依赖的文件身份、内容与调用参数。
                anyLong(), anyString(), anyString(), anyString(), anyString(), anyLong(),
                // 使用精确值或类型匹配器限定模拟依赖的文件身份、内容与调用参数。
                any(byte[].class), anyLong());
    }

    // 标记独立业务场景测试。
    @Test
    // 测试 uploadThenCurrentGrantRevocationWithholdsTheRow：当前权限在处理中撤销时必须阻止结果泄露或成功提交。
    void uploadThenCurrentGrantRevocationWithholdsTheRow() {
        // 建立 after（操作后快照）：线程可见的测试状态标记。
        var after = new AtomicBoolean();
        // 模拟 从当前有效用户、角色和权限关联检查商品管理授权；按当前测试回调模拟处理中状态变化。
        when(catalogAuthority.canManageCatalog(ACTOR_ID)).thenAnswer(i -> !after.get());
        // 注入当前依赖的失败或回调，覆盖下面的恢复与错误边界。
        doAnswer(i -> {
            // 使用 操作后快照 的 set 处理当前参数，结果用于本段业务约束校验。
            after.set(true);
            // 返回空值表示没有可确认的目标或提交结果，调用方必须按缺失分支处理。
            return null;
        }
        // 注入当前依赖的失败或回调，覆盖下面的恢复与错误边界。
        ).when(lifecycleService).createUploading(
                // 使用精确值或类型匹配器限定模拟依赖的文件身份、内容与调用参数。
                eq(FILE_ID), eq("media-test"), anyString(), eq("cover.png"),
                // 使用精确值或类型匹配器限定模拟依赖的文件身份、内容与调用参数。
                eq("image/png"), eq((long) pngBytes().length), any(byte[].class), eq(ACTOR_ID));
        // 执行本场景业务入口并核对指定错误码，确认失败不会伪装为成功。
        expect(() -> service.upload(png(), ACTOR_ID), ErrorCode.ACCESS_DENIED);
        // 确认发生预期调用：在当前状态和租约约束下登记处理失败。
        verify(lifecycleService).fail(FILE_ID);
        // 确认绝不调用：将本地文件上传到指定私有对象位置。
        verify(objectStorage, never()).put(anyString(), anyString(), any(Path.class), anyString());
    }

    // 标记独立业务场景测试。
    @Test
    // 验证缺少当前登录身份时不创建上传元数据。
    void missingPrincipalIsUnauthorizedBeforeCreate() {
        // 模拟 读取当前线程中的登录身份，可缺失时由调用方拒绝继续；本场景返回 Optional.empty()。
        when(principals.current()).thenReturn(Optional.empty());
        // 执行本场景业务入口并核对指定错误码，确认失败不会伪装为成功。
        expect(() -> service.upload(png(), ACTOR_ID), ErrorCode.UNAUTHORIZED);
        // 确认绝不调用：先保存 UPLOADING 文件元数据，记录对象身份、摘要及操作用户。
        verify(lifecycleService, never()).createUploading(
                // 使用精确值或类型匹配器限定模拟依赖的文件身份、内容与调用参数。
                anyLong(), anyString(), anyString(), anyString(), anyString(), anyLong(),
                // 使用精确值或类型匹配器限定模拟依赖的文件身份、内容与调用参数。
                any(byte[].class), anyLong());
        // 确认绝不调用：从当前有效用户、角色和权限关联检查商品管理授权。
        verify(catalogAuthority, never()).canManageCatalog(anyLong());
    }

    // 标记独立业务场景测试。
    @Test
    // 验证缺少数据库当前商品管理授权时不创建上传元数据。
    void missingGrantIsDeniedBeforeCreate() {
        // 模拟 从当前有效用户、角色和权限关联检查商品管理授权；本场景返回 不成立。
        when(catalogAuthority.canManageCatalog(ACTOR_ID)).thenReturn(false);
        // 执行本场景业务入口并核对指定错误码，确认失败不会伪装为成功。
        expect(() -> service.upload(png(), ACTOR_ID), ErrorCode.ACCESS_DENIED);
        // 确认绝不调用：先保存 UPLOADING 文件元数据，记录对象身份、摘要及操作用户。
        verify(lifecycleService, never()).createUploading(
                // 使用精确值或类型匹配器限定模拟依赖的文件身份、内容与调用参数。
                anyLong(), anyString(), anyString(), anyString(), anyString(), anyLong(),
                // 使用精确值或类型匹配器限定模拟依赖的文件身份、内容与调用参数。
                any(byte[].class), anyLong());
    }

    // 标记独立业务场景测试。
    @Test
    // 验证入参用户和当前登录用户不一致时不创建上传元数据。
    void uploadActorMismatchIsDeniedBeforeCreate() {
        // 执行本场景业务入口并核对指定错误码，确认失败不会伪装为成功。
        expect(() -> service.upload(png(), 8), ErrorCode.ACCESS_DENIED);
        // 确认绝不调用：先保存 UPLOADING 文件元数据，记录对象身份、摘要及操作用户。
        verify(lifecycleService, never()).createUploading(
                // 使用精确值或类型匹配器限定模拟依赖的文件身份、内容与调用参数。
                anyLong(), anyString(), anyString(), anyString(), anyString(), anyLong(),
                // 使用精确值或类型匹配器限定模拟依赖的文件身份、内容与调用参数。
                any(byte[].class), anyLong());
    }

    // 标记独立业务场景测试。
    @Test
    // 测试 uploadAuthorizationDatabaseFailureIsSanitized：故障保持明确错误与可恢复状态。
    void uploadAuthorizationDatabaseFailureIsSanitized() {
        // 模拟 从当前有效用户、角色和权限关联检查商品管理授权；本场景注入依赖失败。
        when(catalogAuthority.canManageCatalog(ACTOR_ID)).thenThrow(new DataAccessResourceFailureException("private SQL"));
        // 执行应失败的业务动作，断言其异常类型和稳定错误分类。
        assertThatThrownBy(() -> service.upload(png(), ACTOR_ID)).isInstanceOf(ApiException.class)
                // 断言对外错误消息不包含本场景注入的内部敏感诊断。
                .hasMessageNotContaining("private SQL")
                // 对返回对象执行更细的业务断言 e -> assertThat(((ApiException) e).errorCode()).isEqualTo(ErrorCode.DEPENDENCY_UNAVAILABLE（稳定业务错误码）。
                .satisfies(e -> assertThat(((ApiException) e).errorCode()).isEqualTo(ErrorCode.DEPENDENCY_UNAVAILABLE));
        // 确认绝不调用：先保存 UPLOADING 文件元数据，记录对象身份、摘要及操作用户。
        verify(lifecycleService, never()).createUploading(
                // 使用精确值或类型匹配器限定模拟依赖的文件身份、内容与调用参数。
                anyLong(), anyString(), anyString(), anyString(), anyString(), anyLong(),
                // 使用精确值或类型匹配器限定模拟依赖的文件身份、内容与调用参数。
                any(byte[].class), anyLong());
    }

    // 标记独立业务场景测试。
    @Test
    // 测试 identityChangeOnRecheckIsDenied：身份改变时不得继续原用户操作。
    void identityChangeOnRecheckIsDenied() {
        // 注入当前依赖的失败或回调，覆盖下面的恢复与错误边界。
        doAnswer(i -> {
            // 模拟 读取当前线程中的登录身份，可缺失时由调用方拒绝继续；本场景返回 Optional.of(new CurrentPrincipal(8, Set.of(), Set.of()))。
            when(principals.current()).thenReturn(Optional.of(new CurrentPrincipal(8, Set.of(), Set.of())));
            // 模拟 从当前有效用户、角色和权限关联检查商品管理授权；本场景返回 成立。
            when(catalogAuthority.canManageCatalog(8)).thenReturn(true);
            // 返回空值表示没有可确认的目标或提交结果，调用方必须按缺失分支处理。
            return null;
        }
        // 注入当前依赖的失败或回调，覆盖下面的恢复与错误边界。
        ).when(lifecycleService).createUploading(
                // 使用精确值或类型匹配器限定模拟依赖的文件身份、内容与调用参数。
                eq(FILE_ID), eq("media-test"), anyString(), eq("cover.png"),
                // 使用精确值或类型匹配器限定模拟依赖的文件身份、内容与调用参数。
                eq("image/png"), eq((long) pngBytes().length), any(byte[].class), eq(ACTOR_ID));
        // 执行本场景业务入口并核对指定错误码，确认失败不会伪装为成功。
        expect(() -> service.upload(png(), ACTOR_ID), ErrorCode.ACCESS_DENIED);
        // 确认发生预期调用：在当前状态和租约约束下登记处理失败。
        verify(lifecycleService).fail(FILE_ID);
        // 确认绝不调用：将本地文件上传到指定私有对象位置。
        verify(objectStorage, never()).put(anyString(), anyString(), any(Path.class), anyString());
    }

    // 执行传入业务动作并核对期望错误类型或错误码。
    private void expect(org.assertj.core.api.ThrowableAssert.ThrowingCallable action, ErrorCode code) {
        // 执行应失败的业务动作，断言其异常类型和稳定错误分类。
        assertThatThrownBy(action).isInstanceOf(ApiException.class)
                // 对返回对象执行更细的业务断言 e -> assertThat(((ApiException) e).errorCode()).isEqualTo(code（稳定业务错误码、业务编码或错误码）。
                .satisfies(e -> assertThat(((ApiException) e).errorCode()).isEqualTo(code));
    }

    // 构造带指定文件名和 MIME 的 PNG 上传样本。
    private MockMultipartFile png() {
        // 返回png("cover.png")。
        return png("cover.png");
    }

    // 构造带指定文件名和 MIME 的 PNG 上传样本。
    private MockMultipartFile png(String filename) {
        // 返回含文件名、MIME 及实际字节的上传样本。
        return new MockMultipartFile("file", filename, "image/png", pngBytes());
    }

    // 返回包含合法 PNG 文件头的测试字节样本。
    private byte[] pngBytes() {
        // 返回字节缓冲区。
        return new byte[] {
            // 补充当前映射的固定值或格式文本，保持接口及存储约定一致。
            (byte) 0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a,
            // 声明 0x00，承载当前方法或结果结构的对应业务数据。
            0x00, 0x00, 0x00, 0x0d, 0x49, 0x48, 0x44, 0x52
        }
        ;
    }
}
