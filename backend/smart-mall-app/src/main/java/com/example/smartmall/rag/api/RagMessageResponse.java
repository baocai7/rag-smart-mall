package com.example.smartmall.rag.api;

// 引入 RagMessageView，提供本模块调用的业务契约或公共基础能力。
import com.example.smartmall.rag.domain.RagMessageView;
// 引入 GuidePlanSnapshot，提供本模块调用的业务契约或公共基础能力。
import com.example.smartmall.rag.domain.GuidePlanSnapshot;
// 引入 List，提供时间、集合、数值或传输等基础类型。
import java.util.List;

// 对外聊天消息响应，同时提供引用与经过校验的历史导购方案。
public record RagMessageResponse(
        // 消息标识，公开接口使用消息号。
        String messageId,
        // 会话内消息顺序号，保证历史展示顺序。
        int sequenceNo,
        // 发送者类型，区分用户、助手、客服与系统。
        String senderType,
        // 消息或提示词正文，供对应业务读取。
        String content,
        // 该记录当前业务状态，状态流转由服务层约束。
        String status,
        // 记录创建时间。
        String createdAt,
        // 该消息可以展示的来源引用列表。
        List<RagMessageCitationResponse> citations,
        // 历史方案的可展示状态。
        String guidePlanState,
        GuidePlanSnapshot guidePlan,
        Boolean guidePlanHistorical) {

    // 映射公开消息并附上已核验的导购投影；可用方案明确标记为历史快照。
    public static RagMessageResponse from(RagMessageView message) {
        // 使用公开消息号、会话顺序和发送者类型作为响应身份。
        return new RagMessageResponse(message.messageNo(), message.sequenceNo(), message.senderType().name(),
                // 复制消息正文、状态和创建时间，不输出内部元数据。
                message.content(), message.status().name(), message.createdAt().toString(),
                // 将引用逐条转换为公开 DTO，并携带方案可展示状态。
                message.citations().stream().map(RagMessageCitationResponse::from).toList(),message.guidePlan().state(),
                // 输出历史方案快照；仅 AVAILABLE 时写入 historical=true，其余保持 null。
                message.guidePlan().snapshot(),"AVAILABLE".equals(message.guidePlan().state())?Boolean.TRUE:null);
    }
}
