package com.example.smartmall.bootstrap;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import com.example.smartmall.rag.infrastructure.*;
import com.example.smartmall.rag.domain.ChatClient;
import com.example.smartmall.shared.error.*;
import com.example.smartmall.shared.model.*;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.net.http.*;
import java.time.Duration;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class DynamicChatRequestTimeoutTests {
    final HttpClient http=mock(HttpClient.class);
    final ModelCallBudget budget=mock(ModelCallBudget.class);
    final ChatRequestTimeoutProvider timeouts=mock(ChatRequestTimeoutProvider.class);
    final ChatProperties properties=new ChatProperties("https://synthetic.invalid/v1","synthetic-placeholder","synthetic-model",Duration.ofMillis(1500),0,64,0);
    final ChatClient.ChatRequest request=new ChatClient.ChatRequest(List.of(new ChatClient.Message("user","synthetic")),64,0);
    @SuppressWarnings("unchecked")
    void completionResponse()throws Exception {HttpResponse<String> r=mock(HttpResponse.class);when(r.statusCode()).thenReturn(200);when(r.body()).thenReturn("{\"choices\":[{\"message\":{\"content\":\"synthetic\"},\"finish_reason\":\"stop\"}]}");when(http.send(any(HttpRequest.class),org.mockito.ArgumentMatchers.<HttpResponse.BodyHandler<String>>any())).thenReturn(r);}
    @Test void eachCompleteAttemptReadsNewTimeout()throws Exception{completionResponse();when(timeouts.current()).thenReturn(Duration.ofSeconds(3),Duration.ofSeconds(7));var client=new OpenAiCompatibleChatClient(properties,new ObjectMapper(),http,budget,timeouts);client.complete(request);client.complete(request);var capture=ArgumentCaptor.forClass(HttpRequest.class);verify(http,times(2)).send(capture.capture(),org.mockito.ArgumentMatchers.<HttpResponse.BodyHandler<String>>any());assertThat(capture.getAllValues()).extracting(r->r.timeout().orElseThrow()).containsExactly(Duration.ofSeconds(3),Duration.ofSeconds(7));verify(budget,times(2)).consume(ModelCallBudget.Kind.CHAT);}
    @Test void invalidSettingsDoNotChargeBudgetOrReachTransport(){when(timeouts.current()).thenThrow(new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE,"synthetic"));assertThatThrownBy(()->new OpenAiCompatibleChatClient(properties,new ObjectMapper(),http,budget,timeouts).complete(request)).isInstanceOf(ApiException.class);verifyNoInteractions(http,budget);}
    @Test void legacyExplicitTransportConstructorPreservesDeploymentTimeout()throws Exception{completionResponse();new OpenAiCompatibleChatClient(properties,new ObjectMapper(),http,budget).complete(request);var capture=ArgumentCaptor.forClass(HttpRequest.class);verify(http).send(capture.capture(),org.mockito.ArgumentMatchers.<HttpResponse.BodyHandler<String>>any());assertThat(capture.getValue().timeout()).contains(Duration.ofMillis(1500));}
    @Test @SuppressWarnings("unchecked") void streamBuildsRequestWithDynamicTimeout()throws Exception{HttpResponse<java.io.InputStream> r=mock(HttpResponse.class);when(r.statusCode()).thenReturn(200);when(r.body()).thenReturn(new java.io.ByteArrayInputStream("data: [DONE]\n\n".getBytes(java.nio.charset.StandardCharsets.UTF_8)));when(http.send(any(HttpRequest.class),org.mockito.ArgumentMatchers.<HttpResponse.BodyHandler<java.io.InputStream>>any())).thenReturn(r);when(timeouts.current()).thenReturn(Duration.ofSeconds(4));new OpenAiCompatibleChatClient(properties,new ObjectMapper(),http,budget,timeouts).stream(request,d->{});var capture=ArgumentCaptor.forClass(HttpRequest.class);verify(http).send(capture.capture(),org.mockito.ArgumentMatchers.<HttpResponse.BodyHandler<java.io.InputStream>>any());assertThat(capture.getValue().timeout()).contains(Duration.ofSeconds(4));}
}
