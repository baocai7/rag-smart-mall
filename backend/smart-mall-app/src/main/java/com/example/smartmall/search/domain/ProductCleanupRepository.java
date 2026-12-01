// 搜索领域模型、排序策略和存储端口所在包。
package com.example.smartmall.search.domain;
// 引入LocalDateTime，表达UTC业务时间、日期范围或持续时间。
import java.time.LocalDateTime;
// 引入*，提供集合、白名单、标识或基础数据工具。
import java.util.*;
// 清理任务SQL存储端口，提供命名空间锁、幂等查询、UUID身份约束、租约和审计支持。
public interface ProductCleanupRepository {
    // 锁定当前索引命名空间，序列化代际相关清理操作。
    boolean lockNamespace(String namespace);
    // 按用户与请求幂等键查找既有任务。
    Optional<ProductCleanupTask> findRequest(long actor,UUID requestId);
    // 按当前索引命名空间与业务标识读取持久化记录，避免跨部署查阅任务。
    Optional<ProductCleanupTask> find(long id,String namespace);
    // 查找同一代际及UUID的既有清理任务，防止重复授权同一索引实例。
    Optional<ProductCleanupTask> incarnation(String namespace,int generation,String uuid);
    // 校验分页参数并查询当前权限范围内的任务或日志。
    List<ProductCleanupTask> list(String namespace,Long cursor,int limit);
    // 从最近的缺失对账审计读取确认哈希，支持相同确认的幂等重放。
    Optional<String> reconciliationHash(long taskId);
    // 在当前事务写入固定动作和安全JSON，记录管理员操作及目标任务。
    void audit(long actor,String trace,long taskId,String action,String safeJson);
    // 插入任务、确认范围与请求哈希，保留幂等重放所需原始授权信息。
    void insert(ProductCleanupTask task,UUID requestId,LocalDateTime now);
    // 按任务ID及命名空间加行锁，后续状态迁移在同一事务内完成。
    Optional<ProductCleanupTask> lock(long id,String namespace);
    // 领取一个当前可执行任务，生成随机隔离令牌并设置租约到期时间。
    Optional<ProductCleanupClaim> claim(String namespace,String owner,String token,LocalDateTime now,LocalDateTime until);
    // 锁定仍匹配任务、授权者、worker、令牌及有效期的清理记录。
    Optional<ProductCleanupTask> owned(ProductCleanupClaim claim,LocalDateTime now);
    // 只有任务、worker及隔离令牌仍匹配时才延长租约。
    boolean heartbeat(ProductCleanupClaim claim,LocalDateTime now,LocalDateTime until);
    // 在真实删除前递增累计和本轮尝试计数，防止失败重试绕过预算。
    void attempt(long id,LocalDateTime now);
    // 只在租约仍有效时确认任务结果并清除租约状态。
    void complete(long id,ProductIndexRemoval.Result outcome,LocalDateTime now);
    // 暂停自动执行并进入REVIEW_REQUIRED，清除当前租约等待新的明确确认。
    void review(long id,String error,LocalDateTime now);
    // 保持操作尚未确定的状态，记录固定原因并安排下次对账或重试。
    void defer(long id,String error,LocalDateTime next,LocalDateTime now);
    // 要求任务尚可取消并保持明确授权范围，写入取消终态和审计。
    void cancel(long id,LocalDateTime now);
    // 在重新复核候选后更新授权者和预览指纹，重置本轮重试计数并重新排队。
    void resume(long id,long actor,String previewHash,LocalDateTime now);
}
