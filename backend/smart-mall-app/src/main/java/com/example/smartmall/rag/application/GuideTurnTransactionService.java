package com.example.smartmall.rag.application;

import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.example.smartmall.rag.domain.*;
import com.example.smartmall.shared.error.*;
import com.example.smartmall.shared.security.CurrentPrincipalProvider;
import com.example.smartmall.shared.trace.TraceIdGenerator;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.*;
import java.util.*;
import java.util.concurrent.CancellationException;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.TransactionException;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Internal admission only: never starts generation and never accepts client-supplied slots/rounds. */
@Service
public class GuideTurnTransactionService {
    private final RagConversationRepository sessions;
    private final RagConversationService conversations;
    private final GuideTurnCommitRepository commits;
    private final GuideStateStore states;
    private final GuideTurnProjectionService projections;
    private final GuideStateProperties properties;
    private final ObjectMapper mapper;
    private final TraceIdGenerator ids;
    private final Clock clock;
    private final CurrentPrincipalProvider principals;
    public GuideTurnTransactionService(RagConversationRepository sessions,RagConversationService conversations,
            GuideTurnCommitRepository commits,GuideStateStore states,GuideTurnProjectionService projections,
            GuideStateProperties properties,ObjectMapper mapper,TraceIdGenerator ids,Clock clock,
            CurrentPrincipalProvider principals) {
        this.sessions=sessions;this.conversations=conversations;this.commits=commits;this.states=states;
        this.projections=projections;this.properties=properties;this.mapper=mapper;this.ids=ids;this.clock=clock;
        this.principals=principals;
    }
    // REQUIRES_NEW ensures even an internal caller cannot roll back the SQL intent after projection.
    @Transactional(propagation=Propagation.REQUIRES_NEW, isolation=Isolation.READ_COMMITTED, timeout=10)
    public GuideTurnCommit prepare(String sessionNo,ConversationOwner owner,String requestId,String revision,String message) {
        return prepareInput(sessionNo,owner,requestId,revision,message,null,null);
    }
    @Transactional(propagation=Propagation.REQUIRES_NEW, isolation=Isolation.READ_COMMITTED, timeout=10)
    public GuideTurnCommit prepareChat(String sessionNo,ConversationOwner owner,String requestId,String revision,
            String message,String productId,String constraints) {
        if (productId!=null && !productId.matches("[1-9][0-9]{0,19}") || constraints!=null && constraints.length()>2000) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED,"Invalid guide chat scope.");
        }
        return prepareInput(sessionNo,owner,requestId,revision,message,productId,constraints);
    }
    private GuideTurnCommit prepareInput(String sessionNo,ConversationOwner owner,String requestId,String revision,
            String message,String productId,String constraints) {
        if (owner==null) throw new ApiException(ErrorCode.UNAUTHORIZED,"Conversation ownership is required.");
        if (!GuideProposal.uuid(requestId) || !GuideProposal.uuid(revision) || message==null || message.isBlank() || message.length()>4000) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED,"Invalid guide turn request.");
        }
        String no = parseSessionNo(sessionNo);
        if (owner.isGuest()) {
            return admit(ownedSession(no,owner),owner,requestId,revision,message,productId,constraints);
        }
        long actor;
        ChatSession session;
        try {
            actor = authorize();
            if (owner.userId() == null || actor != owner.userId()) throw denied();
            var found = sessions.findOwnedActiveSessionForUpdate(no,owner,now());
            if (found.isEmpty()) {
                recheck(actor);
                throw sessionNotFound();
            }
            session = found.get();
            recheck(actor);
            projections.reconcile(session,owner);
        } catch (DataAccessException | TransactionException exception) {
            throw prepareUnavailable();
        }
        GuideTurnCommit commit = admit(session,owner,requestId,revision,message,productId,constraints);
        try {
            recheck(actor);
        } catch (DataAccessException | TransactionException exception) {
            throw prepareUnavailable();
        }
        return commit;
    }
    private GuideTurnCommit admit(ChatSession session,ConversationOwner owner,String requestId,String revision,
            String message,String productId,String constraints) {
        String hash=hash(revision,message,productId,constraints);
        var existing=commits.find(session.id(),GuideTurnCommit.ownerHash(owner),requestId);
        if (existing.isPresent()) {
            if (!hash.equals(existing.get().requestHash())) throw conflict("Guide request ID was already used with different input.");
            return existing.get();
        }
        var current=states.read(session.id(),owner);
        if (!revision.equals(current.revision())) throw conflict("Guide state changed; read the current revision.");
        if (current.guideRound()>=properties.maxRounds()) throw conflict("Guide round limit reached; reset is required.");
        var next=new GuideStateSnapshot(UUID.randomUUID().toString(),current.guideRound()+1,current.guideSlots(),true);
        String metadata=encode(Map.of("guideTurnId",requestId,"guideSlots",next.guideSlots(),"guideRound",next.guideRound(),"guideRevision",next.revision()));
        String traceId=ids.next();
        var user=conversations.appendMessage(session.sessionNo(),owner,ChatSenderType.USER,message,
                ChatMessageStatus.COMPLETED,traceId,0,metadata);
        var assistant=conversations.appendPendingAssistant(session.sessionNo(),owner,traceId,metadata);
        var now=now();var expiry=now.plus(properties.stateTtl());
        if (session.expiresAt()!=null && session.expiresAt().isBefore(expiry)) expiry=session.expiresAt();
        var commit=new GuideTurnCommit(IdWorker.getId(),session.id(),requestId,hash,revision,next,
                user.messageNo(),assistant.messageNo(),GuideTurnCommit.ProjectionStatus.PENDING,expiry);
        commits.insert(commit,GuideTurnCommit.ownerHash(owner),now);
        return commit;
    }
    @Transactional(propagation=Propagation.REQUIRES_NEW, isolation=Isolation.READ_COMMITTED, timeout=10)
    public GuideTurnCommit project(String sessionNo,ConversationOwner owner,String requestId) {
        if (owner==null) throw new ApiException(ErrorCode.UNAUTHORIZED,"Conversation ownership is required.");
        if (!GuideProposal.uuid(requestId)) throw new ApiException(ErrorCode.VALIDATION_FAILED,"Invalid guide request ID.");
        String no=parseSessionNo(sessionNo);
        if (owner.isGuest()) {
            return finish(ownedSession(no,owner),owner,requestId);
        }
        long actor;
        ChatSession session;
        try {
            actor=authorize();
            if (owner.userId()==null || actor!=owner.userId()) throw denied();
            var found=sessions.findOwnedActiveSessionForUpdate(no,owner,now());
            if (found.isEmpty()) {
                recheck(actor);
                throw sessionNotFound();
            }
            session=found.get();
            recheck(actor);
        } catch (DataAccessException | TransactionException exception) {
            throw projectUnavailable();
        }
        GuideTurnCommit commit=finish(session,owner,requestId);
        try {
            recheck(actor);
        } catch (DataAccessException | TransactionException exception) {
            throw projectUnavailable();
        }
        return commit;
    }
    private GuideTurnCommit finish(ChatSession session,ConversationOwner owner,String requestId) {
        projections.reconcile(session,owner);
        return commits.find(session.id(),GuideTurnCommit.ownerHash(owner),requestId)
                .orElseThrow(()->new ApiException(ErrorCode.RESOURCE_NOT_FOUND,"Guide turn was not found."));
    }

    /** STREAMING is a durable, non-reclaimable generation claim, committed before queueing/provider access. */
    @Transactional(propagation=Propagation.REQUIRES_NEW, isolation=Isolation.READ_COMMITTED, timeout=10)
    public GenerationStart claimGeneration(String sessionNo,ConversationOwner owner,String requestId) {
        if (owner==null) throw new ApiException(ErrorCode.UNAUTHORIZED,"Conversation ownership is required.");
        if (!GuideProposal.uuid(requestId)) throw new ApiException(ErrorCode.VALIDATION_FAILED,"Invalid guide request ID.");
        String no=parseSessionNo(sessionNo);
        if (owner.isGuest()) {
            return claim(ownedSession(no,owner),owner,requestId);
        }
        long actor;
        ChatSession session;
        try {
            actor=authorize();
            if (owner.userId()==null || actor!=owner.userId()) throw denied();
            var found=sessions.findOwnedActiveSessionForUpdate(no,owner,now());
            if (found.isEmpty()) {
                recheck(actor);
                throw sessionNotFound();
            }
            session=found.get();
            recheck(actor);
            projections.reconcile(session,owner);
            recheck(actor);
        } catch (DataAccessException | TransactionException exception) {
            throw claimUnavailable();
        }
        GenerationStart start=claim(session,owner,requestId);
        try {
            recheck(actor);
        } catch (DataAccessException | TransactionException exception) {
            throw claimUnavailable();
        }
        return start;
    }
    private GenerationStart claim(ChatSession session,ConversationOwner owner,String requestId) {
        var commit=commits.find(session.id(),GuideTurnCommit.ownerHash(owner),requestId)
                .orElseThrow(()->new ApiException(ErrorCode.RESOURCE_NOT_FOUND,"Guide turn was not found."));
        var assistant=sessions.findGuideAssistant(session.id(),commit.assistantMessageNo())
                .orElseThrow(()->conflict("Guide assistant message was not found."));
        if (assistant.status()!=ChatMessageStatus.PENDING) return new GenerationStart(assistant,false);
        if (!current(commit,owner)) throw conflict("Guide turn no longer matches the current state.");
        conversations.transitionAssistantMessage(assistant.messageNo(),ChatMessageStatus.PENDING,ChatMessageStatus.STREAMING,"",0,null);
        return new GenerationStart(assistant,true);
    }
    /** Used immediately before generation and again inside the atomic answer completion transaction. */
    @Transactional
    public void checkGeneration(ChatMessage assistant,ConversationOwner owner,String requestId) {
        var session=sessions.findOwnedActiveSessionForUpdate(assistant.sessionId(),owner,now())
                .orElseThrow(()->new CancellationException("Guide conversation ownership changed."));
        projections.reconcile(session,owner);
        var commit=commits.find(session.id(),GuideTurnCommit.ownerHash(owner),requestId)
                .orElseThrow(()->new CancellationException("Guide turn ownership changed."));
        if (!commit.assistantMessageNo().equals(assistant.messageNo()) || !current(commit,owner)
                || sessions.findGuideAssistant(session.id(),assistant.messageNo()).map(ChatMessage::status)
                        .orElse(null)!=ChatMessageStatus.STREAMING) throw new CancellationException("Guide turn state changed.");
    }
    @Transactional
    public GuideStateSnapshot generatingSnapshot(ChatMessage assistant,ConversationOwner owner,String requestId) {
        checkGeneration(assistant,owner,requestId);
        return commits.find(assistant.sessionId(),GuideTurnCommit.ownerHash(owner),requestId).orElseThrow().snapshot();
    }
    private boolean current(GuideTurnCommit commit,ConversationOwner owner) {
        if (commit.projectionStatus()!=GuideTurnCommit.ProjectionStatus.APPLIED || !commit.expiresAt().isAfter(now())) return false;
        var state=states.read(commit.sessionId(),owner);var expected=commit.snapshot();
        return Objects.equals(state.revision(),expected.revision()) && state.guideRound()==expected.guideRound()
                && mapper.valueToTree(state.guideSlots()).equals(mapper.valueToTree(expected.guideSlots()));
    }
    public record GenerationStart(ChatMessage assistant,boolean claimed) { }
    private ChatSession owned(String value,ConversationOwner owner) {
        if (owner==null) throw new ApiException(ErrorCode.UNAUTHORIZED,"Conversation ownership is required.");
        return ownedSession(parseSessionNo(value),owner);
    }
    private ChatSession ownedSession(String no,ConversationOwner owner) {
        return sessions.findOwnedActiveSessionForUpdate(no,owner,now())
                .orElseThrow(this::sessionNotFound);
    }
    private String parseSessionNo(String value) {
        String no=value==null?"":value.strip().toUpperCase(Locale.ROOT);
        if (!no.matches("[0-9A-HJKMNP-TV-Z]{26}")) throw new ApiException(ErrorCode.VALIDATION_FAILED,"Invalid sessionId.");
        return no;
    }
    private long authorize() {
        long actor = principals.current().filter(principal -> principal.userId() > 0)
                .orElseThrow(() -> new ApiException(ErrorCode.UNAUTHORIZED, "Authentication is required."))
                .userId();
        try {
            if (!sessions.canManageOwnSession(actor)) throw denied();
            return actor;
        } catch (DataAccessException exception) {
            throw new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE,
                    "Assistant session permission is currently unavailable.");
        }
    }
    private void recheck(long actor) {
        if (authorize() != actor) throw denied();
    }
    private ApiException denied() {
        return new ApiException(ErrorCode.ACCESS_DENIED,
                "Current customer assistant session permission is required.");
    }
    private ApiException sessionNotFound() {
        return new ApiException(ErrorCode.RESOURCE_NOT_FOUND,"Conversation session was not found.");
    }
    private ApiException prepareUnavailable() {
        return new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE,
                "Guide turn prepare is currently unavailable.");
    }
    private ApiException claimUnavailable() {
        return new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE,
                "Guide generation claim is currently unavailable.");
    }
    private ApiException projectUnavailable() {
        return new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE,
                "Guide turn project is currently unavailable.");
    }
    private String hash(String revision,String message,String productId,String constraints) {
        // Preserve the V16 internal null-scope encoding; non-null chat scope is part of idempotency too.
        Object input=productId==null && constraints==null ? List.of(revision,message) : Arrays.asList(revision,message,productId,constraints);
        try { return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(encode(input).getBytes(StandardCharsets.UTF_8))); }
        catch (java.security.NoSuchAlgorithmException ex) { throw new IllegalStateException("SHA-256 is required."); }
    }
    private String encode(Object value) {
        try { return mapper.writeValueAsString(value); }
        catch (com.fasterxml.jackson.core.JsonProcessingException ex) { throw new IllegalStateException("Cannot encode guide turn."); }
    }
    private LocalDateTime now() { return LocalDateTime.ofInstant(clock.instant(),ZoneOffset.UTC); }
    private ApiException conflict(String message) { return new ApiException(ErrorCode.STATE_CONFLICT,message); }
}
