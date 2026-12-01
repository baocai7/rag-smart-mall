// 搜索领域模型、排序策略和存储端口所在包。
package com.example.smartmall.search.domain;

// 引入LocalDateTime，表达UTC业务时间、日期范围或持续时间。
import java.time.LocalDateTime;
// 引入*，提供集合、白名单、标识或基础数据工具。
import java.util.*;
// 管理商品索引代际状态、重建/修复任务、逐商品清单、发布租约、权限和审计的SQL端口。
public interface ProductRebuildRepository {
    // 从SQL核验用户、角色及所需权限当前都有效。
    boolean mayManage(long actor);
    // 从SQL核验用户具备商品修复入口要求的当前权限。
    boolean mayRepair(long actor);
    // 按用户与请求幂等键查找既有任务。
    Optional<ProductRebuildJob> findRequest(long actor,UUID requestId);
    // 按当前索引命名空间与业务标识读取持久化记录，避免跨部署查阅任务。
    Optional<ProductRebuildJob> find(long id,String namespace);
    // 校验分页参数并查询当前权限范围内的任务或日志。
    List<ProductRebuildJob> list(String namespace,Long beforeId,int limit);
    // 限定商品ID查询修复任务历史，采用ID游标避免深分页。
    List<ProductRebuildJob> listRepairs(String namespace,long productId,Long beforeId,int limit);
    // 读取当前命名空间仍在进行的重建或发布任务。
    Optional<ProductRebuildJob> activeJob(String namespace);
    // 取得指定代际的已发布任务，作为模型契约和修复来源的依据。
    Optional<ProductRebuildJob> publishedGeneration(String namespace,int generation);
    // 在已分配重建任务上固定修复商品和已发布来源任务。
    void configureRepair(long jobId,long productId,long sourceJobId,LocalDateTime now);
    // 检查商品是否已登记在此重建清单。
    boolean hasItem(long jobId,long productId);
    // 初始化并锁定命名空间代际状态，序列化新代际分配。
    State lockState(String namespace,int configuredGeneration,int dimensions,LocalDateTime now);
    // 插入任务、确认范围与请求哈希，保留幂等重放所需原始授权信息。
    ProductRebuildJob insert(long id,String jobNo,String namespace,long actor,ProductRebuildCommand command,String requestHash,int targetGeneration,int dimensions,String fingerprint,LocalDateTime now);
    // 将新任务绑定为命名空间的在建代际，同时递增路由修订号。
    void bind(String namespace,long jobId,int targetGeneration,LocalDateTime now);
    // 在当前事务写入固定动作和安全JSON，记录管理员操作及目标任务。
    void audit(long actor,String trace,long jobId,String action,String safeJson);
    // 领取一个当前可执行任务，生成随机隔离令牌并设置租约到期时间。
    Optional<ProductRebuildClaim> claim(String namespace,String owner,String token,LocalDateTime now,LocalDateTime until);
    // 锁定路由及任务，并核验本次worker、令牌、契约与有效期仍匹配。
    Optional<ProductRebuildJob> lockOwned(ProductRebuildClaim claim,LocalDateTime now);
    // 只有任务、worker及隔离令牌仍匹配时才延长租约。
    boolean heartbeat(ProductRebuildClaim claim,LocalDateTime now,LocalDateTime until);
    // 在预算上限内增加预留模型调用次数，使用条件更新防止并发超支。
    void reserveEmbeddingCalls(long jobId,int attempts,LocalDateTime now);
    // 在当前任务所有权下记录已完成商品及版本，并推进扫描游标。
    void checkpoint(long jobId,long productId,long projectedVersion,LocalDateTime now);
    // 本批结束时释放租约，根据是否全部扫描完成转入READY或保留BUILDING。
    void release(long jobId,boolean ready,LocalDateTime now);
    // 结束尚未发布的失败或取消任务，同时解除在建路由绑定并释放租约。
    boolean terminate(String namespace,long jobId,ProductRebuildFailure code,String terminalStatus,LocalDateTime now);
    // 对指定命名空间的重建任务加行锁。
    Optional<ProductRebuildJob> lockJob(long id,String namespace);
    // 读取此任务最近明确授权发布的用户。
    Long publisher(long jobId);
    // 把READY任务转为PUBLISHING并记录发布授权者。
    void beginPublication(long jobId,long actor,LocalDateTime now);
    // 在保持PUBLISHING的前提下更新发布授权者并释放旧租约，让别名对账继续。
    void reauthorizePublication(long jobId,long actor,LocalDateTime now);
    // 领取可恢复的PUBLISHING任务，支持ES已切换而SQL尚未完成的情况。
    Optional<ProductPublicationClaim> claimPublication(String namespace,String owner,String token,LocalDateTime now,LocalDateTime until);
    // 锁定路由和发布任务，校验源/目标代际关系以及发布授权者、租约和契约。
    Optional<State> lockPublication(ProductPublicationClaim claim,LocalDateTime now);
    // 在发布凭据仍有效时续租，防止旧发布worker推进状态。
    boolean heartbeatPublication(ProductPublicationClaim claim,LocalDateTime now,LocalDateTime until);
    // 按商品游标读取有界重建清单，可只读取尚未确认的条目。
    List<Item> items(long jobId,long afterId,int limit,boolean unacknowledgedOnly);
    // 统计重建清单中的商品数量，用于发布完整性校验。
    long itemCount(long jobId);
    // 以源代际和在建绑定为条件，将SQL活跃路由推进至目标代际。
    void activatePublication(ProductPublicationClaim claim,LocalDateTime now);
    // 将已完成目录版本确认的商品清单条目标记为已确认。
    void acknowledgeItem(long jobId,long productId,LocalDateTime now);
    // 只有清单数量一致且全部确认后，才将发布任务置为PUBLISHED并释放租约。
    void finishPublication(ProductPublicationClaim claim,LocalDateTime now);
    // 记录发布固定错误和下次尝试时间，保留PUBLISHING状态用于恢复。
    void deferPublication(ProductPublicationClaim claim,ProductPublicationFailure code,LocalDateTime next,LocalDateTime now);
    // 本批结果或重建清单的一条数据。
    record Item(long productId,long projectedVersion) { }
    // 命名空间当前活跃及最后分配代际、固定维度和在建任务绑定。
    record State(int activeGeneration,int lastAllocatedGeneration,int dimensions,Long buildingJobId) { }
}
