package com.example.smartmall.rag.api;

import com.example.smartmall.rag.application.RagChatStreamService;
import com.example.smartmall.shared.api.ApiPaths;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

/** Public guest-or-user entry point for the assistant stream. */
@RestController
@RequestMapping(ApiPaths.BASE + "/assistant")
public class RagChatController {

    private final RagChatStreamService chatStreamService;

    public RagChatController(RagChatStreamService chatStreamService) {
        this.chatStreamService = chatStreamService;
    }

    @PostMapping(value = "/chat/stream", consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter stream(@Valid @RequestBody ChatStreamRequest request,
            HttpServletRequest httpRequest, HttpServletResponse httpResponse) {
        return chatStreamService.open(request, httpRequest, httpResponse);
    }
}
