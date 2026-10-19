package com.example.smartmall.embedding;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.example.smartmall.embedding.domain.EmbeddingDimensionMismatchException;
import com.example.smartmall.embedding.domain.EmbeddingQuotaExhaustedException;
import com.example.smartmall.embedding.infrastructure.EmbeddingProperties;
import com.example.smartmall.embedding.infrastructure.OpenAiCompatibleEmbeddingClient;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.Flow;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;

class OpenAiCompatibleEmbeddingClientTests {

    private static final String VALID = "{\"data\":[{\"index\":0,\"embedding\":[0.1,0.2]}]}";
    private static final String TEST_CREDENTIAL = "adapter-test-placeholder";
    private final ObjectMapper mapper = new ObjectMapper();
    private final HttpClient transport = mock(HttpClient.class);
    private final com.example.smartmall.shared.model.ModelCallBudget budget =
            mock(com.example.smartmall.shared.model.ModelCallBudget.class);

    @Test
    void dashScopeV4CapsLegacyBatchSettingBeforeSendingRequest() {
        var properties = new EmbeddingProperties("https://provider.example/v1", TEST_CREDENTIAL,
                "text-embedding-v4", 2, Duration.ofSeconds(1), 32, 0);
        var client = new OpenAiCompatibleEmbeddingClient(properties, mapper, transport, budget);
        assertEquals(10, client.maxBatchSize());
        assertThrows(IllegalArgumentException.class,
                () -> client.embed(java.util.Collections.nCopies(11, "test")));
        verifyNoInteractions(transport);
    }

    @Test
    void dailyBudgetCountsRetriesAndBlocksTransportBeforeNextAttempt() throws Exception {
        respond(503, "{}");
        org.mockito.Mockito.doNothing().doThrow(new com.example.smartmall.shared.error.RateLimitException(3600))
                .when(budget).consume(com.example.smartmall.shared.model.ModelCallBudget.Kind.EMBEDDING);
        assertThrows(com.example.smartmall.shared.error.RateLimitException.class,
                () -> client("https://provider.example/v1", 2).embed(List.of("synthetic")));
        verify(transport, times(1)).send(any(), any());
        verify(budget, times(2)).consume(com.example.smartmall.shared.model.ModelCallBudget.Kind.EMBEDDING);
    }

