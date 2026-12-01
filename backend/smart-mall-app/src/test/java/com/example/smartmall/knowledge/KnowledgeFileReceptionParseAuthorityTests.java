// 知识管理模块：模块边界。
package com.example.smartmall.knowledge;

// 引入 assertThat：AssertJ 结果与异常断言。
import static org.assertj.core.api.Assertions.assertThat;
// 引入 assertThatThrownBy：AssertJ 结果与异常断言。
import static org.assertj.core.api.Assertions.assertThatThrownBy;
// 引入 mock：Mockito 依赖模拟与交互验证。
import static org.mockito.Mockito.mock;
// 引入 verifyNoInteractions：Mockito 依赖模拟与交互验证。
import static org.mockito.Mockito.verifyNoInteractions;
// 引入 when：Mockito 依赖模拟与交互验证。
import static org.mockito.Mockito.when;

// 引入 FileObjectStorageService：统一使用配置桶调用对象存储，并把文件元数据状态委托给生命周期服务。
import com.example.smartmall.file.application.FileObjectStorageService;
// 引入 KnowledgeFileReceptionService：校验知识文件并流式计算摘要，分阶段登记与上传；异常时先核实提交结果再决定是否补偿。
import com.example.smartmall.knowledge.application.KnowledgeFileReceptionService;
// 引入 KnowledgeManagementAuthorization：以当前登录用户和数据库实时有效角色判定知识管理权限，并在操作完成前重新校验同一身份。
import com.example.smartmall.knowledge.application.KnowledgeManagementAuthorization;
// 引入 KnowledgeUploadRegistrationService：把文件状态、知识版本、索引任务和接收审计在短事务中一致登记，提供提交结果回查。
import com.example.smartmall.knowledge.application.KnowledgeUploadRegistrationService;
// 引入 ApiException：统一业务错误与对外错误码。
import com.example.smartmall.shared.error.ApiException;
// 引入 ErrorCode：统一业务错误与对外错误码。
import com.example.smartmall.shared.error.ErrorCode;
// 引入 TraceIdGenerator：请求追踪标识读取与生成。
import com.example.smartmall.shared.trace.TraceIdGenerator;
// 引入 Test：JUnit 测试生命周期与场景标记。
import org.junit.jupiter.api.Test;
// 引入 MockMultipartFile：MockMultipartFile 提供的类型或方法支持。
import org.springframework.mock.web.MockMultipartFile;
// 引入 MultipartFile：Spring HTTP 路由、参数绑定与上传支持。
import org.springframework.web.multipart.MultipartFile;

// 验证KnowledgeFileReceptionParseAuthority的正常路径、边界与失败保护。
class KnowledgeFileReceptionParseAuthorityTests {
    // 创建 storage 的模拟依赖，用于限定外部交互和故障。
    final FileObjectStorageService storage = mock(FileObjectStorageService.class);
    // 创建 registration 的模拟依赖，用于限定外部交互和故障。
    final KnowledgeUploadRegistrationService registration = mock(KnowledgeUploadRegistrationService.class);
    // 创建 authorization 的模拟依赖，用于限定外部交互和故障。
    final KnowledgeManagementAuthorization authorization = mock(KnowledgeManagementAuthorization.class);
    // 建立 service（当前接口依赖的业务服务）：KnowledgeFileReceptionService 数据。
    final KnowledgeFileReceptionService service = new KnowledgeFileReceptionService(storage, registration, authorization, new TraceIdGenerator());

    // 测试 invalidSourceIdIsRejectedBeforeAuthorize：非法输入在触及后续业务副作用前被拒绝。
    @Test void invalidSourceIdIsRejectedBeforeAuthorize() {
        // 执行本场景业务入口并核对指定错误码，确认失败不会伪装为成功。
        expect(() -> service.receive(0, pdf()), ErrorCode.VALIDATION_FAILED);
        // 确认被保护的依赖没有额外调用，失败路径不得产生后续副作用。
        verifyNoInteractions(authorization, registration, storage);
    }

    // 测试 unsupportedExtensionIsRejectedBeforeAuthorize：不满足约束的输入或状态被拒绝。
    @Test void unsupportedExtensionIsRejectedBeforeAuthorize() {
        // 执行本场景业务入口并核对指定错误码，确认失败不会伪装为成功。
        expect(() -> service.receive(9810001, new MockMultipartFile("file", "guide.exe", "application/octet-stream", new byte[] {1})),
                // 指定本场景预期的稳定错误分类：输入文件或业务条件违反规则。
                ErrorCode.BUSINESS_RULE_VIOLATION);
        // 确认被保护的依赖没有额外调用，失败路径不得产生后续副作用。
        verifyNoInteractions(authorization, registration, storage);
    }

