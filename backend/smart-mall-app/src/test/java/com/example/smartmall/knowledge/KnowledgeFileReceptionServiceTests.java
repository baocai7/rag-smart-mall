// 知识管理模块：模块边界。
package com.example.smartmall.knowledge;

// 引入 *：AssertJ 结果与异常断言。
import static org.assertj.core.api.Assertions.*;
// 引入 *：Mockito 依赖模拟与交互验证。
import static org.mockito.Mockito.*;
// 引入 *：Mockito 依赖模拟与交互验证。
import static org.mockito.ArgumentMatchers.*;
// 引入 FileObjectStorageService：统一使用配置桶调用对象存储，并把文件元数据状态委托给生命周期服务。
import com.example.smartmall.file.application.FileObjectStorageService;
// 引入 FileRef：FileRef 提供的类型或方法支持。
import com.example.smartmall.file.application.KnowledgeUploadFileService.FileRef;
// 引入 *：知识模块业务服务与内部结果类型。
import com.example.smartmall.knowledge.application.*;
// 引入 *：文件模块共享测试与业务类型。
import com.example.smartmall.shared.error.*;
// 引入 TraceIdGenerator：请求追踪标识读取与生成。
import com.example.smartmall.shared.trace.TraceIdGenerator;
// 引入 Path：本地临时文件、字符编码及字节处理。
import java.nio.file.Path;
// 引入 ByteArrayInputStream：文件内容流式读写与 IO 异常。
import java.io.ByteArrayInputStream;
// 引入 *：JUnit 测试生命周期与场景标记。
import org.junit.jupiter.api.*;
// 引入 MockMultipartFile：MockMultipartFile 提供的类型或方法支持。
import org.springframework.mock.web.MockMultipartFile;
// 引入 MultipartFile：Spring HTTP 路由、参数绑定与上传支持。
import org.springframework.web.multipart.MultipartFile;

