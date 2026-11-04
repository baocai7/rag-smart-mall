package com.example.smartmall.knowledge.application;

import com.example.smartmall.file.application.KnowledgeUploadCleanupService;
import com.example.smartmall.file.application.KnowledgeUploadCleanupTransactions;
import com.example.smartmall.file.application.KnowledgeUploadCleanupTransactions.*;
import com.example.smartmall.shared.trace.TraceContext;
import com.example.smartmall.shared.trace.TraceIdGenerator;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.TransactionException;
import org.springframework.transaction.annotation.*;

@Service
public class OwnedKnowledgeUploadCleanupService {
    private final KnowledgeManagementAuthorization authorization;
    private final KnowledgeUploadCleanupTransactions transactions;
    private final KnowledgeUploadCleanupService cleanup;
    private final TraceIdGenerator traces;
    public OwnedKnowledgeUploadCleanupService(KnowledgeManagementAuthorization authorization,KnowledgeUploadCleanupTransactions transactions,
            KnowledgeUploadCleanupService cleanup,TraceIdGenerator traces){this.authorization=authorization;this.transactions=transactions;this.cleanup=cleanup;this.traces=traces;}
    public Page list(Long cursor,int limit){try{return transactions.list(cursor,limit,this::actor);}catch(DataAccessException|TransactionException failure){throw KnowledgeManagementAuthorization.unavailable();}}
    public View detail(long fileId){try{return transactions.detail(fileId,this::actor);}catch(DataAccessException|TransactionException failure){throw KnowledgeManagementAuthorization.unavailable();}}
    @Transactional(propagation=Propagation.NEVER)
    public View cleanup(long fileId,String fingerprint){return cleanup.cleanup(fileId,fingerprint,this::actor,TraceContext.currentTraceId().orElseGet(traces::next));}
    private Actor actor(){var manager=authorization.requireManager();return new Actor(manager.userId(),manager.role());}
}
