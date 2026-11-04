package com.example.smartmall.rag.application;

import com.example.smartmall.auth.application.AssistantRequestFingerprintService;
import com.example.smartmall.rag.domain.AssistantRequestRateStore;
import com.example.smartmall.shared.error.*;
import com.example.smartmall.shared.model.*;
import com.example.smartmall.shared.security.CurrentPrincipalProvider;
import java.util.Locale;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AssistantRequestRateService implements AssistantRequestRateGate {
    private final AssistantRequestRateLimitsProvider limits;
    private final AssistantRequestRateStore store;
    private final CurrentPrincipalProvider principals;
    private final AssistantRequestFingerprintService fingerprints;
    public AssistantRequestRateService(AssistantRequestRateLimitsProvider limits, AssistantRequestRateStore store,
            CurrentPrincipalProvider principals, AssistantRequestFingerprintService fingerprints) {
        this.limits=limits;this.store=store;this.principals=principals;this.fingerprints=fingerprints;
    }
    @Override
    @Transactional(propagation=Propagation.NEVER)
    public void check(String peerAddress) {
        try {
            var configured=limits.current();
            var actor=principals.current();
            String fingerprint;int maximum;
            if(actor.isPresent()) {
                if(actor.get().userId()<=0)throw new ApiException(ErrorCode.UNAUTHORIZED,"Authentication is required.");
                fingerprint=fingerprints.forUser(actor.get().userId());maximum=configured.userRequestsPerHour();
            } else {
                if(peerAddress==null || !peerAddress.matches("[A-Za-z0-9:.%_-]{1,128}"))throw unavailable();
                fingerprint=fingerprints.forGuestPeer(peerAddress.toLowerCase(Locale.ROOT));maximum=configured.guestRequestsPerHour();
            }
            if(fingerprint==null || !fingerprint.matches("[0-9a-f]{64}"))throw unavailable();
            store.consume(fingerprint,maximum);
        }catch(ApiException failure){throw failure;}
        catch(RuntimeException failure){throw unavailable();}
    }
    private ApiException unavailable(){return new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE,"Assistant request rate control is temporarily unavailable.");}
}
