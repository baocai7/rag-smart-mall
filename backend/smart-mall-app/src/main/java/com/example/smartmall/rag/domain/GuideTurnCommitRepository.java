package com.example.smartmall.rag.domain;

// 引入 LocalDateTime，提供时间、集合、数值或传输等基础类型。
import java.time.LocalDateTime;
// 引入 List，提供时间、集合、数值或传输等基础类型。
import java.util.List;
// 引入 Optional，提供时间、集合、数值或传输等基础类型。
import java.util.Optional;

/** All methods run under the current session ownership row lock. */
// 导购轮次的持久化端口；所有调用要求已持有当前会话所有权行锁。
public interface GuideTurnCommitRepository {
    // 按会话、所有者摘要和幂等请求号寻找已经提交的轮次。
    Optional<GuideTurnCommit> find(long sessionId, byte[] ownerHash, String requestId);
    // 列出此会话此所有者尚待投影的持久化提交。
    List<GuideTurnCommit> pending(long sessionId, byte[] ownerHash);
    // 在当前事务中写入轮次承诺，并附上所有者摘要和创建时间。
    void insert(GuideTurnCommit commit, byte[] ownerHash, LocalDateTime now);
    // 更新指定提交的投影状态及时间，不重新执行生成任务。
    void projected(long id, GuideTurnCommit.ProjectionStatus status, LocalDateTime now);
}
