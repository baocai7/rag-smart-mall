package com.example.smartmall.rag.domain;

// 引入 ByteBuffer，提供时间、集合、数值或传输等基础类型。
import java.nio.ByteBuffer;
// 引入 MessageDigest，提供时间、集合、数值或传输等基础类型。
import java.security.MessageDigest;
// 引入 LocalDateTime，提供时间、集合、数值或传输等基础类型。
import java.time.LocalDateTime;

/** SQL-committed admission, not evidence that an assistant answer has completed. */
// 记录数据库已经接纳的导购轮次及消息编号；该记录不表示助手已经生成完成。
// 字段 id：数据库主键，区别于对外公开编号。
// 字段 sessionId：所属会话标识，连接消息与会话。
// 字段 requestId：客户端幂等请求 UUID，标识同一次导购动作。
// 字段 requestHash：幂等请求内容摘要，防止同号请求偷换内容。
public record GuideTurnCommit(long id, long sessionId, String requestId, String requestHash,
        // 导购轮次提交前的基础版本；对应的历史方案快照；当前轮次用户消息的公开编号；当前轮次助手消息的公开编号。
        String baseRevision, GuideStateSnapshot snapshot, String userMessageNo, String assistantMessageNo,
        ProjectionStatus projectionStatus, LocalDateTime expiresAt) {
    // PENDING 等待投影、APPLIED 已投影、SUPERSEDED 旧提交已被新状态取代。
    public enum ProjectionStatus { PENDING, APPLIED, SUPERSEDED }

    // 为数据库提交记录生成所有者摘要，隔离访客与登录用户命名空间。
    public static byte[] ownerHash(ConversationOwner owner) {
        // 无所有权身份不能创建导购提交摘要。
        if (owner == null) throw new IllegalArgumentException("Conversation ownership is required.");
        try {
            // 使用 SHA-256 固定输出长度，避免记录原始所有者信息。
            var digest = MessageDigest.getInstance("SHA-256");
            // 先混入访客或用户类型前缀，避免两种身份字节偶然相同。
            digest.update((byte) (owner.isGuest() ? 'g' : 'u'));
            // 访客使用密钥摘要，用户使用八字节 ID 编码，再统一做摘要。
            return digest.digest(owner.isGuest() ? owner.guestKeyHash()
                    : ByteBuffer.allocate(Long.BYTES).putLong(owner.userId()).array());
        // 缺少 SHA-256 是运行环境问题，不能退回不安全或不稳定的替代算法。
        } catch (java.security.NoSuchAlgorithmException exception) {
            // 明确要求运行环境支持 SHA-256。
            throw new IllegalStateException("SHA-256 is required.");
        }
    }
}
