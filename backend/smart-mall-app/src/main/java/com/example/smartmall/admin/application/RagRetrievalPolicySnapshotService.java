package com.example.smartmall.admin.application;

import com.example.smartmall.admin.domain.AnswerCitationSettingsRepository;
import com.example.smartmall.shared.error.*;
import com.example.smartmall.shared.model.*;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;

@Service
public class RagRetrievalPolicySnapshotService implements RagRetrievalPolicyProvider {
    private final KnowledgeRetrievalSettingsService retrieval;
    private final AnswerCitationSettingsRepository citations;
    private final AnswerCitationSettingsService citationDecoder;
    public RagRetrievalPolicySnapshotService(KnowledgeRetrievalSettingsService retrieval,
            AnswerCitationSettingsRepository citations,AnswerCitationSettingsService citationDecoder) {
        this.retrieval=retrieval;this.citations=citations;this.citationDecoder=citationDecoder;
    }
    @Override
    @Transactional(readOnly=true,propagation=Propagation.REQUIRES_NEW,isolation=Isolation.READ_COMMITTED,timeout=5)
    public RagRetrievalPolicy current() {
        try {
            var first=retrieval.observe();var citation=citations.active();
            var policy=new RagRetrievalPolicy(citationDecoder.decodeCurrent(citation),retrieval.decodeCurrent(first));
            var last=retrieval.observe();var latestCitation=citations.active();
            if(!first.equals(last) || !citation.equals(latestCitation)) {
                throw new ApiException(ErrorCode.STATE_CONFLICT,"Retrieval policy changed while being read; retry with a new answer.");
            }
            return policy;
        }catch(DataAccessException ex){throw new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE,"Retrieval policy is temporarily unavailable.");}
    }
}
