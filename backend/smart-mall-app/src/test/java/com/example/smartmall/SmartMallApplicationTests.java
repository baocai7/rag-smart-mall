package com.example.smartmall;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.http.HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN;
import static org.springframework.http.HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD;
import static org.springframework.http.HttpHeaders.ORIGIN;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.smartmall.auth.infrastructure.MybatisUserLoginRepository;
import com.example.smartmall.auth.infrastructure.MybatisUserRegistrationRepository;
import com.example.smartmall.auth.infrastructure.MybatisAuthSessionRepository;
import com.example.smartmall.auth.infrastructure.MybatisRbacRepository;
import com.example.smartmall.auth.infrastructure.JdbcUserRoleAdministrationRepository;
import com.example.smartmall.auth.infrastructure.JdbcUserAddressRepository;
import com.example.smartmall.auth.infrastructure.JdbcUserProfileRepository;
import com.example.smartmall.admin.application.AdminHealthSnapshotPort;
import com.example.smartmall.admin.domain.AuditLogRepository;
import com.example.smartmall.admin.domain.AlertEventRepository;
import com.example.smartmall.bootstrap.model.RedisModelCallBudget;
import com.example.smartmall.mcp.application.McpToolRegistryService;
import com.example.smartmall.search.application.SearchAnalyticsQueryService;
import com.example.smartmall.search.application.SearchAnalyticsTrendService;
import com.example.smartmall.shared.model.ModelCallBudgetSnapshot;
import com.example.smartmall.auth.infrastructure.RedisRbacCache;
import com.example.smartmall.bootstrap.config.FeatureProperties;
import com.example.smartmall.catalog.infrastructure.JdbcCategoryRepository;
import com.example.smartmall.catalog.infrastructure.JdbcDictionaryRepository;
import com.example.smartmall.catalog.infrastructure.RedisDictionaryCache;
import com.example.smartmall.catalog.domain.BrandRepository;
import com.example.smartmall.catalog.domain.AttributeRepository;
import com.example.smartmall.catalog.domain.CategoryAttributeRepository;
import com.example.smartmall.catalog.domain.ProductAdministrationRepository;
import com.example.smartmall.catalog.domain.ProductMediaWriteRepository;
import com.example.smartmall.catalog.domain.ProductSkuWriteRepository;
import com.example.smartmall.catalog.domain.ProductStatusRepository;
import com.example.smartmall.catalog.domain.ProductWriteRepository;
import com.example.smartmall.catalog.domain.PublicProductRepository;
import com.example.smartmall.file.domain.FileObjectRepository;
import com.example.smartmall.file.domain.FileObjectWriteRepository;
import com.example.smartmall.file.domain.ObjectUrlSigner;
import com.example.smartmall.test.JwtTestKeys;
import com.example.smartmall.trade.domain.CartRepository;
import com.example.smartmall.rag.application.RagConversationOwnerResolver;
import com.example.smartmall.rag.application.RagConversationService;
import com.example.smartmall.rag.application.RagChatStreamService;
import com.example.smartmall.rag.domain.ChatSession;
import com.example.smartmall.rag.domain.ConversationOwner;
import com.example.smartmall.rag.domain.RagFeedbackReason;
import com.example.smartmall.rag.domain.RagMessageFeedback;
import com.example.smartmall.rag.domain.RagMessageView;
import com.example.smartmall.rag.domain.ChatMessageStatus;
import com.example.smartmall.rag.domain.ChatSenderType;
import com.example.smartmall.rag.domain.RagMessageCitation;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;
import com.example.smartmall.search.application.PublicProductSearchService;
import com.example.smartmall.search.application.PublicProductSearchResult;
import com.example.smartmall.search.domain.ProductSearchUnavailableException;
import static org.mockito.Mockito.when;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import java.util.List;
import java.util.Map;
import java.time.LocalDateTime;
import org.springframework.transaction.PlatformTransactionManager;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class SmartMallApplicationTests {

    @Autowired
    private ApplicationContext applicationContext;

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private MybatisUserRegistrationRepository userRegistrationRepository;

    @MockitoBean
    private MybatisUserLoginRepository userLoginRepository;

    @MockitoBean
    private MybatisAuthSessionRepository authSessionRepository;

    @MockitoBean
    private MybatisRbacRepository rbacRepository;

    @MockitoBean
    private RedisRbacCache rbacCache;

    @MockitoBean
    private JdbcUserRoleAdministrationRepository userRoleAdministrationRepository;

    @MockitoBean
    private JdbcUserAddressRepository userAddressRepository;

    @MockitoBean
    private JdbcUserProfileRepository userProfileRepository;

    @MockitoBean
    private AuditLogRepository auditLogRepository;

    @MockitoBean
    private AdminHealthSnapshotPort adminHealthSnapshotPort;

    @MockitoBean
    private AlertEventRepository alertEventRepository;

    @MockitoBean
    private com.example.smartmall.fulfillment.domain.InventoryManagementAccess inventoryManagementAccess;

    @MockitoBean
    private com.example.smartmall.fulfillment.domain.FulfillmentManagementAccess fulfillmentManagementAccess;

    @MockitoBean
    private RedisModelCallBudget modelCallBudgetStatusPort;

    @MockitoBean
    private com.example.smartmall.admin.domain.ModelBudgetSettingsRepository modelBudgetSettingsRepository;

    @MockitoBean
    private McpToolRegistryService mcpToolRegistryService;

    @MockitoBean
    private SearchAnalyticsQueryService searchAnalyticsQueryService;

    @MockitoBean
    private SearchAnalyticsTrendService searchAnalyticsTrendService;

    @MockitoBean
    private JdbcDictionaryRepository dictionaryRepository;

    @MockitoBean
    private JdbcCategoryRepository categoryRepository;

    @MockitoBean
    private BrandRepository brandRepository;

    @MockitoBean
    private AttributeRepository attributeRepository;

    @MockitoBean
    private CategoryAttributeRepository categoryAttributeRepository;

    @MockitoBean
    private PublicProductRepository publicProductRepository;

    @MockitoBean
    private ProductAdministrationRepository productAdministrationRepository;

    @MockitoBean
    private ProductWriteRepository productWriteRepository;

    @MockitoBean
    private ProductSkuWriteRepository productSkuWriteRepository;

    @MockitoBean
    private ProductMediaWriteRepository productMediaWriteRepository;

    @MockitoBean
    private ProductStatusRepository productStatusRepository;

    @MockitoBean
    private RedisDictionaryCache dictionaryCache;

    @MockitoBean
    private FileObjectRepository fileObjectRepository;

    @MockitoBean
    private FileObjectWriteRepository fileObjectWriteRepository;

    @MockitoBean
    private ObjectUrlSigner objectUrlSigner;

    @MockitoBean
    private CartRepository cartRepository;

    @MockitoBean
    private JdbcTemplate jdbcTemplate;

    @MockitoBean
    private PlatformTransactionManager transactionManager;

    @MockitoBean
    private com.example.smartmall.shared.model.AssistantRequestRateGate assistantRequestRateGate;

    @MockitoBean
    private PublicProductSearchService publicProductSearchService;

    @MockitoBean
    private RagConversationService ragConversationService;

    @MockitoBean
    private RagConversationOwnerResolver ragConversationOwnerResolver;

    @MockitoBean
    private RagChatStreamService ragChatStreamService;

    @MockitoBean
    private com.example.smartmall.knowledge.application.KnowledgeVersionPublicationService knowledgePublication;

    @MockitoBean
    private com.example.smartmall.knowledge.application.KnowledgeIndexJobQueryService knowledgeJobs;

    @MockitoBean
    private com.example.smartmall.knowledge.application.KnowledgeChunkPreviewService knowledgePreview;

    @DynamicPropertySource
    static void jwtProperties(DynamicPropertyRegistry registry) {
        registry.add("smart-mall.security.secrets.jwt-private-key", JwtTestKeys::privateKey);
        registry.add("smart-mall.security.secrets.jwt-public-key", JwtTestKeys::publicKey);
    }

    @Test
    void searchIsAnonymousGetOnlyAndMapsUnavailableToRetryAfterWithoutLeakingDetails() throws Exception {
        when(publicProductSearchService.search(any(), any())).thenReturn(new PublicProductSearchResult(List.of(),
                0, true, 1, 20, false, "BM25", false, null, false));
        mockMvc.perform(get("/api/v1/search/products").param("q", "耳机"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.mode").value("BM25"))
                .andExpect(jsonPath("$.data.totalIsExact").value(true));
        when(publicProductSearchService.search(any(), any())).thenThrow(new ProductSearchUnavailableException());
        mockMvc.perform(get("/api/v1/search/products").param("q", "耳机"))
                .andExpect(status().isServiceUnavailable()).andExpect(header().string("Retry-After", "5"))
                .andExpect(jsonPath("$.code").value("ERR-009"))
                .andExpect(jsonPath("$.traceId").isNotEmpty());
        mockMvc.perform(post("/api/v1/search/products")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/search/products/diagnostics")).andExpect(status().isUnauthorized());
    }

    @Test
    void contextLoads() {
        assertThat(applicationContext).isNotNull();
        FeatureProperties features = applicationContext.getBean(FeatureProperties.class);
        assertThat(features.exchangeEnabled()).isFalse();
        assertThat(features.mcpEnabled()).isFalse();
        assertThat(features.p2Enabled()).isFalse();
    }

    @Test
    void knowledgeVersionActionsRequirePermissionAndValidateConcurrencyToken() throws Exception {
        var manager = jwt().jwt(token -> token.subject("7")).authorities(
                new org.springframework.security.core.authority.SimpleGrantedAuthority("knowledge:manage"));
        when(knowledgePublication.publish(org.mockito.ArgumentMatchers.eq(22L), org.mockito.ArgumentMatchers.eq(0),
                any(com.example.smartmall.shared.security.CurrentPrincipal.class), org.mockito.ArgumentMatchers.anyBoolean(), any(com.example.smartmall.knowledge.domain.KnowledgeVersionActionConsent.class)))
                .thenReturn(new com.example.smartmall.knowledge.domain.KnowledgeVersionActionResult(22, 33, "ACTIVE", 1, null));
        for (String action : List.of("publish", "disable", "rollback")) {
            String url = "/api/v1/admin/knowledge/versions/22/" + action;
            mockMvc.perform(post(url).contentType(APPLICATION_JSON).content("{\"expectedSourceVersion\":0}"))
                    .andExpect(status().isUnauthorized());
            mockMvc.perform(post(url).with(jwt().jwt(token -> token.subject("7")))
                            .contentType(APPLICATION_JSON).content("{\"expectedSourceVersion\":0}"))
                    .andExpect(status().isForbidden());
            mockMvc.perform(post(url).with(manager).contentType(APPLICATION_JSON).content("{}"))
                    .andExpect(status().isBadRequest());
            mockMvc.perform(post(url).with(manager).contentType(APPLICATION_JSON).content("{\"expectedSourceVersion\":-1}"))
                    .andExpect(status().isBadRequest());
        }
        mockMvc.perform(post("/api/v1/admin/knowledge/versions/22/publish").with(manager)
                        .contentType(APPLICATION_JSON).content("{\"expectedSourceVersion\":0,\"confirmation\":\"PUBLISH_KNOWLEDGE_VERSION:22:0\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.versionId").value("22"))
                .andExpect(jsonPath("$.data.sourceVersion").value(1));
        mockMvc.perform(post("/api/v1/admin/knowledge/versions/0/publish").with(manager)
                        .contentType(APPLICATION_JSON).content("{\"expectedSourceVersion\":0}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void knowledgeJobAndPreviewRoutesReachAuthorizedControllers() throws Exception {
        var manager = jwt().jwt(token -> token.subject("7")).authorities(
                new org.springframework.security.core.authority.SimpleGrantedAuthority("knowledge:manage"));
        when(knowledgeJobs.list(any(), any(), any(), any(), any()))
                .thenReturn(new com.example.smartmall.knowledge.domain.KnowledgeIndexJobPage(List.of(), 0, 1, 20));
        when(knowledgeJobs.retry("11")).thenReturn(new com.example.smartmall.knowledge.domain.KnowledgeIndexJobRetryResult(
                11L, "RETRY_WAIT", LocalDateTime.of(2026, 10, 19, 6, 0)));
        when(knowledgePreview.preview(org.mockito.ArgumentMatchers.eq("22"), any(), any()))
                .thenReturn(new com.example.smartmall.knowledge.application.KnowledgeChunkPreviewService.KnowledgeChunkPreview(
                        "test", false, 0, List.of(), 1, 20));
        mockMvc.perform(get("/api/v1/admin/knowledge/jobs").with(manager)).andExpect(status().isOk());
        mockMvc.perform(post("/api/v1/admin/knowledge/jobs/11/retry").with(manager)).andExpect(status().isAccepted());
        mockMvc.perform(get("/api/v1/admin/knowledge/versions/22/chunks/preview").with(manager))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/admin/knowledge/jobs").with(jwt().jwt(token -> token.subject("7"))))
                .andExpect(status().isForbidden());
    }

    @Test
    void assistantSessionCreationRequiresJwtAndReturnsOpaqueSessionNo() throws Exception {
        ConversationOwner owner = new ConversationOwner(7001L, null);
        ChatSession session = new ChatSession(
                7101L,
                "01K80000000000000000000031",
                7001L,
                42L,
                "Headphones",
                "ACTIVE",
                LocalDateTime.of(2026, 10, 17, 12, 0),
                LocalDateTime.of(2026, 11, 16, 12, 0),
                0,
                LocalDateTime.of(2026, 10, 17, 12, 0),
                LocalDateTime.of(2026, 10, 17, 12, 0));
        when(ragConversationOwnerResolver.requireAuthenticatedOwner()).thenReturn(owner);
        when(ragConversationOwnerResolver.resolve(any(), any())).thenReturn(owner);
        when(ragConversationOwnerResolver.resolveExisting(any())).thenReturn(owner);
        when(ragConversationOwnerResolver.resolveGuestOwner(any())).thenReturn(new ConversationOwner(null, new byte[32]));
        when(ragConversationService.createSession(any(ConversationOwner.class), any(), any()))
                .thenReturn(session);
        when(ragConversationService.listSessions(any(ConversationOwner.class), org.mockito.ArgumentMatchers.eq(20)))
                .thenReturn(List.of(session));

        mockMvc.perform(post("/api/v1/assistant/sessions")
                        .with(jwt().jwt(token -> token.subject("7001")))
                        .contentType(APPLICATION_JSON)
                        .content("{\"productId\":\"42\",\"title\":\"Headphones\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.sessionId").value("01K80000000000000000000031"))
                .andExpect(jsonPath("$.data.productId").value("42"))
                .andExpect(jsonPath("$.data.status").value("ACTIVE"));

        mockMvc.perform(get("/api/v1/assistant/sessions")
                        .with(jwt().jwt(token -> token.subject("7001"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items[0].sessionId").value("01K80000000000000000000031"))
                .andExpect(jsonPath("$.data.hasMore").value(false));

        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .delete("/api/v1/assistant/sessions/01K80000000000000000000031")
                        .with(jwt().jwt(token -> token.subject("7001"))))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/v1/assistant/sessions")
                        .contentType(APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.sessionId").value("01K80000000000000000000031"));

        mockMvc.perform(post("/api/v1/assistant/sessions/01K80000000000000000000031/claim")
                        .with(jwt().jwt(token -> token.subject("7001"))))
                .andExpect(status().isOk());
    }

    @Test
    void assistantFeedbackAcceptsResolvedOwnerAndRejectsMissingProof() throws Exception {
        ConversationOwner owner = new ConversationOwner(7001L, null);
        RagMessageFeedback feedback = new RagMessageFeedback(7201L,
                "01K80000000000000000000032", 7301L, 7001L, 1,
                RagFeedbackReason.NOT_RELEVANT, "too broad",
                LocalDateTime.of(2026, 10, 17, 12, 0));
        when(ragConversationOwnerResolver.requireAuthenticatedOwner()).thenReturn(owner);
        when(ragConversationOwnerResolver.resolveExisting(any())).thenReturn(owner);
        when(ragConversationService.saveFeedback("01K80000000000000000000032", owner, 1,
                "NOT_RELEVANT", "too broad")).thenReturn(feedback);

        mockMvc.perform(post("/api/v1/assistant/feedback")
                        .with(jwt().jwt(token -> token.subject("7001")))
                        .contentType(APPLICATION_JSON)
                        .content("{\"messageId\":\"01K80000000000000000000032\","
                                + "\"rating\":1,\"reason\":\"NOT_RELEVANT\","
                                + "\"comment\":\"too broad\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.feedbackId").value("7201"))
                .andExpect(jsonPath("$.data.messageId").value("01K80000000000000000000032"))
                .andExpect(jsonPath("$.data.rating").value(1))
                .andExpect(jsonPath("$.data.reason").value("NOT_RELEVANT"));

        when(ragConversationOwnerResolver.resolveExisting(any())).thenThrow(
                new com.example.smartmall.shared.error.ApiException(
                        com.example.smartmall.shared.error.ErrorCode.UNAUTHORIZED, "Owner proof is required."));
        mockMvc.perform(post("/api/v1/assistant/feedback")
                        .contentType(APPLICATION_JSON)
                        .content("{\"messageId\":\"01K80000000000000000000032\",\"rating\":1}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void assistantFeedbackAcceptsGuestOwnerWithoutJwt() throws Exception {
        var guest = new ConversationOwner(null, new byte[32]);
        when(ragConversationOwnerResolver.resolveExisting(any())).thenReturn(guest);
        when(ragConversationService.saveFeedback("01K80000000000000000000032", guest, -1, null, null))
                .thenReturn(new RagMessageFeedback(7202L, "01K80000000000000000000032", 7301L,
                        null, -1, null, null, LocalDateTime.of(2026, 10, 19, 12, 0)));
        mockMvc.perform(post("/api/v1/assistant/feedback")
                        .cookie(new jakarta.servlet.http.Cookie("rag_guest_key", "A".repeat(43)))
                        .contentType(APPLICATION_JSON)
                        .content("{\"messageId\":\"01K80000000000000000000032\",\"rating\":-1}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.feedbackId").value("7202"))
                .andExpect(jsonPath("$.data.rating").value(-1));
    }

    @Test
    void assistantMessageHistoryAcceptsResolvedOwnerAndReturnsCitations() throws Exception {
        ConversationOwner owner = new ConversationOwner(7001L, null);
        RagMessageView message = new RagMessageView("01K80000000000000000000033", 0,
                ChatSenderType.ASSISTANT, "answer", ChatMessageStatus.COMPLETED,
                LocalDateTime.of(2026, 10, 17, 12, 0), List.of(new RagMessageCitation(7401L, 1,
                        "Returns policy", 2, 3, "Seven days", null)),null);
        when(ragConversationOwnerResolver.requireAuthenticatedOwner()).thenReturn(owner);
        when(ragConversationOwnerResolver.resolveExisting(any())).thenReturn(owner);
        when(ragConversationService.listMessages("01K80000000000000000000031", owner, 50))
                .thenReturn(List.of(message));

        mockMvc.perform(get("/api/v1/assistant/sessions/01K80000000000000000000031/messages")
                        .with(jwt().jwt(token -> token.subject("7001"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items[0].messageId").value("01K80000000000000000000033"))
                .andExpect(jsonPath("$.data.items[0].senderType").value("ASSISTANT"))
                .andExpect(jsonPath("$.data.items[0].citations[0].sourceTitle").value("Returns policy"))
                .andExpect(jsonPath("$.data.hasMore").value(false));

        mockMvc.perform(get("/api/v1/assistant/sessions/01K80000000000000000000031/messages"))
                .andExpect(status().isOk());
    }

    @Test
    void assistantReplayEndpointUsesLastEventIdAndAllowsGuestOwnerResolution() throws Exception {
        ConversationOwner owner = new ConversationOwner(null, new byte[32]);
        String traceId = "01K80000000000000000000031";
        String lastEventId = "01K80000000000000000000032";
        SseEmitter emitter = new SseEmitter(1_000L);
        when(ragConversationOwnerResolver.resolveExisting(any())).thenReturn(owner);
        when(ragChatStreamService.replay(traceId, lastEventId, owner)).thenReturn(emitter);

        mockMvc.perform(get("/api/v1/assistant/chat/stream/{traceId}/replay", traceId)
                        .header("Last-Event-ID", lastEventId))
                .andExpect(status().isOk())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.request()
                        .asyncStarted());

        org.mockito.Mockito.verify(ragChatStreamService).replay(traceId, lastEventId, owner);
    }

    @Test
    void shallowHealthIsPublicAndTraced() throws Exception {
        mockMvc.perform(get("/actuator/health"))
                .andExpect(status().isOk())
                .andExpect(header().string("X-Trace-Id", org.hamcrest.Matchers.matchesPattern(
                        "[0-9A-HJKMNP-TV-Z]{26}")))
                .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                .andExpect(header().string("X-Frame-Options", "DENY"))
                .andExpect(header().string("Referrer-Policy", "no-referrer"))
                .andExpect(jsonPath("$.status").value("UP"));
    }

    @Test
    void adminHealthRequiresHealthReadAndDoesNotExposeActuatorDetails() throws Exception {
        mockMvc.perform(get("/api/v1/admin/platform/health"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/admin/platform/health").with(jwt()))
                .andExpect(status().isForbidden());
        when(adminHealthSnapshotPort.mayRead(anyLong())).thenReturn(true);
        when(adminHealthSnapshotPort.snapshot()).thenReturn(new AdminHealthSnapshotPort.AdminHealthSnapshot(
                "UP", Map.of("application", "UP"),
                Map.of("chat", new AdminHealthSnapshotPort.ModelSnapshot("NOT_CONFIGURED", null, null))));
        when(adminHealthSnapshotPort.taskSnapshot()).thenReturn(
                new AdminHealthSnapshotPort.AdminTaskSnapshot(List.of(), List.of()));
        mockMvc.perform(get("/api/v1/admin/platform/health")
                        .with(jwt().jwt(token -> token.subject("7"))
                                .authorities(new SimpleGrantedAuthority("health:read"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").exists())
                .andExpect(jsonPath("$.data.components").exists())
                .andExpect(jsonPath("$.data.models.chat.status").exists())
                .andExpect(jsonPath("$.data.models.chat.apiKey").doesNotExist())
                .andExpect(jsonPath("$.data.checkedAt").exists());
    }

    @Test
    void auditEndpointsRequireAuditReadAndExposeCursorPageAndExportRequest() throws Exception {
        when(auditLogRepository.mayRead(7)).thenReturn(true);
        when(auditLogRepository.find(any())).thenReturn(List.of());
        mockMvc.perform(get("/api/v1/admin/platform/audit-logs"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/admin/platform/audit-logs").with(jwt()))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/admin/platform/audit-logs")
                        .with(jwt().jwt(token -> token.subject("7"))
                                .authorities(new SimpleGrantedAuthority("audit:read"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items").isArray())
                .andExpect(jsonPath("$.data.hasMore").value(false));
        mockMvc.perform(post("/api/v1/admin/platform/audit-logs/export-requests")
                        .with(jwt().jwt(token -> token.subject("7"))
                                .authorities(new SimpleGrantedAuthority("audit:read")))
                        .contentType(APPLICATION_JSON)
                        .content("{\"reason\":\"Quarterly security review evidence collection\",\"confirmationText\":\"EXPORT AUDIT LOGS\"}"))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.data.status").value("PENDING"));
    }

    @Test
    void alertEndpointsRequireAlertManage() throws Exception {
        when(alertEventRepository.findAuthorizedRole(org.mockito.ArgumentMatchers.anyLong()))
                .thenReturn("PLATFORM_ADMIN");
        when(alertEventRepository.find(any(), any(), any(), org.mockito.ArgumentMatchers.anyInt()))
                .thenReturn(List.of());
        mockMvc.perform(get("/api/v1/admin/platform/alerts"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/admin/platform/alerts").with(jwt()))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/admin/platform/alerts")
                        .with(jwt().jwt(token -> token.subject("7"))
                                .authorities(new SimpleGrantedAuthority("alert:manage"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data").isArray());
    }

    @Test
    void governanceReadEndpointsPassUrlAndMethodAuthorization() throws Exception {
        when(modelCallBudgetStatusPort.snapshot()).thenReturn(
                new ModelCallBudgetSnapshot(100, 5, 200, 10, java.time.Instant.parse("2026-10-22T00:00:00Z")));
        when(modelBudgetSettingsRepository.mayManage(anyLong())).thenReturn(true);
        when(mcpToolRegistryService.list(null)).thenReturn(List.of());
        when(searchAnalyticsQueryService.list(null, null, null, null, null, null, null))
                .thenReturn(new com.example.smartmall.search.domain.SearchAnalyticsPage(
                        List.of(), 0, 1, 20));
        when(searchAnalyticsTrendService.daily("2026-10-20", "2026-10-21"))
                .thenReturn(List.of());

        mockMvc.perform(get("/api/v1/admin/platform/model-budget")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/admin/platform/model-budget").with(jwt())).andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/admin/platform/model-budget")
                        .with(jwt().jwt(token -> token.subject("7"))
                                .authorities(new SimpleGrantedAuthority("config:manage"))))
                .andExpect(status().isOk());
        assertGovernanceReadRequiresAuthority("/api/v1/admin/mcp/tools", "config:manage");
        assertGovernanceReadRequiresAuthority(
                "/api/v1/admin/catalog/search-analytics", "catalog:manage");
        mockMvc.perform(get("/api/v1/admin/catalog/search-analytics/trends")
                        .param("from", "2026-10-20")
                        .param("to", "2026-10-21")
                        .with(jwt().authorities(new SimpleGrantedAuthority("catalog:manage"))))
                .andExpect(status().isOk());
    }

    private void assertGovernanceReadRequiresAuthority(String path, String authority) throws Exception {
        mockMvc.perform(get(path)).andExpect(status().isUnauthorized());
        mockMvc.perform(get(path).with(jwt())).andExpect(status().isForbidden());
        mockMvc.perform(get(path).with(jwt().authorities(new SimpleGrantedAuthority(authority))))
                .andExpect(status().isOk());
    }

    @Test
    void openApiGroupsAreAvailableInTestProfile() throws Exception {
        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.info.title").value("Smart Mall API"))
                .andExpect(jsonPath("$.components.securitySchemes.bearerAuth").exists());

        mockMvc.perform(get("/v3/api-docs/consumer")).andExpect(status().isOk());
        mockMvc.perform(get("/v3/api-docs/consumer"))
                .andExpect(jsonPath("$.paths['/api/v1/auth/register'].post").exists());
        mockMvc.perform(get("/v3/api-docs/consumer"))
                .andExpect(jsonPath("$.paths['/api/v1/auth/login'].post").exists());
        mockMvc.perform(get("/v3/api-docs/admin")).andExpect(status().isOk());
        mockMvc.perform(get("/v3/api-docs/internal")).andExpect(status().isOk());
    }

    @Test
    void configuredDevelopmentOriginPassesCorsPreflight() throws Exception {
        mockMvc.perform(options("/api/v1/products")
                        .header(ORIGIN, "http://localhost:5173")
                        .header(ACCESS_CONTROL_REQUEST_METHOD, "GET"))
                .andExpect(status().isOk())
                .andExpect(header().string(ACCESS_CONTROL_ALLOW_ORIGIN, "http://localhost:5173"));
    }

    @Test
    void unknownApplicationRouteIsDeniedByDefault() throws Exception {
        mockMvc.perform(get("/api/v1/framework-placeholder"))
                .andExpect(status().isUnauthorized())
                .andExpect(header().exists("X-Trace-Id"))
                .andExpect(jsonPath("$.code").value("ERR-004"))
                .andExpect(jsonPath("$.traceId").isNotEmpty());
    }

    @Test
    void authenticatedButUnpermittedRouteReturnsAccessDeniedEnvelope() throws Exception {
        mockMvc.perform(get("/api/v1/framework-placeholder").with(user("framework-user")))
                .andExpect(status().isForbidden())
                .andExpect(header().exists("X-Trace-Id"))
                .andExpect(jsonPath("$.code").value("ERR-003"))
                .andExpect(jsonPath("$.traceId").isNotEmpty());
    }
}