    @ParameterizedTest
    @ValueSource(strings = {"https://provider.example", "https://provider.example/v1/",
            "https://provider.example/compatible-mode/v1", "http://127.0.0.1:8080/v1",
            "http://localhost:8080", "http://[::1]:8080/v1"})
    void sendsExplicitDimensionsAndPreservesTextVectorAssociation(String baseUrl) throws Exception {
        respond(200, "{\"data\":[{\"index\":1,\"embedding\":[0.3,0.4]},"
                + "{\"index\":0,\"embedding\":[0.1,0.2]}]}");
        var result = client(baseUrl, 0).embed(List.of("商品甲", "商品乙"));
        assertEquals(List.of(0.1, 0.2), result.get(0).values());
        assertEquals(1, result.get(1).index());
        ArgumentCaptor<HttpRequest> capture = ArgumentCaptor.forClass(HttpRequest.class);
        verify(transport).send(capture.capture(), any());
        HttpRequest request = capture.getValue();
        assertTrue(request.uri().getPath().endsWith("/v1/embeddings"));
        assertEquals("POST", request.method());
        assertEquals("Bearer " + TEST_CREDENTIAL, request.headers().firstValue("Authorization").orElseThrow());
        assertEquals(Duration.ofSeconds(1), request.timeout().orElseThrow());
        var subscriber = HttpResponse.BodySubscribers.ofString(StandardCharsets.UTF_8);
        request.bodyPublisher().orElseThrow().subscribe(new Flow.Subscriber<ByteBuffer>() {
            @Override
            public void onSubscribe(Flow.Subscription subscription) {
                subscriber.onSubscribe(subscription);
            }

            @Override
            public void onNext(ByteBuffer buffer) {
                subscriber.onNext(List.of(buffer));
            }

            @Override
            public void onError(Throwable failure) {
                subscriber.onError(failure);
            }

            @Override
            public void onComplete() {
                subscriber.onComplete();
            }
        });
        JsonNode payload = mapper.readTree(subscriber.getBody().toCompletableFuture().get());
        assertEquals(2, payload.path("dimensions").intValue());
        assertEquals("text-embedding-v4", payload.path("model").textValue());
        assertEquals(mapper.valueToTree(List.of("商品甲", "商品乙")), payload.path("input"));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "{\"data\":[{\"index\":0,\"embedding\":[1,2]},{\"index\":0,\"embedding\":[3,4]}]}",
            "{\"data\":[{\"index\":0,\"embedding\":[1,2]},{\"index\":2,\"embedding\":[3,4]}]}",
            "{\"data\":[{\"index\":-1,\"embedding\":[1,2]},{\"index\":1,\"embedding\":[3,4]}]}",
            "{\"data\":[{\"index\":\"0\",\"embedding\":[1,2]},{\"index\":1,\"embedding\":[3,4]}]}",
            "{\"data\":[{\"index\":0.5,\"embedding\":[1,2]},{\"index\":1,\"embedding\":[3,4]}]}",
            "{\"data\":[{\"index\":2147483648,\"embedding\":[1,2]},{\"index\":1,\"embedding\":[3,4]}]}",
            "{\"data\":[{\"embedding\":[1,2]},{\"index\":1,\"embedding\":[3,4]}]}"})
    void rejectsInvalidBatchIndicesWithoutRetry(String body) throws Exception {
        respond(200, body);
        assertThrows(IllegalStateException.class,
                () -> client("https://provider.example/v1", 2).embed(List.of("甲", "乙")));
        verify(transport, times(1)).send(any(), any());
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "null", "{}", "{\"data\":{}}", "{\"data\":[]}",
            "{\"data\":[null]}", "invalid provider body with sensitive text",
            "{\"data\":[{\"index\":0,\"embedding\":[\"1\",2]}]}",
            "{\"data\":[{\"index\":0,\"embedding\":[1e400,2]}]}",
            "{\"data\":[{\"index\":0,\"embedding\":{}}]}"})
    void rejectsProtocolFailuresWithoutRetryOrRawBodyLeak(String body) throws Exception {
        respond(200, body);
        var failure = assertThrows(IllegalStateException.class,
                () -> client("https://provider.example/v1", 2).embed(List.of("甲")));
        assertNull(failure.getCause());
        assertFalse(failure.toString().contains("sensitive text"));
        verify(transport, times(1)).send(any(), any());
    }

    @Test
    void dimensionMismatchIsNotRetried() throws Exception {
        respond(200, "{\"data\":[{\"index\":0,\"embedding\":[1]}]}");
        assertThrows(EmbeddingDimensionMismatchException.class,
                () -> client("https://provider.example/v1", 2).embed(List.of("甲")));
        verify(transport, times(1)).send(any(), any());
    }

    @ParameterizedTest
    @ValueSource(ints = {400, 401, 403, 422, 302})
    void doesNotRetryRejectedRequests(int status) throws Exception {
        respond(status, "sensitive provider error");
        var failure = assertThrows(IllegalStateException.class,
                () -> client("https://provider.example/v1", 2).embed(List.of("甲")));
        assertFalse(failure.toString().contains("sensitive"));
        verify(transport, times(1)).send(any(), any());
    }

    @ParameterizedTest
    @ValueSource(ints = {429, 500, 503})
    void retriesTransientStatusThenRecovers(int status) throws Exception {
        doReturn(response(status, "unavailable"), response(200, VALID))
                .when(transport).send(any(), any());
        assertEquals(1, client("https://provider.example/v1", 2).embed(List.of("甲")).size());
        verify(transport, times(2)).send(any(), any());
    }

    @ParameterizedTest
    @ValueSource(ints = {400, 429})
    void quotaExhaustionIsTypedAndNeverRetriedOrLeaked(int status) throws Exception {
        respond(status, "{\"error\":{\"code\":\"AllocationQuota.FreeTierOnly\","
                + "\"message\":\"sensitive provider content\"}}");
        var failure = assertThrows(EmbeddingQuotaExhaustedException.class,
                () -> client("https://provider.example/v1", 2).embed(List.of("甲")));
        assertEquals("MODEL_QUOTA_EXHAUSTED", failure.errorCode());
        assertNull(failure.getCause());
        assertFalse(failure.toString().contains("sensitive"));
        verify(transport, times(1)).send(any(), any());
    }

    @Test
    void recognizesTopLevelQuotaCodeWithoutRetainingProviderBody() throws Exception {
        respond(400, "{\"code\":\"insufficient_quota\",\"message\":\"sensitive\"}");
        assertThrows(EmbeddingQuotaExhaustedException.class,
                () -> client("https://provider.example/v1", 2).embed(List.of("甲")));
        verify(transport, times(1)).send(any(), any());
    }

    @Test
    void transportRetriesAreBoundedAndDoNotLeakCause() throws Exception {
        when(transport.send(any(), any())).thenThrow(new IOException("sensitive transport details"));
        var failure = assertThrows(RuntimeException.class,
                () -> client("https://provider.example/v1", 2).embed(List.of("甲")));
        assertNull(failure.getCause());
        assertFalse(failure.toString().contains("sensitive"));
        verify(transport, times(3)).send(any(), any());
    }

    @Test
    void retriesTimeoutThenRecovers() throws Exception {
        when(transport.send(any(), any())).thenThrow(new HttpTimeoutException("timeout"))
                .thenAnswer(invocation -> response(200, VALID));
        assertEquals(1, client("https://provider.example/v1", 1).embed(List.of("甲")).size());
        verify(transport, times(2)).send(any(), any());
    }

    @Test
    void interruptionStopsRetryAndPreservesInterruptFlag() throws Exception {
        when(transport.send(any(), any())).thenThrow(new InterruptedException());
        try {
            assertThrows(IllegalStateException.class,
                    () -> client("https://provider.example/v1", 2).embed(List.of("甲")));
            assertTrue(Thread.currentThread().isInterrupted());
            verify(transport, times(1)).send(any(), any());
        } finally {
            Thread.interrupted();
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"http://provider.example/v1", "ftp://provider.example/v1",
            "https://user:password@provider.example/v1", "https://provider.example/v1?key=secret",
            "https://provider.example/v1#fragment", "not a URL", "/relative/path"})
    void rejectsUnsafeBaseUrlsBeforeSendingCredentials(String baseUrl) {
        var failure = assertThrows(IllegalStateException.class,
                () -> client(baseUrl, 2).embed(List.of("甲")));
        assertNull(failure.getCause());
        assertFalse(failure.toString().contains(baseUrl));
        verifyNoInteractions(transport);
    }

    @Test
    void rejectsInvalidBatchBeforeSending() {
        var adapter = client("https://provider.example/v1", 2);
        assertThrows(IllegalArgumentException.class, () -> adapter.embed(null));
        assertThrows(IllegalArgumentException.class, () -> adapter.embed(List.of()));
        assertThrows(IllegalArgumentException.class, () -> adapter.embed(List.of(" ")));
        assertThrows(IllegalArgumentException.class, () -> adapter.embed(List.of("甲", "乙", "丙")));
        verifyNoInteractions(transport);
    }

    @Test
    void configurationRenderingRedactsKeyAndUrl() {
        String rendering = properties("https://provider.example/v1?secret=hidden", 0).toString();
        assertFalse(rendering.contains(TEST_CREDENTIAL));
        assertFalse(rendering.contains("hidden"));
        assertTrue(rendering.contains("<redacted>"));
    }

    private OpenAiCompatibleEmbeddingClient client(String baseUrl, int retries) {
        return new OpenAiCompatibleEmbeddingClient(properties(baseUrl, retries), mapper, transport, budget);
    }

    private EmbeddingProperties properties(String baseUrl, int retries) {
        return new EmbeddingProperties(baseUrl, TEST_CREDENTIAL, "text-embedding-v4", 2,
                Duration.ofSeconds(1), 2, retries);
    }

    private void respond(int status, String body) throws Exception {
        doReturn(response(status, body)).when(transport).send(any(), any());
    }

    @SuppressWarnings("unchecked")
    private HttpResponse<String> response(int status, String body) {
        HttpResponse<String> response = mock(HttpResponse.class);
        when(response.statusCode()).thenReturn(status);
        when(response.body()).thenReturn(body);
        return response;
    }
}
