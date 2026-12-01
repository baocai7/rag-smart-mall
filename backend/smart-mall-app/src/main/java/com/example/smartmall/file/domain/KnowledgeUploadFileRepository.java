// 文件管理模块：领域数据、业务策略与持久化端口。
package com.example.smartmall.file.domain;

/** State and reference guard for one server-created knowledge upload. */
// 知识上传文件状态及跨业务引用检查端口。
public interface KnowledgeUploadFileRepository {
    // 读取知识上传文件状态，可选择对记录加行锁。
    State find(long fileId, boolean lock);
    // 检查文件标识或对象路径是否已被任一业务引用，存在引用时禁止清理。
    boolean hasReferences(long fileId, String objectKey);
    // 以预期上传状态为条件将文件激活，返回更新是否命中。
    boolean markActive(long fileId);
    // 以允许的当前状态为条件标记文件失败。
    boolean markFailed(long fileId);
    // State 的业务数据快照。
    record State(long id,long creatorId,String bucket,String key,String originalName,String contentType,
                 // 声明或接收 sizeBytes：文件字节数；sha256：文件内容 SHA-256 摘要；status：业务状态；bizType：文件业务类型；deleted：是否已逻辑删除。
                 long sizeBytes,byte[] sha256,String status,String bizType,boolean deleted) {}
}
