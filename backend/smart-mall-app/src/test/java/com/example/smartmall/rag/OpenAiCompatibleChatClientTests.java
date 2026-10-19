package com.example.smartmall.rag;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.example.smartmall.rag.domain.ChatClient;
import com.example.smartmall.rag.domain.ChatProviderQuotaExhaustedException;
import com.example.smartmall.rag.domain.ChatProviderUnavailableException;
import com.example.smartmall.rag.infrastructure.ChatProperties;
import com.example.smartmall.rag.infrastructure.OpenAiCompatibleChatClient;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;

class OpenAiCompatibleChatClientTests {

    private static final String KEY = "chat-adapter-test-placeholder";
    private final ObjectMapper mapper = new ObjectMapper();
    private final HttpClient transport = mock(HttpClient.class);
    private final ChatClient.ChatRequest request = new ChatClient.ChatRequest(
            List.of(new ChatClient.Message("system", "只回答事实"),
                    new ChatClient.Message("user", "推荐一个商品")), 64, 0);

    @Test
    void sendsSafeCompletionPayloadAndParsesUsage() throws Exception {
        respond(200, "{\"choices\":[{\"message\":{\"content\":\"回答\"},"
                + "\"finish_reason\":\"stop\"}],\"usage\":{\"prompt_tokens\":3,"
                + "\"completion_tokens\":2,\"total_tokens\":5}}");

        ChatClient.ChatCompletion completion = client("https://provider.example/v1", 0).complete(request);

        assertEquals("回答", completion.text());
        assertEquals("stop", completion.finishReason());
        assertEquals(new ChatClient.Usage(3, 2, 5), completion.usage());
        ArgumentCaptor<HttpRequest> capture = ArgumentCaptor.forClass(HttpRequest.class);
        verify(transport).send(capture.capture(), any());
        HttpRequest sent = capture.getValue();
        assertEquals("/v1/chat/completions", sent.uri().getPath());
        assertEquals("Bearer " + KEY, sent.headers().firstValue("Authorization").orElseThrow());
        JsonNode body = readBody(sent);
        assertEquals("qwen-test", body.path("model").textValue());
        assertFalse(body.path("stream").booleanValue());
        assertEquals(64, body.path("max_tokens").intValue());
        assertEquals("推荐一个商品", body.path("messages").get(1).path("content").textValue());
    }

    @Test
    void streamConsumesOnlySseDataAndRequiresDoneMarker() throws Exception {
        doReturn(streamResponse(200, Stream.of(
                "event: message", "data: {\"choices\":[{\"delta\":{\"content\":\"你\"}}]}",
                "data: {\"choices\":[{\"delta\":{\"content\":\"好\"},\"finish_reason\":\"stop\"}]}",
                "data: [DONE]"))).when(transport).send(any(), any());
        List<ChatClient.ChatDelta> deltas = new ArrayList<>();

        client("https://provider.example/v1", 0).stream(request, deltas::add);

        assertEquals(List.of("你", "好", ""), deltas.stream().map(ChatClient.ChatDelta::text).toList());
        assertTrue(deltas.get(2).done());
        verify(transport).send(any(), any());
    }

    @Test
    void streamWithoutDoneIsUnavailableAndDoesNotExposeBody() throws Exception {
        doReturn(streamResponse(200, Stream.of(
                "data: {\"choices\":[{\"delta\":{\"content\":\"secret-body\"}}]}")))
                .when(transport).send(any(), any());
        ChatProviderUnavailableException failure = assertThrows(ChatProviderUnavailableException.class,
                () -> client("https://provider.example/v1", 0).stream(request, delta -> { }));
        assertFalse(failure.toString().contains("secret-body"));
    }

    @ParameterizedTest
    @ValueSource(ints = {429, 500, 503})
    void retriesTransientCompletionResponses(int status) throws Exception {
        doReturn(response(status, "sensitive provider details"),
                response(200, "{\"choices\":[{\"message\":{\"content\":\"ok\"}}]}"))
                .when(transport).send(any(), any());

        assertEquals("ok", client("https://provider.example/v1", 1).complete(request).text());
        verify(transport, times(2)).send(any(), any());
    }

    @Test
    void quotaResponseIsTypedWithoutRetainingProviderBody() throws Exception {
        respond(400, "{\"error\":{\"code\":\"AllocationQuota.FreeTierOnly\","
                + "\"message\":\"sensitive\"}}");

        ChatProviderQuotaExhaustedException failure = assertThrows(ChatProviderQuotaExhaustedException.class,
                () -> client("https://provider.example/v1", 2).complete(request));
        assertFalse(failure.toString().contains("sensitive"));
        verify(transport, times(1)).send(any(), any());
    }

    @Test
    void malformedSuccessIsRejectedWithoutRawBody() throws Exception {
        respond(200, "invalid sensitive provider body");
        RuntimeException failure = assertThrows(RuntimeException.class,
                () -> client("https://provider.example/v1", 2).complete(request));
        assertFalse(failure.toString().contains("sensitive"));
        verify(transport, times(1)).send(any(), any());
    }

