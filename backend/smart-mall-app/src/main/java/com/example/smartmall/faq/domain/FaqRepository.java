package com.example.smartmall.faq.domain;

import java.time.LocalDateTime;

public interface FaqRepository {

    boolean mayManage(long actorId);

    FaqPage findPage(Long productId, String status, int page, int size);

    FaqDetail findDetail(long faqId);

    boolean productExists(long productId);

    FaqDetail create(long faqId, String faqCode, Long productId, String title,
            long faqVersionId, String question, String answer,
            LocalDateTime effectiveFrom, LocalDateTime effectiveTo,
            long actorId, String actorRole, String traceId, LocalDateTime now);

    FaqDetail createDraftVersion(long faqId, int expectedFaqVersion, long faqVersionId,
            String question, String answer, LocalDateTime effectiveFrom,
            LocalDateTime effectiveTo, long actorId, String actorRole,
            String traceId, LocalDateTime now);

    FaqDetail updateDraft(long faqId, long faqVersionId, int expectedFaqVersion,
            String question, String answer, LocalDateTime effectiveFrom,
            LocalDateTime effectiveTo, long actorId, String actorRole,
            String traceId, LocalDateTime now);

    FaqDetail submit(long faqId, long faqVersionId, int expectedFaqVersion,
            long actorId, String actorRole, String traceId, LocalDateTime now);

    FaqApprovalResult approveAndEnqueue(long faqId, long faqVersionId,
            int expectedFaqVersion, long knowledgeSourceId, long knowledgeVersionId,
            long indexJobId, String indexJobNo, byte[] idempotencyKey,
            String inlineContent, byte[] contentHash,
            long actorId, String actorRole, String traceId, LocalDateTime now);
}
