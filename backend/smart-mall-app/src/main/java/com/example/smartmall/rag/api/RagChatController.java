package com.example.smartmall.rag.api;

import com.example.smartmall.rag.application.RagChatStreamService;
import com.example.smartmall.rag.application.RagConversationOwnerResolver;
import com.example.smartmall.rag.application.GuideChatStreamService;
import com.example.smartmall.shared.api.ApiPaths;
import com.example.smartmall.shared.model.AssistantEntryGate;
import com.example.smartmall.shared.model.AssistantRequestRateGate;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

/** Public guest-or-user entry point for the assistant stream. */
@RestController
@RequestMapping(ApiPaths.BASE + "/assistant")
public class RagChatController {

    private final RagChatStreamService chatStreamService;
    private final RagConversationOwnerResolver ownerResolver;
    private final GuideChatStreamService guideStreams;
    private final AssistantEntryGate entries;
    private final AssistantRequestRateGate rates;

    public RagChatController(RagChatStreamService chatStreamService,
            RagConversationOwnerResolver ownerResolver,GuideChatStreamService guideStreams) {
        this(chatStreamService,ownerResolver,guideStreams,AssistantEntryGate.allowAll());
    }

    public RagChatController(RagChatStreamService chatStreamService,
            RagConversationOwnerResolver ownerResolver,GuideChatStreamService guideStreams,AssistantEntryGate entries) {
        this(chatStreamService,ownerResolver,guideStreams,entries,AssistantRequestRateGate.allowAll());
    }

    @org.springframework.beans.factory.annotation.Autowired
    public RagChatController(RagChatStreamService chatStreamService,
            RagConversationOwnerResolver ownerResolver,GuideChatStreamService guideStreams,AssistantEntryGate entries,
            AssistantRequestRateGate rates) {
        this.chatStreamService = chatStreamService;
        this.ownerResolver = ownerResolver;
        this.guideStreams = guideStreams;
        this.entries = entries;
        this.rates = rates;
    }

    @PostMapping(value = "/chat/stream", consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter stream(@Valid @RequestBody ChatStreamRequest request,
            HttpServletRequest httpRequest, HttpServletResponse httpResponse) {
        entries.check(request.guideTurn()!=null);
        rates.check(httpRequest.getRemoteAddr());
        return request.guideTurn()==null ? chatStreamService.open(request, httpRequest, httpResponse)
                : guideStreams.open(request,httpRequest,httpResponse);
    }

    @GetMapping(value = "/chat/stream/{traceId}/replay", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter replay(@PathVariable String traceId,
            @RequestHeader(value = "Last-Event-ID", required = false) String lastEventId,
            HttpServletRequest httpRequest) {
        return chatStreamService.replay(traceId, lastEventId,
                ownerResolver.resolveExisting(httpRequest));
    }
}