    // 测试 emptyFileIsRejectedBeforeAuthorize：不满足约束的输入或状态被拒绝。
    @Test void emptyFileIsRejectedBeforeAuthorize() {
        // 执行本场景业务入口并核对指定错误码，确认失败不会伪装为成功。
        expect(() -> service.receive(9810001, new MockMultipartFile("file", "guide.txt", "text/plain", new byte[0])),
                // 指定本场景预期的稳定错误分类：输入文件或业务条件违反规则。
                ErrorCode.BUSINESS_RULE_VIOLATION);
        // 确认被保护的依赖没有额外调用，失败路径不得产生后续副作用。
        verifyNoInteractions(authorization, registration, storage);
    }

    // 测试 mimeMismatchIsRejectedBeforeAuthorize：不满足约束的输入或状态被拒绝。
    @Test void mimeMismatchIsRejectedBeforeAuthorize() {
        // 执行本场景业务入口并核对指定错误码，确认失败不会伪装为成功。
        expect(() -> service.receive(9810001, new MockMultipartFile("file", "guide.pdf", "text/plain", "%PDF-1.7".getBytes())),
                // 指定本场景预期的稳定错误分类：输入文件或业务条件违反规则。
                ErrorCode.BUSINESS_RULE_VIOLATION);
        // 确认被保护的依赖没有额外调用，失败路径不得产生后续副作用。
        verifyNoInteractions(authorization, registration, storage);
    }

    // 测试 controlCharactersAreRejectedBeforeAuthorize：不满足约束的输入或状态被拒绝。
    @Test void controlCharactersAreRejectedBeforeAuthorize() {
        // 执行本场景业务入口并核对指定错误码，确认失败不会伪装为成功。
        expect(() -> service.receive(9810001, new MockMultipartFile("file", "guide\n.txt", "text/plain", new byte[] {1})),
                // 指定本场景预期的稳定错误分类：输入文件或业务条件违反规则。
                ErrorCode.BUSINESS_RULE_VIOLATION);
        // 确认被保护的依赖没有额外调用，失败路径不得产生后续副作用。
        verifyNoInteractions(authorization, registration, storage);
    }

    // 验证文件校验通过但未登录时不查询知识源或预留登记。
    @Test void missingPrincipalAfterValidFileIsUnauthorizedBeforePreflight() {
        // 模拟 读取当前登录用户的数据库知识管理角色，拒绝缓存权限冒充有效授权；本场景注入依赖失败。
        when(authorization.requireManager()).thenThrow(new ApiException(ErrorCode.UNAUTHORIZED, "Authentication is required."));
        // 执行本场景业务入口并核对指定错误码，确认失败不会伪装为成功。
        expect(() -> service.receive(9810001, pdf()), ErrorCode.UNAUTHORIZED);
        // 确认被保护的依赖没有额外调用，失败路径不得产生后续副作用。
        verifyNoInteractions(registration, storage);
    }

    // 验证文件合法但无当前授权时不进入知识源预检。
    @Test void deniedAfterValidFileDoesNotPreflight() {
        // 模拟 读取当前登录用户的数据库知识管理角色，拒绝缓存权限冒充有效授权；本场景注入依赖失败。
        when(authorization.requireManager()).thenThrow(new ApiException(ErrorCode.ACCESS_DENIED, "Denied"));
        // 执行本场景业务入口并核对指定错误码，确认失败不会伪装为成功。
        expect(() -> service.receive(9810001, pdf()), ErrorCode.ACCESS_DENIED);
        // 确认被保护的依赖没有额外调用，失败路径不得产生后续副作用。
        verifyNoInteractions(registration, storage);
    }

    // 构造含 PDF 魔数的上传文件样本。
    MockMultipartFile pdf() {
        // 返回含文件名、MIME 及实际字节的上传样本。
        return new MockMultipartFile("file", "guide.pdf", "application/pdf",
                // 补充当前映射的固定值或格式文本，保持接口及存储约定一致。
                "%PDF-1.7\nsynthetic".getBytes(java.nio.charset.StandardCharsets.US_ASCII));
    }

    // 执行传入业务动作并核对期望错误类型或错误码。
    void expect(org.assertj.core.api.ThrowableAssert.ThrowingCallable action, ErrorCode code) {
        // 执行应失败的业务动作，断言其异常类型和稳定错误分类。
        assertThatThrownBy(action).isInstanceOf(ApiException.class)
                // 对返回对象执行更细的业务断言 e -> assertThat(((ApiException) e).errorCode()).isEqualTo(code（稳定业务错误码、业务编码或错误码）。
                .satisfies(e -> assertThat(((ApiException) e).errorCode()).isEqualTo(code));
    }
}
