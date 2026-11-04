package com.example.smartmall.knowledge.application;

import com.example.smartmall.knowledge.domain.*;
import com.example.smartmall.shared.error.*;
import com.example.smartmall.shared.security.CurrentPrincipal;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.TransactionException;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class KnowledgeVersionActionReceiptService {
    private final KnowledgeVersionLifecycleRepository publishers;
    private final KnowledgeVersionActionReceiptRepository receipts;

    public KnowledgeVersionActionReceiptService(KnowledgeVersionLifecycleRepository publishers,
            KnowledgeVersionActionReceiptRepository receipts) {
        this.publishers = publishers;
        this.receipts = receipts;
    }

    @Transactional(propagation = Propagation.NEVER)
    public KnowledgeVersionActionObservation observe(CurrentPrincipal actor, KnowledgeVersionActionConsent consent) {
        if (actor == null || actor.userId() <= 0) {
            throw new ApiException(ErrorCode.UNAUTHORIZED, "Authentication is required.");
        }
        if (consent == null) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED, "The original confirmed action payload is required.");
        }
        try {
            authorize(actor.userId());
            KnowledgeVersionActionObservation observation;
            try {
                observation = receipts.observe(actor.userId(), consent);
            } catch (ApiException missing) {
                if (missing.errorCode() != ErrorCode.RESOURCE_NOT_FOUND) {
                    throw missing;
                }
                authorize(actor.userId());
                throw missing;
            }
            authorize(actor.userId());
            return observation;
        } catch (DataAccessException | TransactionException failure) {
            throw new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE, "Knowledge action result verification is currently unavailable.");
        }
    }

    private void authorize(long actorId) {
        if (publishers.currentPublisherRole(actorId) == null) {
            throw new ApiException(ErrorCode.ACCESS_DENIED, "Current knowledge publication permission is required.");
        }
    }
}
