package com.example.smartmall.shared.indexing;

import java.util.List;

/** Framework-neutral port used by knowledge workers to submit verified index documents. */
public interface KnowledgeIndexWritePort {

    KnowledgeIndexWriteResult writeAndVerifyKnowledge(List<KnowledgeIndexWriteRequest> documents);
}