    @Test
    void transportFailuresAreBoundedAndDoNotLeakCause() throws Exception {
        when(transport.send(any(), any())).thenThrow(new IOException("sensitive transport detail"));
        RuntimeException failure = assertThrows(RuntimeException.class,
                () -> client("https://provider.example/v1", 2).complete(request));
        assertFalse(failure.toString().contains("sensitive"));
        verify(transport, times(3)).send(any(), any());
    }

    @Test
    void timeoutRetriesThenRecovers() throws Exception {
        when(transport.send(any(), any())).thenThrow(new HttpTimeoutException("secret timeout"))
                .thenAnswer(invocation -> response(200, "{\"choices\":[{\"message\":{\"content\":\"ok\"}}]}"));
        assertEquals("ok", client("https://provider.example/v1", 1).complete(request).text());
        verify(transport, times(2)).send(any(), any());
    }

    @ParameterizedTest
    @ValueSource(strings = {"http://provider.example/v1", "ftp://provider.example/v1",
            "https://user:password@provider.example/v1", "https://provider.example/v1?key=secret",
            "https://provider.example/v1#fragment", "not a URL"})
    void rejectsUnsafeBaseUrlsBeforeSendingCredentials(String baseUrl) {
        RuntimeException failure = assertThrows(RuntimeException.class,
                () -> client(baseUrl, 0).complete(request));
        assertFalse(failure.toString().contains("password"));
        verifyNoInteractions(transport);
    }

    @Test
    void unconfiguredProviderFailsClearlyWithoutTransport() {
        RuntimeException failure = assertThrows(ChatProviderUnavailableException.class,
                () -> new OpenAiCompatibleChatClient(new ChatProperties(), mapper, transport, kind -> { }).complete(request));
        assertTrue(failure.getMessage().contains("not configured"));
        verifyNoInteractions(transport);
    }

    private OpenAiCompatibleChatClient client(String baseUrl, int retries) {
        return new OpenAiCompatibleChatClient(new ChatProperties(baseUrl, KEY, "qwen-test",
                Duration.ofSeconds(1), retries, 64, 0), mapper, transport, kind -> { });
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void dailyBudgetBlocksBothCompletionAndStreamBeforeTransport(boolean streaming) {
        var budget = org.mockito.Mockito.mock(com.example.smartmall.shared.model.ModelCallBudget.class);
        org.mockito.Mockito.doThrow(new com.example.smartmall.shared.error.RateLimitException(3600))
                .when(budget).consume(com.example.smartmall.shared.model.ModelCallBudget.Kind.CHAT);
        var adapter = new OpenAiCompatibleChatClient(new ChatProperties("https://provider.example/v1", KEY,
                "qwen-test", Duration.ofSeconds(1), 2, 64, 0), mapper, transport, budget);
        assertThrows(com.example.smartmall.shared.error.RateLimitException.class, () -> {
            if (streaming) adapter.stream(request, delta -> { });
            else adapter.complete(request);
        });
        verifyNoInteractions(transport);
        verify(budget).consume(com.example.smartmall.shared.model.ModelCallBudget.Kind.CHAT);
    }

    private void respond(int status, String body) throws Exception {
        doReturn(response(status, body)).when(transport).send(any(), any());
    }

    private JsonNode readBody(HttpRequest request) throws Exception {
        var subscriber = HttpResponse.BodySubscribers.ofString(java.nio.charset.StandardCharsets.UTF_8);
        request.bodyPublisher().orElseThrow().subscribe(new java.util.concurrent.Flow.Subscriber<>() {
            public void onSubscribe(java.util.concurrent.Flow.Subscription subscription) { subscriber.onSubscribe(subscription); }
            public void onNext(java.nio.ByteBuffer item) { subscriber.onNext(List.of(item)); }
            public void onError(Throwable throwable) { subscriber.onError(throwable); }
            public void onComplete() { subscriber.onComplete(); }
        });
        return mapper.readTree(subscriber.getBody().toCompletableFuture().get());
    }

    @SuppressWarnings("unchecked")
    private HttpResponse<String> response(int status, String body) {
        HttpResponse<String> response = mock(HttpResponse.class);
        when(response.statusCode()).thenReturn(status);
        when(response.body()).thenReturn(body);
        return response;
    }

    @SuppressWarnings("unchecked")
    private HttpResponse<java.io.InputStream> streamResponse(int status, Stream<String> body) {
        HttpResponse<java.io.InputStream> response = mock(HttpResponse.class);
        when(response.statusCode()).thenReturn(status);
        when(response.body()).thenReturn(new java.io.ByteArrayInputStream(
                body.collect(java.util.stream.Collectors.joining("\n")).getBytes(java.nio.charset.StandardCharsets.UTF_8)));
        return response;
    }
}