// 验证校验知识文件并流式计算摘要，分阶段登记与上传；异常时先核实提交结果再决定是否补偿的正常路径、边界与失败保护。
class KnowledgeFileReceptionServiceTests {
    // 计算并保存 SOURCE（SOURCE）：9810001,FILE=9810002,ACTOR=9810003。
    static final long SOURCE=9810001,FILE=9810002,ACTOR=9810003;
    // 创建 storage 的模拟依赖，用于限定外部交互和故障。
    final FileObjectStorageService storage=mock(FileObjectStorageService.class);
    // 创建 registration 的模拟依赖，用于限定外部交互和故障。
    final KnowledgeUploadRegistrationService registration=mock(KnowledgeUploadRegistrationService.class);
    // 创建 authorization 的模拟依赖，用于限定外部交互和故障。
    final KnowledgeManagementAuthorization authorization=mock(KnowledgeManagementAuthorization.class);
    // 建立 actor（当前操作身份）：Manager 数据。
    final KnowledgeManagementAuthorization.Manager actor=new KnowledgeManagementAuthorization.Manager(ACTOR,"PRODUCT_OPERATOR");
    // 建立 service（当前接口依赖的业务服务）：KnowledgeFileReceptionService 数据。
    final KnowledgeFileReceptionService service=new KnowledgeFileReceptionService(storage,registration,authorization,new TraceIdGenerator());
    // 声明或接收 ticket：上传登记预留凭据。
    KnowledgeUploadRegistrationService.Ticket ticket;
    // 为每个测试建立模拟依赖和有效默认样本。
    @BeforeEach void setup(){
        // 模拟 读取当前登录用户的数据库知识管理角色，拒绝缓存权限冒充有效授权；本场景返回 当前操作身份。
        when(authorization.requireManager()).thenReturn(actor);
        // 模拟 重新确认操作身份与当前有效权限，阻止撤权后返回数据或提交成功；本场景返回 当前操作身份。
        when(authorization.recheck(actor)).thenReturn(actor);
        // 模拟 生成新的文件元数据唯一标识；本场景返回 FILE。
        when(storage.nextId()).thenReturn(FILE);
        // 模拟 读取当前配置的私有存储桶；本场景返回 "synthetic-unit"。
        when(storage.bucket()).thenReturn("synthetic-unit");
        // 模拟 在短事务内预留上传元数据与后续登记凭据。
        when(registration.stage(eq(SOURCE),eq(actor),any(),anyString())).thenAnswer(i -> {
            // 更新 ticket（上传登记预留凭据）为固定知识源版本和上传文件身份的登记凭据。
            ticket=new KnowledgeUploadRegistrationService.Ticket(SOURCE,0,9810004,9810005,"KB-UNIT",i.getArgument(2),i.getArgument(3));
            // 返回上传登记预留凭据。
            return ticket;
        }
        );
        // 模拟 原子登记文件激活、知识版本、索引任务和接收审计；按当前测试回调模拟处理中状态变化。
        when(registration.register(any(),eq(actor))).thenAnswer(i -> result());
        // 模拟 仅把未登记且未被引用的精确上传文件标记失败；本场景返回 成立。
        when(registration.abandon(any())).thenReturn(true);
    }
    // 验证合法 PDF 先预留登记，再写对象，最后原子登记版本和任务。
    @Test void acceptsPdfAndStagesBeforeStorageThenRegisters(){
        // 计算并保存 result（本次处理结果）：接收受支持知识文件，完成登记并返回索引任务回执。
        var result=service.receive(SOURCE,pdf());
        // 检查本次处理结果的文件标识；要求精确等于 FILE。
        assertThat(result.fileId()).isEqualTo(FILE);
        // 检查本次处理结果的业务状态；要求精确等于 "PENDING"。
        assertThat(result.status()).isEqualTo("PENDING");
        // 检查上传登记预留凭据中的文件数据；要求精确等于 ACTOR。
        assertThat(ticket.file().actorId()).isEqualTo(ACTOR);
        // 检查上传登记预留凭据中的文件数据；要求精确等于 "guide.pdf"。
        assertThat(ticket.file().originalName()).isEqualTo("guide.pdf");
        // 计算并保存 order（order）：inOrder(registration,storage)（知识文件登记事务服务、私有对象存储接口）。
        var order=inOrder(registration,storage);
        // 确认按顺序调用：在短事务内预留上传元数据与后续登记凭据。
        order.verify(registration).stage(eq(SOURCE),eq(actor),any(),anyString());
        // 确认按顺序调用：将本地文件上传到指定私有对象位置。
        order.verify(storage).put(anyString(),any(Path.class),eq("application/pdf"));
        // 确认按顺序调用：原子登记文件激活、知识版本、索引任务和接收审计。
        order.verify(registration).register(eq(ticket),eq(actor));
        // 确认绝不调用：核对当前状态后激活目标记录。
        verify(storage,never()).activate(anyLong());
        // 确认绝不调用：删除精确指定的对象或标记文件元数据已删除。
        verify(storage,never()).delete(anyString());
    }
    // 测试 storageFailureRetiresOnlyUnregisteredFileBeforeDeletion：故障保持明确错误与可恢复状态。
    @Test void storageFailureRetiresOnlyUnregisteredFileBeforeDeletion(){
        // 注入当前依赖的失败或回调，覆盖下面的恢复与错误边界。
        doThrow(new IllegalStateException("private storage response")).when(storage).put(anyString(),any(),anyString());
        // 执行本场景业务入口并核对指定错误码，确认失败不会伪装为成功。
        expect(() -> service.receive(SOURCE,pdf()),ErrorCode.DEPENDENCY_UNAVAILABLE);
        // 计算并保存 order（order）：inOrder(registration,storage)（知识文件登记事务服务、私有对象存储接口）。
        var order=inOrder(registration,storage);
        // 确认按顺序调用：仅把未登记且未被引用的精确上传文件标记失败。
        order.verify(registration).abandon(any());
        // 确认按顺序调用：删除精确指定的对象或标记文件元数据已删除。
        order.verify(storage).delete(anyString());
        // 确认绝不调用：原子登记文件激活、知识版本、索引任务和接收审计。
        verify(registration,never()).register(any(),any());
    }
    // 验证不支持的扩展名在创建上传元数据前拒绝。
    @Test void unsupportedExtensionStopsBeforeStaging(){
        // 执行本场景业务入口并核对指定错误码，确认失败不会伪装为成功。
        expect(() -> service.receive(SOURCE,new MockMultipartFile("file","guide.exe","application/octet-stream",new byte[]{1})),ErrorCode.BUSINESS_RULE_VIOLATION);
        // 确认绝不调用：在短事务内预留上传元数据与后续登记凭据。
        verify(registration,never()).stage(anyLong(),any(),any(),anyString());
        // 确认被保护的依赖没有额外调用，失败路径不得产生后续副作用。
        verifyNoInteractions(authorization,storage);
    }
    // 验证知识源预检失败时不调用后续对象存储与登记步骤。
    @Test void missingSourceStopsBeforeReadingFile(){
        // 注入当前依赖的失败或回调，覆盖下面的恢复与错误边界。
        doThrow(new ApiException(ErrorCode.RESOURCE_NOT_FOUND,"Knowledge source was not found.")).when(registration).preflight(SOURCE,actor);
        // 执行本场景业务入口并核对指定错误码，确认失败不会伪装为成功。
        expect(() -> service.receive(SOURCE,pdf()),ErrorCode.RESOURCE_NOT_FOUND);
        // 确认被保护的依赖没有额外调用，失败路径不得产生后续副作用。
        verifyNoInteractions(storage);
    }
    // 验证已接收内容的重复上传在写对象前被拒绝。
    @Test void duplicateContentStopsBeforeStoragePut(){
        // 模拟 在短事务内预留上传元数据与后续登记凭据；本场景注入依赖失败。
        when(registration.stage(eq(SOURCE),eq(actor),any(),anyString())).thenThrow(new ApiException(ErrorCode.STATE_CONFLICT,"Duplicate content."));
        // 执行本场景业务入口并核对指定错误码，确认失败不会伪装为成功。
        expect(() -> service.receive(SOURCE,pdf()),ErrorCode.STATE_CONFLICT);
        // 确认绝不调用：将本地文件上传到指定私有对象位置。
        verify(storage,never()).put(anyString(),any(),anyString());
    }
    // 验证事务提交回执丢失后查明已提交，返回原回执并保留已登记对象。
    @Test void confirmedCommitAfterLostAcknowledgementReturnsOriginalReceiptAndPreservesObject(){
        // 模拟 原子登记文件激活、知识版本、索引任务和接收审计；本场景注入依赖失败。
        when(registration.register(any(),eq(actor))).thenThrow(new org.springframework.transaction.TransactionSystemException("private commit acknowledgement"));
        // 模拟 回查文件、版本、任务及审计是否已经一起提交；按当前测试回调模拟处理中状态变化。
        when(registration.committed(any())).thenAnswer(i -> result());
        // 检查接收受支持知识文件，完成登记并返回索引任务回执；要求精确等于 9810004。
        assertThat(service.receive(SOURCE,pdf()).versionId()).isEqualTo(9810004);
        // 确认绝不调用：仅把未登记且未被引用的精确上传文件标记失败。
        verify(registration,never()).abandon(any());
        // 确认绝不调用：删除精确指定的对象或标记文件元数据已删除。
        verify(storage,never()).delete(anyString());
    }
    // 验证无法查明登记是否已提交时，不能删除可能已被引用的对象。
    @Test void unavailableCommitObservationNeverPermitsDeletion(){
        // 模拟 原子登记文件激活、知识版本、索引任务和接收审计；本场景注入依赖失败。
        when(registration.register(any(),eq(actor))).thenThrow(new org.springframework.transaction.TransactionSystemException("private commit acknowledgement"));
        // 模拟 回查文件、版本、任务及审计是否已经一起提交；本场景注入依赖失败。
        when(registration.committed(any())).thenThrow(new org.springframework.dao.DataAccessResourceFailureException("private SQL"));
        // 执行本场景业务入口并核对指定错误码，确认失败不会伪装为成功。
        expect(() -> service.receive(SOURCE,pdf()),ErrorCode.DEPENDENCY_UNAVAILABLE);
        // 确认绝不调用：仅把未登记且未被引用的精确上传文件标记失败。
        verify(registration,never()).abandon(any());
        // 确认绝不调用：删除精确指定的对象或标记文件元数据已删除。
        verify(storage,never()).delete(anyString());
    }
    // 验证未登记文件失败状态的事务未成功时，不允许继续删除对象。
    @Test void failedAbandonTransactionNeverPermitsDeletion(){
        // 注入当前依赖的失败或回调，覆盖下面的恢复与错误边界。
        doThrow(new IllegalStateException("private storage response")).when(storage).put(anyString(),any(),anyString());
        // 模拟 仅把未登记且未被引用的精确上传文件标记失败；本场景注入依赖失败。
        when(registration.abandon(any())).thenThrow(new org.springframework.transaction.TransactionSystemException("private failure commit"));
        // 执行本场景业务入口并核对指定错误码，确认失败不会伪装为成功。
        expect(() -> service.receive(SOURCE,pdf()),ErrorCode.DEPENDENCY_UNAVAILABLE);
        // 确认绝不调用：删除精确指定的对象或标记文件元数据已删除。
        verify(storage,never()).delete(anyString());
    }
    // 测试 currentPermissionIsRequiredBeforeAnySourceOrStorageWork：当前数据库权限决定是否允许操作。
    @Test void currentPermissionIsRequiredBeforeAnySourceOrStorageWork(){
        // 模拟 读取当前登录用户的数据库知识管理角色，拒绝缓存权限冒充有效授权；本场景注入依赖失败。
        when(authorization.requireManager()).thenThrow(new ApiException(ErrorCode.ACCESS_DENIED,"Denied"));
        // 执行本场景业务入口并核对指定错误码，确认失败不会伪装为成功。
        expect(() -> service.receive(SOURCE,pdf()),ErrorCode.ACCESS_DENIED);
        // 确认被保护的依赖没有额外调用，失败路径不得产生后续副作用。
        verifyNoInteractions(registration,storage);
    }
    // 测试 emptyActualStreamIsRejectedEvenIfDeclaredSizeIsPositive：不满足约束的输入或状态被拒绝。
    @Test void emptyActualStreamIsRejectedEvenIfDeclaredSizeIsPositive()throws Exception {
        // 创建 file 的模拟依赖，用于限定外部交互和故障。
        var file=mock(MultipartFile.class);
        // 模拟 文件数据的 getOriginalFilename 调用；本场景返回 "guide.txt"。
        when(file.getOriginalFilename()).thenReturn("guide.txt");
        // 模拟 文件数据的 getContentType 调用；本场景返回 "text/plain"。
        when(file.getContentType()).thenReturn("text/plain");
        // 模拟 文件数据的 getSize 调用；本场景返回 1L。
        when(file.getSize()).thenReturn(1L);
        // 模拟 文件数据的 isEmpty 调用；本场景返回 不成立。
        when(file.isEmpty()).thenReturn(false);
        // 模拟 文件数据的 getInputStream 调用；本场景返回 ByteArrayInputStream 数据。
        when(file.getInputStream()).thenReturn(new ByteArrayInputStream(new byte[0]));
        // 执行本场景业务入口并核对指定错误码，确认失败不会伪装为成功。
        expect(() -> service.receive(SOURCE,file),ErrorCode.BUSINESS_RULE_VIOLATION);
        // 确认被保护的依赖没有额外调用，失败路径不得产生后续副作用。
        verifyNoInteractions(storage);
    }
    // 测试 controlCharactersInFilenameAreRejectedBeforeStaging：不满足约束的输入或状态被拒绝。
    @Test void controlCharactersInFilenameAreRejectedBeforeStaging(){
        // 执行本场景业务入口并核对指定错误码，确认失败不会伪装为成功。
        expect(() -> service.receive(SOURCE,new MockMultipartFile("file","guide\n.txt","text/plain",new byte[]{1})),ErrorCode.BUSINESS_RULE_VIOLATION);
        // 确认被保护的依赖没有额外调用，失败路径不得产生后续副作用。
        verifyNoInteractions(authorization,storage);
    }
    // 测试 revokedPermissionAfterConfirmedCommitDoesNotDeleteRegisteredObject：当前数据库权限决定是否允许操作。
    @Test void revokedPermissionAfterConfirmedCommitDoesNotDeleteRegisteredObject(){
        // 模拟 原子登记文件激活、知识版本、索引任务和接收审计；本场景注入依赖失败。
        when(registration.register(any(),eq(actor))).thenThrow(new org.springframework.transaction.TransactionSystemException("private commit acknowledgement"));
        // 模拟 回查文件、版本、任务及审计是否已经一起提交；按当前测试回调模拟处理中状态变化。
        when(registration.committed(any())).thenAnswer(i -> result());
        // 模拟 重新确认操作身份与当前有效权限，阻止撤权后返回数据或提交成功；本场景返回 actor).thenThrow(new ApiException(ErrorCode.ACCESS_DENIED,"Denied")（当前操作身份）。
        when(authorization.recheck(actor)).thenReturn(actor).thenThrow(new ApiException(ErrorCode.ACCESS_DENIED,"Denied"));
        // 执行本场景业务入口并核对指定错误码，确认失败不会伪装为成功。
        expect(() -> service.receive(SOURCE,pdf()),ErrorCode.ACCESS_DENIED);
        // 确认绝不调用：仅把未登记且未被引用的精确上传文件标记失败。
        verify(registration,never()).abandon(any());
        // 确认绝不调用：删除精确指定的对象或标记文件元数据已删除。
        verify(storage,never()).delete(anyString());
    }
    // 构造登记凭据对应的稳定接收回执。
    KnowledgeFileReceptionResult result(){
        // 返回文件接收后分配的知识源、内容版本、文件和索引任务回执。
        return new KnowledgeFileReceptionResult(SOURCE,9810004,3,FILE,9810005,"KB-UNIT","PENDING");
    }
    // 构造含 PDF 魔数的上传文件样本。
    MockMultipartFile pdf(){
        // 返回含文件名、MIME 及实际字节的上传样本。
        return new MockMultipartFile("file","guide.pdf","application/pdf","%PDF-1.7\nsynthetic".getBytes(java.nio.charset.StandardCharsets.US_ASCII));
    }
    // 执行传入业务动作并核对期望错误类型或错误码。
    void expect(org.assertj.core.api.ThrowableAssert.ThrowingCallable action,ErrorCode code){
        // 执行应失败的业务动作，断言其异常类型和稳定错误分类。
        assertThatThrownBy(action).isInstanceOf(ApiException.class).satisfies(e -> assertThat(((ApiException)e).errorCode()).isEqualTo(code)).hasMessageNotContaining("private");
    }
}
