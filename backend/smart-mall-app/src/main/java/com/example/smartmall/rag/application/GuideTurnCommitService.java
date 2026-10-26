package com.example.smartmall.rag.application;

import com.example.smartmall.rag.domain.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** A retry uses the same request ID and exact input; committing does not itself grant generation ownership. */
@Service
public class GuideTurnCommitService {
    private final GuideTurnTransactionService transactions;
    public GuideTurnCommitService(GuideTurnTransactionService transactions) { this.transactions=transactions; }
    @Transactional(propagation=Propagation.NEVER)
    public GuideTurnCommit commit(String sessionNo,ConversationOwner owner,String requestId,String revision,String message) {
        transactions.prepare(sessionNo,owner,requestId,revision,message);
        return transactions.project(sessionNo,owner,requestId);
    }
    @Transactional(propagation=Propagation.NEVER)
    public GuideTurnCommit commitChat(String sessionNo,ConversationOwner owner,String requestId,String revision,
            String message,String productId,String constraints) {
        transactions.prepareChat(sessionNo,owner,requestId,revision,message,productId,constraints);
        return transactions.project(sessionNo,owner,requestId);
    }
}
