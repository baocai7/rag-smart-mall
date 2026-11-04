package com.example.smartmall.knowledge.application;

import com.example.smartmall.knowledge.domain.KnowledgeManagementAccess;
import com.example.smartmall.shared.error.*;
import com.example.smartmall.shared.security.CurrentPrincipalProvider;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.TransactionException;

@Service
public class KnowledgeManagementAuthorization {
    private final KnowledgeManagementAccess access;
    private final CurrentPrincipalProvider principals;
    public KnowledgeManagementAuthorization(KnowledgeManagementAccess access, CurrentPrincipalProvider principals) {
        this.access=access;this.principals=principals;
    }
    public Manager requireManager() {
        long actor=principals.current().filter(p -> p.userId()>0)
                .orElseThrow(() -> new ApiException(ErrorCode.UNAUTHORIZED,"Authentication is required.")).userId();
        try {
            String role=access.currentManagerRole(actor);
            if(role==null)throw denied();
            return new Manager(actor,role);
        } catch(DataAccessException | TransactionException exception) {throw unavailable();}
    }
    public Manager recheck(Manager admitted) {
        Manager current=requireManager();
        if(current.userId()!=admitted.userId())throw denied();
        return current;
    }
    static ApiException unavailable() {return new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE,"Knowledge management is currently unavailable.");}
    private ApiException denied() {return new ApiException(ErrorCode.ACCESS_DENIED,"Current knowledge management permission is required.");}
    public record Manager(long userId,String role) {}
}
