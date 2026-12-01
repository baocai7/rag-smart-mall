// 文件管理模块：用例编排与事务边界。
package com.example.smartmall.file.application;

// 引入 FileObjectWriteRepository：文件上传、激活、失败与逻辑删除元数据写入端口。
import com.example.smartmall.file.domain.FileObjectWriteRepository;
// 引入 ApiException：统一业务错误与对外错误码。
import com.example.smartmall.shared.error.ApiException;
// 引入 ErrorCode：统一业务错误与对外错误码。
import com.example.smartmall.shared.error.ErrorCode;
// 引入 Service：Spring 组件注册。
import org.springframework.stereotype.Service;
// 引入 Propagation：Spring 事务边界与隔离控制。
import org.springframework.transaction.annotation.Propagation;
// 引入 Transactional：Spring 事务边界与隔离控制。
import org.springframework.transaction.annotation.Transactional;

// 注册由 Spring 注入的业务服务。
@Service
// 用独立事务记录文件 UPLOADING、ACTIVE、FAILED 和 DELETED 状态，外层失败时仍保留真实上传状态。
public class FileObjectLifecycleService {

    // 声明或接收 repository：文件上传状态写入仓储。
    private final FileObjectWriteRepository repository;

    // 构造FileObjectLifecycleService，保存依赖或校验数据快照，供后续业务处理使用。
    public FileObjectLifecycleService(FileObjectWriteRepository repository) {
        // 保存构造依赖：文件上传状态写入仓储。
        this.repository = repository;
    }

    // 使用独立短事务。
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    // 先保存 UPLOADING 文件元数据，记录对象身份、摘要及操作用户。
    public void createUploading(
            // 声明或接收 id：记录标识。
            long id,
            // 声明或接收 bucket：私有对象存储桶。
            String bucket,
            // 声明或接收 objectKey：桶内对象路径。
            String objectKey,
            // 声明或接收 originalName：原始文件名。
            String originalName,
            // 声明或接收 contentType：文件 MIME 类型。
            String contentType,
            // 声明或接收 sizeBytes：文件字节数。
            long sizeBytes,
            // 声明或接收 sha256：文件内容 SHA-256 摘要。
            byte[] sha256,
            // 声明或接收 actorUserId：本次操作用户标识。
            long actorUserId) {
        // 插入尚未激活的文件元数据及上传者信息。
        repository.insertUploading(
                // 声明或接收 bucket：私有对象存储桶；originalName：原始文件名；sizeBytes：文件字节数；actorUserId：本次操作用户标识。
                id, bucket, objectKey, originalName, contentType, sizeBytes, sha256, actorUserId);
    }

    // 使用独立短事务。
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    // 先保存 UPLOADING 文件元数据，记录对象身份、摘要及操作用户。
    public void createUploading(
            // 声明或接收 id：记录标识。
            long id,
            // 声明或接收 bucket：私有对象存储桶。
            String bucket,
            // 声明或接收 objectKey：桶内对象路径。
            String objectKey,
            // 声明或接收 originalName：原始文件名。
            String originalName,
            // 声明或接收 contentType：文件 MIME 类型。
            String contentType,
            // 声明或接收 sizeBytes：文件字节数。
            long sizeBytes,
            // 声明或接收 sha256：文件内容 SHA-256 摘要。
            byte[] sha256,
            // 声明或接收 bizType：文件业务类型。
            String bizType,
            // 声明或接收 actorUserId：本次操作用户标识。
            long actorUserId) {
        // 插入尚未激活的文件元数据及上传者信息。
        repository.insertUploading(
                // 声明或接收 bucket：私有对象存储桶；originalName：原始文件名；sizeBytes：文件字节数；bizType：文件业务类型。
                id, bucket, objectKey, originalName, contentType, sizeBytes, sha256, bizType,
                // 传入或输出本次操作用户标识。
                actorUserId);
    }

    // 使用独立短事务。
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    // 用独立事务将上传元数据激活，更新不命中时报告状态冲突。
    public void activate(long id) {
        // 根据文件上传状态写入仓储判断是否进入本分支（!repository.markActive(id))）。
        if (!repository.markActive(id)) {
            // 当前状态或并发版本与预期不符。
            throw new ApiException(ErrorCode.STATE_CONFLICT,
                    "File upload state changed before activation.");
        }
    }

    // 使用独立短事务。
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    // 在当前状态和租约约束下登记处理失败。
    public void fail(long id) {
        // 以允许的当前状态为条件标记文件失败。
        repository.markFailed(id);
    }

    // 使用独立短事务。
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    // 删除精确指定的对象或标记文件元数据已删除。
    public void delete(long id) {
        // 根据文件上传状态写入仓储判断是否进入本分支（!repository.markDeleted(id))）。
        if (!repository.markDeleted(id)) {
            // 当前状态或并发版本与预期不符。
            throw new ApiException(ErrorCode.STATE_CONFLICT,
                    "File object state changed before deletion.");
        }
    }
}
