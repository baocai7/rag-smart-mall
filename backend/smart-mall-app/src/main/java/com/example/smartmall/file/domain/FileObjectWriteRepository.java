// 文件管理模块：领域数据、业务策略与持久化端口。
package com.example.smartmall.file.domain;

// 文件上传、激活、失败与逻辑删除元数据写入端口。
public interface FileObjectWriteRepository {

    // 插入尚未激活的文件元数据及上传者信息。
    void insertUploading(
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
            long actorUserId);

    // 插入尚未激活的文件元数据及上传者信息。
    default void insertUploading(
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
        insertUploading(id, bucket, objectKey, originalName, contentType, sizeBytes, sha256,
                // 传入或输出本次操作用户标识。
                actorUserId);
    }

    // 以预期上传状态为条件将文件激活，返回更新是否命中。
    boolean markActive(long id);

    // 以允许的当前状态为条件标记文件失败。
    boolean markFailed(long id);

    // 以精确身份和允许状态为条件登记文件逻辑删除。
    boolean markDeleted(long id);
}
