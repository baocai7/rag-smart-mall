package com.example.smartmall.rag.domain;

import java.time.LocalDateTime;
import java.util.List;

public record RagMessageView(
        String messageNo,
        int sequenceNo,
        ChatSenderType senderType,
        String content,
        ChatMessageStatus status,
        LocalDateTime createdAt,
        List<RagMessageCitation> citations,
        GuidePlanProjection guidePlan) {

    public RagMessageView {
        citations = citations == null ? List.of() : List.copyOf(citations);
        guidePlan = guidePlan==null?GuidePlanProjection.none():guidePlan;
        if("AVAILABLE".equals(guidePlan.state())) {
            for(var product:guidePlan.snapshot().products()) {
                var evidence=product.recommendation();
                if(evidence!=null && "AVAILABLE".equals(evidence.state()) && citations.stream().noneMatch(c->
                        c.ordinal()==evidence.citationOrdinal() && product.product().id().equals(String.valueOf(c.productId()))
                                && evidence.quote().equals(c.quote()))) {
                    guidePlan=GuidePlanProjection.unavailable();break;
                }
            }
        }
    }
}
