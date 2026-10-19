package com.example.smartmall.faq.domain;

public record FaqApprovalResult(
        FaqDetail detail,
        long knowledgeSourceId,
        long knowledgeVersionId,
        long indexJobId,
        String indexJobNo) {
}
