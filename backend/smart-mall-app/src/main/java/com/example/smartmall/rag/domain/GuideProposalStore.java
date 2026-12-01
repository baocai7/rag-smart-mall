package com.example.smartmall.rag.domain;

// 引入 Duration，提供时间、集合、数值或传输等基础类型。
import java.time.Duration;

// 保存等待用户确认的偏好提案，并按会话、所有者和当前版本安全应用。
public interface GuideProposalStore {
    // 保存模型提取的提案，绑定目录指纹、提示词版本、当前状态与过期时间。
    Issued issue(long sessionId, ConversationOwner owner, GuideStateSnapshot current, GuideSlots slots,
            // 生成提案时的受控商品目录摘要；本轮使用的提示词版本 ID；提案对应的提示词版本序号。
            String catalogFingerprint, long promptVersionId, int promptVersion, Duration stateTtl);
    // 保存显式偏好编辑提案，不伪造模型提示词版本。
    Issued issueExplicit(long sessionId,ConversationOwner owner,GuideStateSnapshot current,GuideSlots slots,String catalogFingerprint,Duration stateTtl);
    // 用确认令牌读取当前所有者在该会话中的服务端提案。
    GuideProposal read(long sessionId, ConversationOwner owner, String token);
    // 基于当前状态应用已确认提案；具体存储保证版本比较及幂等边界。
    GuideStateSnapshot apply(long sessionId, ConversationOwner owner, GuideProposal proposal,
            GuideStateSnapshot current, Duration stateTtl);
    // 返回提案和剩余有效毫秒数，供客户端安排确认时效。
    record Issued(GuideProposal proposal, long expiresInMillis) { }
}
