package com.example.smartmall.rag.domain;

// 引入 LocalDateTime，提供时间、集合、数值或传输等基础类型。
import java.time.LocalDateTime;
// 引入 List，提供时间、集合、数值或传输等基础类型。
import java.util.List;

// 历史消息展示模型；导购证据必须能与当前消息的引用逐项核对，否则降为不可展示。
public record RagMessageView(
        // 对外消息编号，用于反馈和历史消息定位。
        String messageNo,
        // 会话内消息顺序号，保证历史展示顺序。
        int sequenceNo,
        // 发送者类型，区分用户、助手、客服与系统。
        ChatSenderType senderType,
        // 消息或提示词正文，供对应业务读取。
        String content,
        // 该记录当前业务状态，状态流转由服务层约束。
        ChatMessageStatus status,
        // 记录创建时间。
        LocalDateTime createdAt,
        // 该消息可以展示的来源引用列表。
        List<RagMessageCitation> citations,
        // 经过完整性校验的历史导购方案。
        GuidePlanProjection guidePlan) {

    // 固定引用列表，并核对历史导购方案引用是否完整匹配。
    public RagMessageView {
        // 缺失引用按空列表处理，非空列表复制为不可变集合。
        citations = citations == null ? List.of() : List.copyOf(citations);
        // 没有导购投影时使用 NONE，统一历史展示语义。
        guidePlan = guidePlan==null?GuidePlanProjection.none():guidePlan;
        // 只有声明可展示的导购方案才需要逐个验证推荐依据。
        if("AVAILABLE".equals(guidePlan.state())) {
            // 遍历方案中的每个商品，核对其推荐证据对应的回答引用。
            for(var product:guidePlan.snapshot().products()) {
                // 读取当前商品保存的来源引文和引用序号。
                var evidence=product.recommendation();
                // 有效推荐必须同时匹配引用序号、商品 ID 和引文原文，避免跨商品或错位引用。
                if(evidence!=null && "AVAILABLE".equals(evidence.state()) && citations.stream().noneMatch(c->
                        c.ordinal()==evidence.citationOrdinal() && product.product().id().equals(String.valueOf(c.productId()))
                                && evidence.quote().equals(c.quote()))) {
                    // 任一推荐无法与引用匹配就隐藏整份方案，并停止继续核对。
                    guidePlan=GuidePlanProjection.unavailable();break;
                }
            }
        }
    }
}
