// 文件管理模块：用例编排与事务边界。
package com.example.smartmall.file.application;

// 引入 FileObjectWriteRepository：文件上传、激活、失败与逻辑删除元数据写入端口。
import com.example.smartmall.file.domain.FileObjectWriteRepository;
// 引入 KnowledgeUploadFileRepository：知识上传文件状态及跨业务引用检查端口。
import com.example.smartmall.file.domain.KnowledgeUploadFileRepository;
// 引入 *：文件模块共享测试与业务类型。
import com.example.smartmall.shared.error.*;
// 引入 Arrays：集合、可选值及数据校验。
import java.util.Arrays;
// 引入 Objects：集合、可选值及数据校验。
import java.util.Objects;
// 引入 Service：Spring 组件注册。
import org.springframework.stereotype.Service;
// 引入 Propagation：Spring 事务边界与隔离控制。
import org.springframework.transaction.annotation.Propagation;
// 引入 Transactional：Spring 事务边界与隔离控制。
import org.springframework.transaction.annotation.Transactional;

/** File-module operations enlisted in the caller's short knowledge registration transaction. */
// 注册由 Spring 注入的业务服务。
@Service
// 加入调用方的知识上传事务，只允许匹配且未被引用的上传文件改变状态。
public class KnowledgeUploadFileService {
    // 声明或接收 writes：文件上传状态写入仓储。
    private final FileObjectWriteRepository writes;
    // 声明或接收 files：知识上传文件状态与引用仓储。
    private final KnowledgeUploadFileRepository files;
    // 构造KnowledgeUploadFileService，保存依赖或校验数据快照，供后续业务处理使用。
    public KnowledgeUploadFileService(FileObjectWriteRepository writes,KnowledgeUploadFileRepository files){
        // 保存构造依赖：文件上传状态写入仓储。
        this.writes=writes;
        // 保存构造依赖：知识上传文件状态与引用仓储。
        this.files=files;
    }
    // 必须加入调用方现有短事务，保证文件状态和知识登记一起提交。
    @Transactional(propagation=Propagation.MANDATORY)
    // 在短事务内预留上传元数据与后续登记凭据。
    public void stage(FileRef file){
        // 插入尚未激活的文件元数据及上传者信息。
        writes.insertUploading(file.id(),file.bucket(),file.key(),file.originalName(),file.contentType(),file.sizeBytes(),file.sha256(),"KNOWLEDGE",file.actorId());
    }
    // 必须加入调用方现有短事务，保证文件状态和知识登记一起提交。
    @Transactional(propagation=Propagation.MANDATORY)
    // 只有文件身份和摘要全部匹配、仍为 UPLOADING 且无任何引用时才激活。
    public void activate(FileRef file){
        // 计算并保存 state（当前持久化状态）：读取知识上传文件状态，可选择对记录加行锁。
        var state=files.find(file.id(),true);
        // 已有业务引用时必须保护文件，禁止清理；条件触发则当前状态、身份快照或并发版本不符合预期的冲突错误。
        if(!matches(state,file)||!"UPLOADING".equals(state.status())||files.hasReferences(file.id(),file.key())||!files.markActive(file.id()))throw conflict();
    }
    // 必须加入调用方现有短事务，保证文件状态和知识登记一起提交。
    @Transactional(propagation=Propagation.MANDATORY)
    // 仅把身份与摘要匹配、尚无任何业务引用的上传中或失败文件置为失败。
    public boolean failUnregistered(FileRef file){
        // 计算并保存 state（当前持久化状态）：读取知识上传文件状态，可选择对记录加行锁。
        var state=files.find(file.id(),true);
        // 已有业务引用时必须保护文件，禁止清理；满足时返回不成立。
        if(!matches(state,file)||!("UPLOADING".equals(state.status())||"FAILED".equals(state.status()))||files.hasReferences(file.id(),file.key()))return false;
        // 返回当前持久化状态中的业务状态。
        return "FAILED".equals(state.status())||files.markFailed(file.id());
    }
    // 必须加入调用方现有短事务，保证文件状态和知识登记一起提交。
    @Transactional(propagation=Propagation.MANDATORY,readOnly=true)
    // 核实该文件仍属于同一用户、内容和对象位置未改变且已经激活。
    public boolean activeOwned(FileRef file){
        // 计算并保存 state（当前持久化状态）：读取知识上传文件状态，可选择对记录加行锁。
        var state=files.find(file.id(),false);
        // 返回当前持久化状态中的业务状态。
        return matches(state,file)&&"ACTIVE".equals(state.status());
    }
    // 逐项比较文件或片段身份及内容元数据，防止不一致的重放。
    private boolean matches(KnowledgeUploadFileRepository.State state,FileRef file){
        // 返回当前持久化状态中的是否已逻辑删除。
        return state!=null&&!state.deleted()&&state.id()==file.id()&&state.creatorId()==file.actorId()
                // 根据文件业务类型判断是否进入本分支（"KNOWLEDGE".equals(state.bizType())&&Objects.equals(state.bucket(),file.bucket())&&Objects.equals(state.key(),file.key())）；此项与上方条件共同决定是否允许继续。
                &&"KNOWLEDGE".equals(state.bizType())&&Objects.equals(state.bucket(),file.bucket())&&Objects.equals(state.key(),file.key())
                // 根据原始文件名判断是否进入本分支（Objects.equals(state.originalName(),file.originalName())&&Objects.equals(state.contentType(),file.contentType())）；此项与上方条件共同决定是否允许继续。
                &&Objects.equals(state.originalName(),file.originalName())&&Objects.equals(state.contentType(),file.contentType())
                // 根据文件字节数判断是否进入本分支（state.sizeBytes()==file.sizeBytes()&&Arrays.equals(state.sha256(),file.sha256());）；此项与上方条件共同决定是否允许继续。
                &&state.sizeBytes()==file.sizeBytes()&&Arrays.equals(state.sha256(),file.sha256());
    }
    // 构造当前状态、身份快照或并发版本不符合预期的冲突错误。
    private ApiException conflict(){
        // 当前状态或并发版本与预期不符。
        return new ApiException(ErrorCode.STATE_CONFLICT,"Knowledge upload file state changed.");
    }
    // 上传文件身份、摘要与操作用户的不可变快照。
    public record FileRef(long id,long actorId,String bucket,String key,String originalName,String contentType,long sizeBytes,byte[] sha256){
        // 构造FileRef，保存依赖或校验数据快照，供后续业务处理使用。
        public FileRef{
            // 对文件内容 SHA-256 摘要保存防御性副本，避免调用方修改快照导致校验失真。
            sha256=sha256.clone();
        }
        // 返回摘要数组防御性副本，避免调用者改写不可变文件快照。
        @Override public byte[] sha256(){
            // 返回sha256.clone()（文件内容 SHA-256 摘要）。
            return sha256.clone();
        }
    }
}
