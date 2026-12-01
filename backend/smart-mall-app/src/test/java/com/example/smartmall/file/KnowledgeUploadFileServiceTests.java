// 文件管理模块：模块边界。
package com.example.smartmall.file;

// 引入 *：AssertJ 结果与异常断言。
import static org.assertj.core.api.Assertions.*;
// 引入 *：Mockito 依赖模拟与交互验证。
import static org.mockito.Mockito.*;
// 引入 KnowledgeUploadFileService：加入调用方的知识上传事务，只允许匹配且未被引用的上传文件改变状态。
import com.example.smartmall.file.application.KnowledgeUploadFileService;
// 引入 *：文件模块领域模型与持久化端口。
import com.example.smartmall.file.domain.*;
// 引入 ApiException：统一业务错误与对外错误码。
import com.example.smartmall.shared.error.ApiException;
// 引入 *：JUnit 测试生命周期与场景标记。
import org.junit.jupiter.api.*;

// 验证加入调用方的知识上传事务，只允许匹配且未被引用的上传文件改变状态的正常路径、边界与失败保护。
class KnowledgeUploadFileServiceTests {
    // 创建 writes 的模拟依赖，用于限定外部交互和故障。
    final FileObjectWriteRepository writes=mock(FileObjectWriteRepository.class);
    // 创建 repository 的模拟依赖，用于限定外部交互和故障。
    final KnowledgeUploadFileRepository repository=mock(KnowledgeUploadFileRepository.class);
    // 建立 service（当前接口依赖的业务服务）：KnowledgeUploadFileService 数据。
    final KnowledgeUploadFileService service=new KnowledgeUploadFileService(writes,repository);
    // 建立 file（文件数据）：包含上传者、桶、对象键和摘要的文件身份快照。
    final KnowledgeUploadFileService.FileRef file=new KnowledgeUploadFileService.FileRef(1,2,"synthetic","knowledge/3/2026/10/unit.pdf","unit.pdf","application/pdf",8,new byte[32]);
    // 验证激活前要求精确匹配文件快照、处于上传中且没有业务引用。
    @Test void activationRequiresMatchingUnreferencedUploadingFile(){
        // 模拟 读取知识上传文件状态，可选择对记录加行锁；本场景返回 state("UPLOADING",2)（当前持久化状态）。
        when(repository.find(1,true)).thenReturn(state("UPLOADING",2));
        // 模拟 以预期上传状态为条件将文件激活，返回更新是否命中；本场景返回 成立。
        when(repository.markActive(1)).thenReturn(true);
        // 核对当前状态后激活目标记录。
        service.activate(file);
        // 确认发生预期调用：以预期上传状态为条件将文件激活，返回更新是否命中。
        verify(repository).markActive(1);
    }
    // 验证已激活或属于其他用户的文件不能被上传失败补偿改写。
    @Test void activeOrForeignFilesCannotBeFailedOrDeleted(){
        // 模拟 读取知识上传文件状态，可选择对记录加行锁；本场景返回 state("ACTIVE",2)（当前持久化状态）。
        when(repository.find(1,true)).thenReturn(state("ACTIVE",2));
        // 检查仅把身份与摘要匹配、尚无任何业务引用的上传中或失败文件置为失败，下方断言限定预期状态或数据。
        assertThat(service.failUnregistered(file)).isFalse();
        // 模拟 读取知识上传文件状态，可选择对记录加行锁；本场景返回 state("UPLOADING",3)（当前持久化状态）。
        when(repository.find(1,true)).thenReturn(state("UPLOADING",3));
        // 检查仅把身份与摘要匹配、尚无任何业务引用的上传中或失败文件置为失败，下方断言限定预期状态或数据。
        assertThat(service.failUnregistered(file)).isFalse();
        // 确认绝不调用：以允许的当前状态为条件标记文件失败。
        verify(repository,never()).markFailed(1);
    }
    // 测试 anyReferencePreventsFailureTransition：故障保持明确错误与可恢复状态。
    @Test void anyReferencePreventsFailureTransition(){
        // 模拟 读取知识上传文件状态，可选择对记录加行锁；本场景返回 state("UPLOADING",2)（当前持久化状态）。
        when(repository.find(1,true)).thenReturn(state("UPLOADING",2));
        // 模拟 检查文件标识或对象路径是否已被任一业务引用，存在引用时禁止清理；本场景返回 成立。
        when(repository.hasReferences(1,file.key())).thenReturn(true);
        // 检查仅把身份与摘要匹配、尚无任何业务引用的上传中或失败文件置为失败，下方断言限定预期状态或数据。
        assertThat(service.failUnregistered(file)).isFalse();
        // 执行应失败的业务动作，断言其异常类型和稳定错误分类。
        assertThatThrownBy(() -> service.activate(file)).isInstanceOf(ApiException.class);
        // 确认绝不调用：以允许的当前状态为条件标记文件失败。
        verify(repository,never()).markFailed(1);
    }
    // 测试 unregisteredFailureIsRepeatableWithoutChangingOtherStates：故障保持明确错误与可恢复状态。
    @Test void unregisteredFailureIsRepeatableWithoutChangingOtherStates(){
        // 模拟 读取知识上传文件状态，可选择对记录加行锁；本场景返回 state("UPLOADING",2),state("FAILED",2)（当前持久化状态）。
        when(repository.find(1,true)).thenReturn(state("UPLOADING",2),state("FAILED",2));
        // 模拟 以允许的当前状态为条件标记文件失败；本场景返回 成立。
        when(repository.markFailed(1)).thenReturn(true);
        // 检查仅把身份与摘要匹配、尚无任何业务引用的上传中或失败文件置为失败，下方断言限定预期状态或数据。
        assertThat(service.failUnregistered(file)).isTrue();
        // 检查仅把身份与摘要匹配、尚无任何业务引用的上传中或失败文件置为失败，下方断言限定预期状态或数据。
        assertThat(service.failUnregistered(file)).isTrue();
        // 确认只调用一次：以允许的当前状态为条件标记文件失败。
        verify(repository,times(1)).markFailed(1);
    }
    // 验证内容摘要或对象路径与原快照不符时不能激活。
    @Test void contentOrKeyMismatchPreventsActivation(){
        // 建立 wrong（wrong）：包含上传者、桶、对象键和摘要的文件身份快照。
        var wrong=new KnowledgeUploadFileService.FileRef(1,2,"synthetic","knowledge/other.pdf","unit.pdf","application/pdf",8,new byte[32]);
        // 模拟 读取知识上传文件状态，可选择对记录加行锁；本场景返回 state("UPLOADING",2)（当前持久化状态）。
        when(repository.find(1,true)).thenReturn(state("UPLOADING",2));
        // 执行应失败的业务动作，断言其异常类型和稳定错误分类。
        assertThatThrownBy(() -> service.activate(wrong)).isInstanceOf(ApiException.class);
        // 确认绝不调用：以预期上传状态为条件将文件激活，返回更新是否命中。
        verify(repository,never()).markActive(1);
    }
    // 构造上传文件当前状态样本。
    KnowledgeUploadFileRepository.State state(String status,long actor){
        // 返回State 数据。
        return new KnowledgeUploadFileRepository.State(1,actor,file.bucket(),file.key(),file.originalName(),file.contentType(),file.sizeBytes(),file.sha256(),status,"KNOWLEDGE",false);
    }
}
