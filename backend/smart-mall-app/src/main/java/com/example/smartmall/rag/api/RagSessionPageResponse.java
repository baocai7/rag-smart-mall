package com.example.smartmall.rag.api;

// 引入 ChatSession，提供本模块调用的业务契约或公共基础能力。
import com.example.smartmall.rag.domain.ChatSession;
// 引入 List，提供时间、集合、数值或传输等基础类型。
import java.util.List;

// 会话列表响应，返回公开会话项及是否达到请求数量上限。
// 字段 items：本页公开响应条目。
// 字段 hasMore：是否存在或可能存在后续条目。
public record RagSessionPageResponse(List<RagSessionResponse> items, boolean hasMore) {

    // 转换当前批会话；达到 limit 只表示可能还有更多，不是额外查询后的精确总数。
    public static RagSessionPageResponse from(List<ChatSession> sessions, int limit) {
        // 组成公开会话列表与分页提示。
        return new RagSessionPageResponse(
                // 逐条映射会话响应，当前条数等于 limit 时标记 hasMore。
                sessions.stream().map(RagSessionResponse::from).toList(), sessions.size() == limit);
    }
}
