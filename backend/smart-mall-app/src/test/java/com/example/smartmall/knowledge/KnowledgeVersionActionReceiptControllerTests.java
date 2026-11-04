package com.example.smartmall.knowledge;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.example.smartmall.knowledge.api.AdminKnowledgeVersionActionReceiptController;
import com.example.smartmall.knowledge.application.KnowledgeVersionActionReceiptService;
import com.example.smartmall.knowledge.domain.*;
import com.example.smartmall.shared.error.*;
import com.example.smartmall.shared.security.*;
import com.example.smartmall.test.KnowledgeActionPayloads;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.LocalDateTime;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.*;
import org.springframework.util.LinkedMultiValueMap;

class KnowledgeVersionActionReceiptControllerTests {
    final KnowledgeVersionActionReceiptService service = mock(KnowledgeVersionActionReceiptService.class);
    final CurrentPrincipalProvider principals = mock(CurrentPrincipalProvider.class);
    final AdminKnowledgeVersionActionReceiptController controller = new AdminKnowledgeVersionActionReceiptController(service, principals);
    final CurrentPrincipal actor = new CurrentPrincipal(7, Set.of("PLATFORM_ADMIN"), Set.of("knowledge:manage"));
    static final ObjectMapper JSON = new ObjectMapper();

    @ParameterizedTest @ValueSource(strings = {"publish", "rollback", "disable"})
    void mapsHistoricalReceiptSeparatelyFromCurrentObservation(String action) throws Exception {
        when(principals.current()).thenReturn(Optional.of(actor));
        var body = KnowledgeActionPayloads.body(2, action, 4);
        var consent = new KnowledgeVersionActionConsent(2, 4, KnowledgeVersionActionConsent.Operation.valueOf(action.toUpperCase(Locale.ROOT)),
                body.get("confirmation").toString(), action.equals("rollback") ? body.get("reason").toString() : null);
        String status = action.equals("disable") ? "DISABLED" : "ACTIVE";
        when(service.observe(actor, consent)).thenReturn(new KnowledgeVersionActionObservation("COMMITTED",
                new KnowledgeVersionActionObservation.Receipt(99, LocalDateTime.of(2026, 10, 29, 1, 2),
                        new KnowledgeVersionActionResult(2, 3, status, 5, null)), "DISABLED", 9));
        var response = controller.observe("2", action, new LinkedMultiValueMap<>(), JSON.writeValueAsString(body));
        assertThat(response.getHeaders().getCacheControl()).isEqualTo("no-store");
        var value = response.getBody().data();
        assertThat(value.observation()).isEqualTo("COMMITTED");
        assertThat(value.receipt().result().status()).isEqualTo(status);
        assertThat(value.receipt().result().sourceVersion()).isEqualTo(5);
        assertThat(value.receipt().auditId()).isEqualTo("99");
        assertThat(value.receipt().recordedAt().getOffset().getTotalSeconds()).isZero();
        assertThat(value.observedSourceVersion()).isEqualTo(9);
        verify(service).observe(actor, consent);
    }
    @ParameterizedTest @MethodSource("com.example.smartmall.knowledge.KnowledgeVersionActionControllerTests#invalidBodies")
    void sharesStrictOriginalActionValidation(String action, String body) {
        invalid(() -> controller.observe("2", action, new LinkedMultiValueMap<>(), body));
        verifyNoInteractions(service);
    }
    @ParameterizedTest @ValueSource(strings = {"0", "01", "+2", "-1", "9223372036854775808"})
    void invalidIdsCannotReadHistory(String id) throws Exception {
        invalid(() -> controller.observe(id, "publish", new LinkedMultiValueMap<>(), JSON.writeValueAsString(KnowledgeActionPayloads.body(2, "publish", 4))));
        verifyNoInteractions(service);
    }
    @Test void noCallerScopeOverride() throws Exception {
        var query = new LinkedMultiValueMap<String, String>(); query.add("actorId", "9");
        invalid(() -> controller.observe("2", "publish", query, JSON.writeValueAsString(KnowledgeActionPayloads.body(2, "publish", 4))));
        verifyNoInteractions(service);
    }
    @ParameterizedTest @ValueSource(strings = {"PUBLISH", "rebuild", "receipt"})
    void onlyDocumentedOperationNames(String operation) {
        invalid(() -> controller.observe("2", operation, new LinkedMultiValueMap<>(), "{}"));
        verifyNoInteractions(service);
    }
    @Test void unauthenticatedRequestCannotObserve() throws Exception {
        assertThatThrownBy(() -> controller.observe("2", "publish", new LinkedMultiValueMap<>(), JSON.writeValueAsString(KnowledgeActionPayloads.body(2, "publish", 4))))
                .isInstanceOf(ApiException.class).satisfies(e -> assertThat(((ApiException)e).errorCode()).isEqualTo(ErrorCode.UNAUTHORIZED));
        verifyNoInteractions(service);
    }
    void invalid(org.assertj.core.api.ThrowableAssert.ThrowingCallable work) {
        assertThatThrownBy(work).isInstanceOf(ApiException.class).satisfies(e -> assertThat(((ApiException)e).errorCode()).isEqualTo(ErrorCode.VALIDATION_FAILED));
    }
}
