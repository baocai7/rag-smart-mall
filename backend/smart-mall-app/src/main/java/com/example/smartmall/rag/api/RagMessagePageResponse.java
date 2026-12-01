package com.example.smartmall.rag.api;

// 引入 RagMessageView，提供本模块调用的业务契约或公共基础能力。
import com.example.smartmall.rag.domain.RagMessageView;
// 引入 List，提供时间、集合、数值或传输等基础类型。
import java.util.List;

// 消息分页响应，利用超出 limit 的额外一条判断是否还有更多。
// 字段 items：本页公开响应条目。
// 字段 hasMore：是否存在或可能存在后续条目。
public record RagMessagePageResponse(List<RagMessageResponse> items, boolean hasMore) {

    // 输入可能比 limit 多一条，利用额外项判断后续页是否存在。
    public static RagMessagePageResponse from(List<RagMessageView> messages, int limit) {
        // 只有实际结果超过 limit 才确定还有下一页。
        boolean hasMore = messages.size() > limit;
        // 多出的探测项不返回给客户端，实际页面裁剪到 limit。
        List<RagMessageView> page = hasMore ? messages.subList(0, limit) : messages;
        // 逐项转换公开消息，并附带由额外结果判断的 hasMore。
        return new RagMessagePageResponse(page.stream().map(RagMessageResponse::from).toList(), hasMore);
    }
}
