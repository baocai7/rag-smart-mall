package com.example.smartmall.rag.api;

import com.example.smartmall.rag.domain.RagMessageView;
import com.example.smartmall.rag.domain.GuidePlanSnapshot;
import java.util.List;

public record RagMessageResponse(
        String messageId,
        int sequenceNo,
        String senderType,
        String content,
        String status,
        String createdAt,
        List<RagMessageCitationResponse> citations,
        String guidePlanState,
        GuidePlanSnapshot guidePlan,
        Boolean guidePlanHistorical) {

    public static RagMessageResponse from(RagMessageView message) {
        return new RagMessageResponse(message.messageNo(), message.sequenceNo(), message.senderType().name(),
                message.content(), message.status().name(), message.createdAt().toString(),
                message.citations().stream().map(RagMessageCitationResponse::from).toList(),message.guidePlan().state(),
                message.guidePlan().snapshot(),"AVAILABLE".equals(message.guidePlan().state())?Boolean.TRUE:null);
    }
}
