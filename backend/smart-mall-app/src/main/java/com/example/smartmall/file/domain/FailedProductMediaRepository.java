// 文件管理模块：领域数据、业务策略与持久化端口。
package com.example.smartmall.file.domain;

// 引入 Instant：UTC 时间、时长和租约截止时间计算。
import java.time.Instant;
// 引入 Optional：集合、可选值及数据校验。
import java.util.Optional;
// 引入 List：集合、可选值及数据校验。
import java.util.List;

// 失败商品媒体的所有权、引用及状态检查端口。
public interface FailedProductMediaRepository {
    // 统计指定创建者与桶中的未删除失败商品媒体。
    long countOwnedFailed(long creatorId,String bucket);
    // 按创建时间和标识倒序分页读取当前所有者失败媒体元数据。
    List<FailedSummary> findOwnedFailed(long creatorId,String bucket,int page,int size);
    // FailedSummary 的业务数据快照。
    record FailedSummary(long id,Instant createdAt,long sizeBytes,String contentType){
    }
    // 从当前有效用户、角色和权限关联检查商品管理授权。
    boolean canManageCatalog(long actorId);
    // 只返回指定创建者在配置桶内的商品媒体对象路径。
    Optional<String> findOwnedKey(long fileId,long creatorId,String bucket);
    // 按文件身份限定并加行锁读取待恢复媒体。
    Optional<Candidate> lock(long fileId, long creatorId, String bucket);
    // 检查文件标识或对象路径是否已被任一业务引用，存在引用时禁止清理。
    boolean hasReferences(long fileId, String objectKey);
    // 以精确身份和允许状态为条件登记文件逻辑删除。
    boolean markDeleted(Candidate candidate);

    // Candidate 的业务数据快照。
    record Candidate(long id,long creatorId,String bucket,String objectKey,String status,
                     // 声明或接收 createdAt：创建时间；deleted：是否已逻辑删除。
                     Instant createdAt,boolean deleted) {}
}
