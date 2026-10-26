package com.example.smartmall.rag.application;

import com.example.smartmall.rag.domain.ConversationOwner;
import com.example.smartmall.rag.domain.GuideSlots;
import com.example.smartmall.shared.error.ApiException;
import com.example.smartmall.shared.error.ErrorCode;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class GuideProposalService {
    private final GuideSlotMappingService mapping;
    private final GuideSlotIncrementalMappingService incremental;
    private final GuideProposalTransactionService transactions;
    public GuideProposalService(GuideSlotMappingService mapping,GuideSlotIncrementalMappingService incremental,GuideProposalTransactionService transactions) {
        this.mapping=mapping;this.incremental=incremental;this.transactions=transactions;
    }
    @Transactional(propagation=Propagation.NEVER)
    public Preview preview(String sessionNo,ConversationOwner owner,String revision,String message) {
        return preview(sessionNo,owner,revision,message,"REPLACE");
    }
    @Transactional(propagation=Propagation.NEVER)
    public Preview preview(String sessionNo,ConversationOwner owner,String revision,String message,String updateMode) {
        if(updateMode==null)updateMode="REPLACE";
        if(!java.util.Set.of("REPLACE","MERGE").contains(updateMode))throw new ApiException(ErrorCode.VALIDATION_FAILED,"updateMode must be REPLACE or MERGE.");
        if (message==null || message.isBlank() || message.length()>2000) throw new ApiException(ErrorCode.VALIDATION_FAILED,"message must contain 1 to 2000 characters.");
        // Release the initial owner lock before the provider call, then check current ownership/revision again.
        GuideSlotMappingService.Result mapped;
        if("MERGE".equals(updateMode)){
            var base=transactions.snapshot(sessionNo,owner,revision);
            mapped=incremental.propose(message,base.guideSlots());
        }else{
            transactions.check(sessionNo,owner,revision);
            mapped=mapping.propose(message);
        }
        if (!"REVIEW_REQUIRED".equals(mapped.outcome())) {
            transactions.check(sessionNo,owner,revision);
            return new Preview("SEARCH_FALLBACK",mapped.reason(),null,null,null,0,false,mapped.promptVersionId(),mapped.promptVersion(),updateMode,mapped.proposalSource());
        }
        var issued=transactions.issue(sessionNo,owner,revision,mapped);var proposal=issued.proposal();
        return new Preview("REVIEW_REQUIRED",null,proposal.token(),proposal.expectedRevision(),proposal.slots(),
                issued.expiresInMillis(),true,proposal.promptVersionId(),proposal.promptVersion(),updateMode,proposal.source());
    }
    public record Preview(String outcome,String reason,String proposalToken,String expectedRevision,GuideSlots proposedSlots,
            long expiresInMillis,boolean requiresConfirmation,Long promptVersionId,Integer promptVersion,String updateMode,String proposalSource) { }
}
