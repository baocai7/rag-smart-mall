package com.example.smartmall.rag.application;

import com.example.smartmall.rag.domain.ConversationOwner;
import com.example.smartmall.shared.error.ApiException;
import com.example.smartmall.shared.error.ErrorCode;
import com.example.smartmall.shared.security.CurrentPrincipalProvider;
import org.springframework.stereotype.Component;

/** Converts the authenticated application principal into the RAG ownership proof. */
@Component
public class RagConversationOwnerResolver {

    private final CurrentPrincipalProvider principalProvider;

    public RagConversationOwnerResolver(CurrentPrincipalProvider principalProvider) {
        this.principalProvider = principalProvider;
    }

    public ConversationOwner requireAuthenticatedOwner() {
        return principalProvider.current()
                .map(principal -> new ConversationOwner(principal.userId(), null))
                .orElseThrow(() -> new ApiException(ErrorCode.UNAUTHORIZED,
                        "Authentication is required for a persistent assistant session."));
    }
}
