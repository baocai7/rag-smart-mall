package com.example.smartmall.file.application;

import com.example.smartmall.file.domain.ObjectStorage;
import com.example.smartmall.file.domain.PrivateObjectPresence;
import com.example.smartmall.shared.error.*;
import java.util.function.Supplier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;
import com.example.smartmall.file.application.KnowledgeUploadCleanupTransactions.*;

@Service
public class KnowledgeUploadCleanupService {
    private static final Logger LOG=LoggerFactory.getLogger(KnowledgeUploadCleanupService.class);
    private final KnowledgeUploadCleanupTransactions transactions;
    private final PrivateObjectPresence presence;
    private final ObjectStorage storage;
    public KnowledgeUploadCleanupService(KnowledgeUploadCleanupTransactions transactions,PrivateObjectPresence presence,ObjectStorage storage){this.transactions=transactions;this.presence=presence;this.storage=storage;}
    @Transactional(propagation=Propagation.NEVER)
    public View cleanup(long fileId,String fingerprint,Supplier<Actor> authority,String trace){
        Claim claim;
        try{claim=transactions.claim(fileId,fingerprint,authority,trace);}catch(RuntimeException failure){throw safe(failure);}
        if(claim.completed()!=null)return claim.completed();
        boolean issued=false,returned=false,finalizing=false;
        try{
            if(!observe(claim,authority)){finalizing=true;return transactions.complete(claim,"ABSENT_CONFIRMED",authority,trace);}
            if(!transactions.reserveDelete(claim,authority,trace))throw new ApiException(ErrorCode.STATE_CONFLICT,"Deletion budget is exhausted; only an absent object can be confirmed.");
            Address address=transactions.validate(claim,authority);issued=true;
            storage.delete(address.bucket(),address.key());returned=true;
            if(observe(claim,authority))throw unavailable();
            finalizing=true;return transactions.complete(claim,"DELETE_CONFIRMED",authority,trace);
        }catch(RuntimeException failure){
            try{View completed=transactions.completedIfRecorded(claim,authority);if(completed!=null)return completed;}catch(RuntimeException recovery){if(denied(recovery))failure=recovery;}
            if(issued&&!finalizing){try{if(!observe(claim,authority))return transactions.complete(claim,returned?"DELETE_CONFIRMED":"ABSENT_CONFIRMED",authority,trace);}catch(RuntimeException ignored){}}
            try{View completed=transactions.completedIfRecorded(claim,authority);if(completed!=null)return completed;}catch(RuntimeException recovery){if(denied(recovery))failure=recovery;}
            try{transactions.defer(claim,code(failure),trace);}catch(RuntimeException releaseFailure){LOG.warn("knowledge_cleanup_release_pending taskId={} type={}",claim.taskId(),releaseFailure.getClass().getSimpleName());}
            throw safe(failure);
        }
    }
    private boolean observe(Claim claim,Supplier<Actor> authority){Address address=transactions.validate(claim,authority);return presence.exists(address.bucket(),address.key());}
    private boolean denied(RuntimeException failure){return failure instanceof ApiException api&&(api.errorCode()==ErrorCode.ACCESS_DENIED||api.errorCode()==ErrorCode.UNAUTHORIZED);}
    private String code(RuntimeException failure){if(failure instanceof ApiException api){if(api.errorCode()==ErrorCode.ACCESS_DENIED||api.errorCode()==ErrorCode.UNAUTHORIZED)return "ACCESS_DENIED";if(api.errorCode()==ErrorCode.STATE_CONFLICT||api.errorCode()==ErrorCode.RESOURCE_NOT_FOUND)return "STATE_CONFLICT";}return "DEPENDENCY_UNAVAILABLE";}
    private RuntimeException safe(RuntimeException failure){return failure instanceof ApiException api&&api.errorCode()!=ErrorCode.DEPENDENCY_UNAVAILABLE?api:unavailable();}
    private ApiException unavailable(){return new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE,"Knowledge upload cleanup is currently unavailable.");}
}
