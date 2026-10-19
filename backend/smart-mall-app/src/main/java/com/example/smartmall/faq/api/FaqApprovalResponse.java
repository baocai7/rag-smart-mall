package com.example.smartmall.faq.api;

import com.example.smartmall.faq.domain.FaqApprovalResult;

public record FaqApprovalResponse(
        FaqDetailResponse faq,
        String knowledgeSourceId,
        String knowledgeVersionId,
        String indexJobId,
        String indexJobNo) {

    static FaqApprovalResponse from(FaqApprovalResult value) {
        return new FaqApprovalResponse(FaqDetailResponse.from(value.detail()),
                Long.toUnsignedString(value.knowledgeSourceId()),
                Long.toUnsignedString(value.knowledgeVersionId()),
                Long.toUnsignedString(value.indexJobId()), value.indexJobNo());
    }
}
