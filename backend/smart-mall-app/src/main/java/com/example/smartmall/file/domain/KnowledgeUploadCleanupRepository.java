// 文件管理模块：领域数据、业务策略与持久化端口。
package com.example.smartmall.file.domain;

// 引入 LocalDateTime：UTC 时间、时长和租约截止时间计算。
import java.time.LocalDateTime;
// 引入 List：集合、可选值及数据校验。
import java.util.List;

// 当前所有者上传文件、清理任务与审计的持久化端口。
public interface KnowledgeUploadCleanupRepository {
    // 限定上传所有者和配置桶读取文件，可选择加锁。
    FileRow findOwned(long fileId,long owner,String bucket,boolean lock);
    // 按所有者与桶使用标识游标读取有限上传条目。
    List<FileRow> listOwned(long owner,String bucket,Long cursor,int limit);
    // 读取指定文件的唯一清理任务，可选择加锁。
    Task findTask(long fileId,boolean lock);
    // 把本次分配的标识及业务字段写入对应持久化记录。
    void insert(long id,long fileId,long owner,String fingerprint,LocalDateTime now);
    // 保存清理任务状态、租约、累计尝试次数和结果。
    void save(long id,String status,int attempts,String token,LocalDateTime leaseUntil,String outcome,String error,LocalDateTime finished,LocalDateTime now);
    // 将已过静默期且满足清理条件的上传中记录推进失败态。
    boolean failUploading(long fileId);
    // 以精确身份和允许状态为条件登记文件逻辑删除。
    boolean markDeleted(long fileId,LocalDateTime now);
    // 将明确操作、实际角色及状态变化写入审计记录。
    void audit(String action,long taskId,long fileId,long actor,String role,String trace,String status,int attempts,String outcome,String error);
    // 检查该任务与文件是否存在可用于重放的持久完成审计。
    boolean hasCompletionReceipt(long taskId,long fileId);
    // 当前所有者文件的完整元数据快照。
    record FileRow(long id,long owner,String bucket,String key,String filename,String contentType,long sizeBytes,byte[] sha256,
                   // 声明或接收 status：业务状态；createdAt：创建时间；deletedAt：逻辑删除时间。
                   String status,LocalDateTime createdAt,LocalDateTime deletedAt) {
        // 构造FileRow，保存依赖或校验数据快照，供后续业务处理使用。
        public FileRow{
            // 对文件内容 SHA-256 摘要保存防御性副本，避免调用方修改快照导致校验失真。
            sha256=sha256.clone();
        }
        // 返回摘要数组防御性副本，隔离外部修改与持久化身份校验。
        @Override public byte[] sha256(){
            // 返回sha256.clone()（文件内容 SHA-256 摘要）。
            return sha256.clone();
        }
    }
    // 清理任务的状态、租约、累计删除次数和终态记录。
    record Task(long id,long fileId,long owner,String fingerprint,String status,int attempts,String token,LocalDateTime leaseUntil,
                // 声明或接收 outcome：已证实的对象清理结果；error：稳定失败分类；createdAt：创建时间；updatedAt：最近更新时间；finishedAt：完成时间。
                String outcome,String error,LocalDateTime createdAt,LocalDateTime updatedAt,LocalDateTime finishedAt) {}
}
