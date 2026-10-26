package com.example.smartmall.rag.application;

import com.example.smartmall.bootstrap.security.CorsProperties;
import com.example.smartmall.rag.api.ChatStreamRequest;
import com.example.smartmall.shared.error.*;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.stereotype.Service;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

/** Optional guide admission on the existing chat transport; duplicate admission never starts another worker. */
@Service
public class GuideChatStreamService {
    private final RagConversationOwnerResolver owners;
    private final CorsProperties cors;
    private final GuideTurnCommitService commits;
    private final GuideTurnTransactionService transactions;
    private final RagChatStreamService streams;
    public GuideChatStreamService(RagConversationOwnerResolver owners,CorsProperties cors,GuideTurnCommitService commits,
            GuideTurnTransactionService transactions,RagChatStreamService streams) {
        this.owners=owners;this.cors=cors;this.commits=commits;this.transactions=transactions;this.streams=streams;
    }
    public SseEmitter open(ChatStreamRequest request,HttpServletRequest httpRequest,HttpServletResponse response) {
        var owner=owners.resolveExisting(httpRequest);
        String origin=httpRequest.getHeader("Origin");
        if (owner.isGuest() && (origin==null || !cors.allowedOrigins().contains(origin))) {
            throw new ApiException(ErrorCode.ACCESS_DENIED,"A trusted Origin is required for guest guide writes.");
        }
        var guide=request.guideTurn();
        if (guide==null) throw new ApiException(ErrorCode.VALIDATION_FAILED,"guideTurn is required.");
        commits.commitChat(request.sessionId(),owner,guide.requestId(),guide.expectedRevision(),request.message(),request.productId(),request.constraints());
        var start=transactions.claimGeneration(request.sessionId(),owner,guide.requestId());
        var assistant=start.assistant();
        response.setHeader("Cache-Control","no-store");
        response.setHeader("X-Assistant-Message-Id",assistant.messageNo());
        response.setHeader("X-Assistant-Trace-Id",assistant.traceId());
        if (!start.claimed()) return streams.replayAdmitted(assistant.traceId(),owner);
        return streams.openAdmitted(request,owner,assistant,
                ()->transactions.checkGeneration(assistant,owner,guide.requestId()));
    }
}
