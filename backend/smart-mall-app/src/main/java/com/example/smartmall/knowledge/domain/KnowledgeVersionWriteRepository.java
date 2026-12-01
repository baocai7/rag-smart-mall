// 知识管理模块：领域数据、业务策略与持久化端口。
package com.example.smartmall.knowledge.domain;

// 定义KnowledgeVersion的持久化访问契约。
public interface KnowledgeVersionWriteRepository {

    // 读取未逻辑删除的源状态，可按登记操作要求加锁。
    SourceState findSource(long sourceId, boolean lock);

    // 核对知识版本、索引任务与接收审计的身份及摘要是否一致提交。
    boolean registered(long versionId,long sourceId,long fileId,long jobId,long actorId,byte[] hash,String trace);

    // 保存知识文件接收的版本、文件、任务、摘要及实际授权角色审计。
    void auditReceived(long actorId,String role,String trace,long sourceId,long versionId,int versionNo,long fileId,long jobId,byte[] hash,long sizeBytes);

    // 知识源乐观锁与启停状态快照。
    record SourceState(long id,String status,int version) {
    }

    // 检查知识源存在且未被逻辑删除。
    boolean sourceAvailable(long sourceId);

    // 检查同一知识源是否已登记相同内容摘要，避免重复版本。
    boolean contentHashExists(long sourceId, byte[] contentHash);

    // 直接读取已提交知识版本号，不受其他后续接收版本影响。
    int receivedVersionNo(long versionId);

    // 基于当前最大内容版本号分配下一版本并防止整数溢出。
    int nextVersionNo(long sourceId);

    // 把本次分配的标识及业务字段写入对应持久化记录。
    void insert(long id, long sourceId, int versionNo, long fileId, byte[] contentHash);
}
