// 声明 com.example.smartmall 包，归属当前模块的共享类型或启动入口。
package com.example.smartmall;

// 静态引入 assertThat，供下方测试断言、请求构造或辅助调用直接使用。
import static org.assertj.core.api.Assertions.assertThat;
// 静态引入 ACCESS_CONTROL_ALLOW_ORIGIN，供下方测试断言、请求构造或辅助调用直接使用。
import static org.springframework.http.HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN;
// 静态引入 ACCESS_CONTROL_REQUEST_METHOD，供下方测试断言、请求构造或辅助调用直接使用。
import static org.springframework.http.HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD;
// 静态引入 ORIGIN，供下方测试断言、请求构造或辅助调用直接使用。
import static org.springframework.http.HttpHeaders.ORIGIN;
// 静态引入 get，供下方测试断言、请求构造或辅助调用直接使用。
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
// 静态引入 options，供下方测试断言、请求构造或辅助调用直接使用。
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
// 静态引入 post，供下方测试断言、请求构造或辅助调用直接使用。
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
// 静态引入 user，供下方测试断言、请求构造或辅助调用直接使用。
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
// 静态引入 jwt，供下方测试断言、请求构造或辅助调用直接使用。
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
// 静态引入 APPLICATION_JSON，供下方测试断言、请求构造或辅助调用直接使用。
import static org.springframework.http.MediaType.APPLICATION_JSON;
// 静态引入 header，供下方测试断言、请求构造或辅助调用直接使用。
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
// 静态引入 jsonPath，供下方测试断言、请求构造或辅助调用直接使用。
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
// 静态引入 status，供下方测试断言、请求构造或辅助调用直接使用。
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// 引入 MybatisUserLoginRepository，用于项目内模块类型。
import com.example.smartmall.auth.infrastructure.MybatisUserLoginRepository;
// 引入 MybatisUserRegistrationRepository，用于项目内模块类型。
import com.example.smartmall.auth.infrastructure.MybatisUserRegistrationRepository;
// 引入 MybatisAuthSessionRepository，用于项目内模块类型。
import com.example.smartmall.auth.infrastructure.MybatisAuthSessionRepository;
// 引入 MybatisRbacRepository，用于项目内模块类型。
import com.example.smartmall.auth.infrastructure.MybatisRbacRepository;
// 引入 JdbcUserRoleAdministrationRepository，用于项目内模块类型。
import com.example.smartmall.auth.infrastructure.JdbcUserRoleAdministrationRepository;
// 引入 JdbcUserAddressRepository，用于项目内模块类型。
import com.example.smartmall.auth.infrastructure.JdbcUserAddressRepository;
// 引入 JdbcUserProfileRepository，用于项目内模块类型。
import com.example.smartmall.auth.infrastructure.JdbcUserProfileRepository;
// 引入 AdminHealthSnapshotPort，用于项目内模块类型。
import com.example.smartmall.admin.application.AdminHealthSnapshotPort;
// 引入 AuditLogRepository，用于项目内模块类型。
import com.example.smartmall.admin.domain.AuditLogRepository;
// 引入 AlertEventRepository，用于项目内模块类型。
import com.example.smartmall.admin.domain.AlertEventRepository;
// 引入 RedisModelCallBudget，用于项目内模块类型。
import com.example.smartmall.bootstrap.model.RedisModelCallBudget;
// 引入 McpToolRegistryService，用于项目内模块类型。
import com.example.smartmall.mcp.application.McpToolRegistryService;
// 引入 SearchAnalyticsQueryService，用于项目内模块类型。
import com.example.smartmall.search.application.SearchAnalyticsQueryService;
// 引入 SearchAnalyticsTrendService，用于项目内模块类型。
import com.example.smartmall.search.application.SearchAnalyticsTrendService;
// 引入 ModelCallBudgetSnapshot，用于项目内模块类型。
import com.example.smartmall.shared.model.ModelCallBudgetSnapshot;
// 引入 RedisRbacCache，用于项目内模块类型。
import com.example.smartmall.auth.infrastructure.RedisRbacCache;
// 引入 FeatureProperties，用于项目内模块类型。
import com.example.smartmall.bootstrap.config.FeatureProperties;
// 引入 JdbcCategoryRepository，用于项目内模块类型。
import com.example.smartmall.catalog.infrastructure.JdbcCategoryRepository;
// 引入 JdbcDictionaryRepository，用于项目内模块类型。
import com.example.smartmall.catalog.infrastructure.JdbcDictionaryRepository;
// 引入 RedisDictionaryCache，用于项目内模块类型。
import com.example.smartmall.catalog.infrastructure.RedisDictionaryCache;
// 引入 BrandRepository，用于项目内模块类型。
import com.example.smartmall.catalog.domain.BrandRepository;
// 引入 AttributeRepository，用于项目内模块类型。
import com.example.smartmall.catalog.domain.AttributeRepository;
// 引入 CategoryAttributeRepository，用于项目内模块类型。
import com.example.smartmall.catalog.domain.CategoryAttributeRepository;
// 引入 ProductAdministrationRepository，用于项目内模块类型。
import com.example.smartmall.catalog.domain.ProductAdministrationRepository;
// 引入 ProductMediaWriteRepository，用于项目内模块类型。
import com.example.smartmall.catalog.domain.ProductMediaWriteRepository;
// 引入 ProductSkuWriteRepository，用于项目内模块类型。
import com.example.smartmall.catalog.domain.ProductSkuWriteRepository;
// 引入 ProductStatusRepository，用于项目内模块类型。
import com.example.smartmall.catalog.domain.ProductStatusRepository;
// 引入 ProductWriteRepository，用于项目内模块类型。
import com.example.smartmall.catalog.domain.ProductWriteRepository;
// 引入 PublicProductRepository，用于项目内模块类型。
import com.example.smartmall.catalog.domain.PublicProductRepository;
// 引入 FileObjectRepository，用于项目内模块类型。
import com.example.smartmall.file.domain.FileObjectRepository;
// 引入 FileObjectWriteRepository，用于项目内模块类型。
import com.example.smartmall.file.domain.FileObjectWriteRepository;
// 引入 ObjectUrlSigner，用于项目内模块类型。
import com.example.smartmall.file.domain.ObjectUrlSigner;
// 引入 JwtTestKeys，用于项目内模块类型。
import com.example.smartmall.test.JwtTestKeys;
// 引入 CartRepository，用于项目内模块类型。
import com.example.smartmall.trade.domain.CartRepository;
// 引入 RagConversationOwnerResolver，用于项目内模块类型。
import com.example.smartmall.rag.application.RagConversationOwnerResolver;
// 引入 RagConversationService，用于项目内模块类型。
import com.example.smartmall.rag.application.RagConversationService;
// 引入 RagChatStreamService，用于项目内模块类型。
import com.example.smartmall.rag.application.RagChatStreamService;
// 引入 ChatSession，用于项目内模块类型。
import com.example.smartmall.rag.domain.ChatSession;
// 引入 ConversationOwner，用于项目内模块类型。
import com.example.smartmall.rag.domain.ConversationOwner;
// 引入 RagFeedbackReason，用于项目内模块类型。
import com.example.smartmall.rag.domain.RagFeedbackReason;
// 引入 RagMessageFeedback，用于项目内模块类型。
import com.example.smartmall.rag.domain.RagMessageFeedback;
// 引入 RagMessageView，用于项目内模块类型。
import com.example.smartmall.rag.domain.RagMessageView;
// 引入 ChatMessageStatus，用于项目内模块类型。
import com.example.smartmall.rag.domain.ChatMessageStatus;
// 引入 ChatSenderType，用于项目内模块类型。
import com.example.smartmall.rag.domain.ChatSenderType;
// 引入 RagMessageCitation，用于项目内模块类型。
import com.example.smartmall.rag.domain.RagMessageCitation;
// 引入 Test，用于JUnit 测试生命周期。
import org.junit.jupiter.api.Test;
// 引入 Autowired，用于Spring 框架组件与集成接口。
import org.springframework.beans.factory.annotation.Autowired;
// 引入 AutoConfigureMockMvc，用于Spring 框架组件与集成接口。
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
// 引入 SpringBootTest，用于Spring 框架组件与集成接口。
import org.springframework.boot.test.context.SpringBootTest;
// 引入 ApplicationContext，用于Spring 框架组件与集成接口。
import org.springframework.context.ApplicationContext;
// 引入 JdbcTemplate，用于Spring 框架组件与集成接口。
import org.springframework.jdbc.core.JdbcTemplate;
// 引入 ActiveProfiles，用于Spring 框架组件与集成接口。
import org.springframework.test.context.ActiveProfiles;
// 引入 DynamicPropertyRegistry，用于Spring 框架组件与集成接口。
import org.springframework.test.context.DynamicPropertyRegistry;
// 引入 DynamicPropertySource，用于Spring 框架组件与集成接口。
import org.springframework.test.context.DynamicPropertySource;
// 引入 MockitoBean，用于Spring 框架组件与集成接口。
import org.springframework.test.context.bean.override.mockito.MockitoBean;
// 引入 MockMvc，用于Spring 框架组件与集成接口。
import org.springframework.test.web.servlet.MockMvc;
// 引入 SimpleGrantedAuthority，用于Spring 框架组件与集成接口。
import org.springframework.security.core.authority.SimpleGrantedAuthority;
// 引入 SseEmitter，用于Spring 框架组件与集成接口。
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;
// 引入 PublicProductSearchService，用于项目内模块类型。
import com.example.smartmall.search.application.PublicProductSearchService;
// 引入 PublicProductSearchResult，用于项目内模块类型。
import com.example.smartmall.search.application.PublicProductSearchResult;
// 引入 ProductSearchUnavailableException，用于项目内模块类型。
import com.example.smartmall.search.domain.ProductSearchUnavailableException;
// 静态引入 when，供下方测试断言、请求构造或辅助调用直接使用。
import static org.mockito.Mockito.when;
// 静态引入 any，供下方测试断言、请求构造或辅助调用直接使用。
import static org.mockito.ArgumentMatchers.any;
// 静态引入 anyLong，供下方测试断言、请求构造或辅助调用直接使用。
import static org.mockito.ArgumentMatchers.anyLong;
// 引入 List，用于集合、空值包装或通用工具。
import java.util.List;
// 引入 Map，用于集合、空值包装或通用工具。
import java.util.Map;
// 引入 LocalDateTime，用于时间表示与可替换时钟。
import java.time.LocalDateTime;
// 引入 PlatformTransactionManager，用于Spring 框架组件与集成接口。
import org.springframework.transaction.PlatformTransactionManager;

// 为测试启动 Spring Boot 应用上下文，具体 Web 模式和配置以参数为准。
@SpringBootTest
// 为测试装配 MockMvc，用于验证 MVC 路由和安全过滤器。
@AutoConfigureMockMvc
// 指定当前测试启用的 Spring 配置环境。
@ActiveProfiles("test")
// 验证 SmartMallApplication 的实现、边界和失败处理；下方用例给出具体场景。
class SmartMallApplicationTests {

    // 指定 Spring 使用此构造器注入依赖。
    @Autowired
    // 保存应用上下文（ApplicationContext）；由构造器或依赖注入提供。
    private ApplicationContext applicationContext;

    // 指定 Spring 使用此构造器注入依赖。
    @Autowired
    // 保存MVC测试客户端（MockMvc）；由构造器或依赖注入提供。
    private MockMvc mockMvc;

    // 在测试上下文中使用 Mockito 模拟对象替换该依赖。
    @MockitoBean
    // 保存userRegistrationRepository（MybatisUserRegistrationRepository）；由构造器或依赖注入提供。
    private MybatisUserRegistrationRepository userRegistrationRepository;

    // 在测试上下文中使用 Mockito 模拟对象替换该依赖。
    @MockitoBean
    // 保存userLoginRepository（MybatisUserLoginRepository）；由构造器或依赖注入提供。
    private MybatisUserLoginRepository userLoginRepository;

    // 在测试上下文中使用 Mockito 模拟对象替换该依赖。
    @MockitoBean
    // 保存authSessionRepository（MybatisAuthSessionRepository）；由构造器或依赖注入提供。
    private MybatisAuthSessionRepository authSessionRepository;

    // 在测试上下文中使用 Mockito 模拟对象替换该依赖。
    @MockitoBean
    // 保存rbacRepository（MybatisRbacRepository）；由构造器或依赖注入提供。
    private MybatisRbacRepository rbacRepository;

    // 在测试上下文中使用 Mockito 模拟对象替换该依赖。
    @MockitoBean
    // 保存rbacCache（RedisRbacCache）；由构造器或依赖注入提供。
    private RedisRbacCache rbacCache;

    // 在测试上下文中使用 Mockito 模拟对象替换该依赖。
    @MockitoBean
    // 保存userRoleAdministrationRepository（JdbcUserRoleAdministrationRepository）；由构造器或依赖注入提供。
    private JdbcUserRoleAdministrationRepository userRoleAdministrationRepository;

    // 在测试上下文中使用 Mockito 模拟对象替换该依赖。
    @MockitoBean
    // 保存userAddressRepository（JdbcUserAddressRepository）；由构造器或依赖注入提供。
    private JdbcUserAddressRepository userAddressRepository;

    // 在测试上下文中使用 Mockito 模拟对象替换该依赖。
    @MockitoBean
    // 保存userProfileRepository（JdbcUserProfileRepository）；由构造器或依赖注入提供。
    private JdbcUserProfileRepository userProfileRepository;

    // 在测试上下文中使用 Mockito 模拟对象替换该依赖。
    @MockitoBean
    // 保存auditLogRepository（AuditLogRepository）；由构造器或依赖注入提供。
    private AuditLogRepository auditLogRepository;

    // 在测试上下文中使用 Mockito 模拟对象替换该依赖。
    @MockitoBean
    // 保存adminHealthSnapshotPort（AdminHealthSnapshotPort）；由构造器或依赖注入提供。
    private AdminHealthSnapshotPort adminHealthSnapshotPort;

    // 在测试上下文中使用 Mockito 模拟对象替换该依赖。
    @MockitoBean
    // 保存alertEventRepository（AlertEventRepository）；由构造器或依赖注入提供。
    private AlertEventRepository alertEventRepository;

    // 在测试上下文中使用 Mockito 模拟对象替换该依赖。
    @MockitoBean
    // 保存inventoryManagementAccess（com.example.smartmall.fulfillment.domain.InventoryManagementAcce…）；由构造器或依赖注入提供。
    private com.example.smartmall.fulfillment.domain.InventoryManagementAccess inventoryManagementAccess;

    // 在测试上下文中使用 Mockito 模拟对象替换该依赖。
    @MockitoBean
    // 保存fulfillmentManagementAccess（com.example.smartmall.fulfillment.domain.FulfillmentManagementAc…）；由构造器或依赖注入提供。
    private com.example.smartmall.fulfillment.domain.FulfillmentManagementAccess fulfillmentManagementAccess;

    // 在测试上下文中使用 Mockito 模拟对象替换该依赖。
    @MockitoBean
    // 保存modelCallBudgetStatusPort（RedisModelCallBudget）；由构造器或依赖注入提供。
    private RedisModelCallBudget modelCallBudgetStatusPort;

    // 在测试上下文中使用 Mockito 模拟对象替换该依赖。
    @MockitoBean
    // 保存modelBudgetSettingsRepository（com.example.smartmall.admin.domain.ModelBudgetSettingsRepository）；由构造器或依赖注入提供。
    private com.example.smartmall.admin.domain.ModelBudgetSettingsRepository modelBudgetSettingsRepository;

    // 在测试上下文中使用 Mockito 模拟对象替换该依赖。
    @MockitoBean
    // 保存mcpToolRegistryService（McpToolRegistryService）；由构造器或依赖注入提供。
    private McpToolRegistryService mcpToolRegistryService;

    // 在测试上下文中使用 Mockito 模拟对象替换该依赖。
    @MockitoBean
    // 保存searchAnalyticsQueryService（SearchAnalyticsQueryService）；由构造器或依赖注入提供。
    private SearchAnalyticsQueryService searchAnalyticsQueryService;

    // 在测试上下文中使用 Mockito 模拟对象替换该依赖。
    @MockitoBean
    // 保存searchAnalyticsTrendService（SearchAnalyticsTrendService）；由构造器或依赖注入提供。
    private SearchAnalyticsTrendService searchAnalyticsTrendService;

    // 在测试上下文中使用 Mockito 模拟对象替换该依赖。
    @MockitoBean
    // 保存dictionaryRepository（JdbcDictionaryRepository）；由构造器或依赖注入提供。
    private JdbcDictionaryRepository dictionaryRepository;

    // 在测试上下文中使用 Mockito 模拟对象替换该依赖。
    @MockitoBean
    // 保存categoryRepository（JdbcCategoryRepository）；由构造器或依赖注入提供。
    private JdbcCategoryRepository categoryRepository;

    // 在测试上下文中使用 Mockito 模拟对象替换该依赖。
    @MockitoBean
    // 保存brandRepository（BrandRepository）；由构造器或依赖注入提供。
    private BrandRepository brandRepository;

    // 在测试上下文中使用 Mockito 模拟对象替换该依赖。
    @MockitoBean
    // 保存attributeRepository（AttributeRepository）；由构造器或依赖注入提供。
    private AttributeRepository attributeRepository;

    // 在测试上下文中使用 Mockito 模拟对象替换该依赖。
    @MockitoBean
    // 保存categoryAttributeRepository（CategoryAttributeRepository）；由构造器或依赖注入提供。
    private CategoryAttributeRepository categoryAttributeRepository;

    // 在测试上下文中使用 Mockito 模拟对象替换该依赖。
    @MockitoBean
    // 保存publicProductRepository（PublicProductRepository）；由构造器或依赖注入提供。
    private PublicProductRepository publicProductRepository;

    // 在测试上下文中使用 Mockito 模拟对象替换该依赖。
    @MockitoBean
    // 保存productAdministrationRepository（ProductAdministrationRepository）；由构造器或依赖注入提供。
    private ProductAdministrationRepository productAdministrationRepository;

    // 在测试上下文中使用 Mockito 模拟对象替换该依赖。
    @MockitoBean
    // 保存productWriteRepository（ProductWriteRepository）；由构造器或依赖注入提供。
    private ProductWriteRepository productWriteRepository;

    // 在测试上下文中使用 Mockito 模拟对象替换该依赖。
    @MockitoBean
    // 保存productSkuWriteRepository（ProductSkuWriteRepository）；由构造器或依赖注入提供。
    private ProductSkuWriteRepository productSkuWriteRepository;

    // 在测试上下文中使用 Mockito 模拟对象替换该依赖。
    @MockitoBean
    // 保存productMediaWriteRepository（ProductMediaWriteRepository）；由构造器或依赖注入提供。
    private ProductMediaWriteRepository productMediaWriteRepository;

    // 在测试上下文中使用 Mockito 模拟对象替换该依赖。
    @MockitoBean
    // 保存productStatusRepository（ProductStatusRepository）；由构造器或依赖注入提供。
    private ProductStatusRepository productStatusRepository;

    // 在测试上下文中使用 Mockito 模拟对象替换该依赖。
    @MockitoBean
    // 保存dictionaryCache（RedisDictionaryCache）；由构造器或依赖注入提供。
    private RedisDictionaryCache dictionaryCache;

    // 在测试上下文中使用 Mockito 模拟对象替换该依赖。
    @MockitoBean
    // 保存fileObjectRepository（FileObjectRepository）；由构造器或依赖注入提供。
    private FileObjectRepository fileObjectRepository;

    // 在测试上下文中使用 Mockito 模拟对象替换该依赖。
    @MockitoBean
    // 保存fileObjectWriteRepository（FileObjectWriteRepository）；由构造器或依赖注入提供。
    private FileObjectWriteRepository fileObjectWriteRepository;

    // 在测试上下文中使用 Mockito 模拟对象替换该依赖。
    @MockitoBean
    // 保存objectUrlSigner（ObjectUrlSigner）；由构造器或依赖注入提供。
    private ObjectUrlSigner objectUrlSigner;

    // 在测试上下文中使用 Mockito 模拟对象替换该依赖。
    @MockitoBean
    // 保存cartRepository（CartRepository）；由构造器或依赖注入提供。
    private CartRepository cartRepository;

    // 在测试上下文中使用 Mockito 模拟对象替换该依赖。
    @MockitoBean
    // 保存数据库查询模板（JdbcTemplate）；由构造器或依赖注入提供。
    private JdbcTemplate jdbcTemplate;

    // 在测试上下文中使用 Mockito 模拟对象替换该依赖。
    @MockitoBean
    // 保存transactionManager（PlatformTransactionManager）；由构造器或依赖注入提供。
    private PlatformTransactionManager transactionManager;

    // 在测试上下文中使用 Mockito 模拟对象替换该依赖。
    @MockitoBean
    // 保存assistantRequestRateGate（com.example.smartmall.shared.model.AssistantRequestRateGate）；由构造器或依赖注入提供。
    private com.example.smartmall.shared.model.AssistantRequestRateGate assistantRequestRateGate;

    // 在测试上下文中使用 Mockito 模拟对象替换该依赖。
    @MockitoBean
    // 保存publicProductSearchService（PublicProductSearchService）；由构造器或依赖注入提供。
    private PublicProductSearchService publicProductSearchService;

    // 在测试上下文中使用 Mockito 模拟对象替换该依赖。
    @MockitoBean
    // 保存ragConversationService（RagConversationService）；由构造器或依赖注入提供。
    private RagConversationService ragConversationService;

    // 在测试上下文中使用 Mockito 模拟对象替换该依赖。
    @MockitoBean
    // 保存ragConversationOwnerResolver（RagConversationOwnerResolver）；由构造器或依赖注入提供。
    private RagConversationOwnerResolver ragConversationOwnerResolver;

    // 在测试上下文中使用 Mockito 模拟对象替换该依赖。
    @MockitoBean
    // 保存ragChatStreamService（RagChatStreamService）；由构造器或依赖注入提供。
    private RagChatStreamService ragChatStreamService;

    // 在测试上下文中使用 Mockito 模拟对象替换该依赖。
    @MockitoBean
    // 保存knowledgePublication（com.example.smartmall.knowledge.application.KnowledgeVersionPubl…）；由构造器或依赖注入提供。
    private com.example.smartmall.knowledge.application.KnowledgeVersionPublicationService knowledgePublication;

    // 在测试上下文中使用 Mockito 模拟对象替换该依赖。
    @MockitoBean
    // 保存knowledgeJobs（com.example.smartmall.knowledge.application.KnowledgeIndexJobQue…）；由构造器或依赖注入提供。
    private com.example.smartmall.knowledge.application.KnowledgeIndexJobQueryService knowledgeJobs;

    // 在测试上下文中使用 Mockito 模拟对象替换该依赖。
    @MockitoBean
    // 保存knowledgePreview（com.example.smartmall.knowledge.application.KnowledgeChunkPrevie…）；由构造器或依赖注入提供。
    private com.example.smartmall.knowledge.application.KnowledgeChunkPreviewService knowledgePreview;

    // 向测试上下文动态注入当前测试依赖的连接或配置属性。
    @DynamicPropertySource
    // 为测试创建 JWT 签发者、受众及密钥编号等属性。
    static void jwtProperties(DynamicPropertyRegistry registry) {
        // 向当前集合加入元素：registry.add("smart-mall.security.secrets.jwt-private-key", JwtTestKeys::privateKey)。
        registry.add("smart-mall.security.secrets.jwt-private-key", JwtTestKeys::privateKey);
        // 向当前集合加入元素：registry.add("smart-mall.security.secrets.jwt-public-key", JwtTestKeys::publicKey)。
        registry.add("smart-mall.security.secrets.jwt-public-key", JwtTestKeys::publicKey);
    }

    // 标记一个由 JUnit 执行的测试场景。
    @Test
    // 验证商品搜索允许匿名 GET，拒绝未授权请求方式，并将依赖不可用转换为脱敏且可重试的响应。
    void searchIsAnonymousGetOnlyAndMapsUnavailableToRetryAfterWithoutLeakingDetails() throws Exception {
        // 配置依赖桩返回指定结果：when(publicProductSearchService.search(any(), any())).thenReturn(new PublicProductSearchResult(List…。
        when(publicProductSearchService.search(any(), any())).thenReturn(new PublicProductSearchResult(List.of(),
                // 将 `0, true, 1, 20, false, "BM25", false, null, false))` 作为当前调用的后续参数传入。
                0, true, 1, 20, false, "BM25", false, null, false));
        // 通过 MockMvc 执行测试 HTTP 请求，使其经过实际 MVC 与安全配置。
        mockMvc.perform(get("/api/v1/search/products").param("q", "耳机"))
                // 检查 HTTP 响应的状态、响应头或 JSON 字段：.andExpect(status().isOk()).andExpect(jsonPath("$.data.mode").value("BM25"))。
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.mode").value("BM25"))
                // 检查 HTTP 响应的状态、响应头或 JSON 字段：.andExpect(jsonPath("$.data.totalIsExact").value(true))。
                .andExpect(jsonPath("$.data.totalIsExact").value(true));
        // 配置依赖桩抛出指定异常，用于验证故障分支。
        when(publicProductSearchService.search(any(), any())).thenThrow(new ProductSearchUnavailableException());
        // 通过 MockMvc 执行测试 HTTP 请求，使其经过实际 MVC 与安全配置。
        mockMvc.perform(get("/api/v1/search/products").param("q", "耳机"))
                // 检查 HTTP 响应的状态、响应头或 JSON 字段：.andExpect(status().isServiceUnavailable()).andExpect(header().string("Retry-After", "5"))。
                .andExpect(status().isServiceUnavailable()).andExpect(header().string("Retry-After", "5"))
                // 检查 HTTP 响应的状态、响应头或 JSON 字段：.andExpect(jsonPath("$.code").value("ERR-009"))。
                .andExpect(jsonPath("$.code").value("ERR-009"))
                // 检查 HTTP 响应的状态、响应头或 JSON 字段：.andExpect(jsonPath("$.traceId").isNotEmpty())。
                .andExpect(jsonPath("$.traceId").isNotEmpty());
        // 检查 HTTP 响应的状态、响应头或 JSON 字段：mockMvc.perform(post("/api/v1/search/products")).andExpect(status().isUnauthorized())。
        mockMvc.perform(post("/api/v1/search/products")).andExpect(status().isUnauthorized());
        // 检查 HTTP 响应的状态、响应头或 JSON 字段：mockMvc.perform(get("/api/v1/search/products/diagnostics")).andExpect(status().isUnauthorized())。
        mockMvc.perform(get("/api/v1/search/products/diagnostics")).andExpect(status().isUnauthorized());
    }

    // 标记一个由 JUnit 执行的测试场景。
    @Test
    // 验证 Spring 应用上下文能够完成依赖装配。
    void contextLoads() {
        // 开始校验实际结果 applicationContext).isNotNull()，后续链式断言给出期望。
        assertThat(applicationContext).isNotNull();
        // 计算features（FeatureProperties）：`applicationContext.getBean(FeatureProperties.class)`。
        FeatureProperties features = applicationContext.getBean(FeatureProperties.class);
        // 开始校验实际结果 features.exchangeEnabled()).isFalse()，后续链式断言给出期望。
        assertThat(features.exchangeEnabled()).isFalse();
        // 开始校验实际结果 features.mcpEnabled()).isFalse()，后续链式断言给出期望。
        assertThat(features.mcpEnabled()).isFalse();
        // 开始校验实际结果 features.p2Enabled()).isFalse()，后续链式断言给出期望。
        assertThat(features.p2Enabled()).isFalse();
    }

    // 标记一个由 JUnit 执行的测试场景。
    @Test
    // 验证知识版本操作先要求权限，再校验并发版本令牌。
    void knowledgeVersionActionsRequirePermissionAndValidateConcurrencyToken() throws Exception {
        // 创建manager（var），初始化参数见当前表达式。
        var manager = jwt().jwt(token -> token.subject("7")).authorities(
                // 通过 `new org.springframework.security.core.authority.SimpleGrantedAuthority("knowledge:manage"))` 完成当前依赖调用或数据转换。
                new org.springframework.security.core.authority.SimpleGrantedAuthority("knowledge:manage"));
        // 为依赖调用设置当前测试需要的行为。
        when(knowledgePublication.publish(org.mockito.ArgumentMatchers.eq(22L), org.mockito.ArgumentMatchers.eq(0),
                // 通过 `any(com.example.smartmall.shared.security.CurrentPrincipal.class), org.mockito.ArgumentMatchers.anyBoolean(), any(com.example.smartmall.kno…` 完成当前依赖调用或数据转换。
                any(com.example.smartmall.shared.security.CurrentPrincipal.class), org.mockito.ArgumentMatchers.anyBoolean(), any(com.example.smartmall.knowledge.domain.KnowledgeVersionActionConsent.class)))
                // 配置依赖桩返回指定结果：.thenReturn(new com.example.smartmall.knowledge.domain.KnowledgeVersionActionResult(22, 33, "ACTIVE…。
                .thenReturn(new com.example.smartmall.knowledge.domain.KnowledgeVersionActionResult(22, 33, "ACTIVE", 1, null));
        // 逐个处理 `List.of("publish", "disable", "rollback")` 中的 action。
        for (String action : List.of("publish", "disable", "rollback")) {
            // 计算地址（String）：`"/api/v1/admin/knowledge/versions/22/" + action`。
            String url = "/api/v1/admin/knowledge/versions/22/" + action;
            // 通过 MockMvc 执行测试 HTTP 请求，使其经过实际 MVC 与安全配置。
            mockMvc.perform(post(url).contentType(APPLICATION_JSON).content("{\"expectedSourceVersion\":0}"))
                    // 检查 HTTP 响应的状态、响应头或 JSON 字段：.andExpect(status().isUnauthorized())。
                    .andExpect(status().isUnauthorized());
            // 通过 MockMvc 执行测试 HTTP 请求，使其经过实际 MVC 与安全配置。
            mockMvc.perform(post(url).with(jwt().jwt(token -> token.subject("7")))
                            // 通过 `.contentType(APPLICATION_JSON).content("{\"expectedSourceVersion\":0}"))` 配置或转换当前链中的结果。
                            .contentType(APPLICATION_JSON).content("{\"expectedSourceVersion\":0}"))
                    // 检查 HTTP 响应的状态、响应头或 JSON 字段：.andExpect(status().isForbidden())。
                    .andExpect(status().isForbidden());
            // 通过 MockMvc 执行测试 HTTP 请求，使其经过实际 MVC 与安全配置。
            mockMvc.perform(post(url).with(manager).contentType(APPLICATION_JSON).content("{}"))
                    // 检查 HTTP 响应的状态、响应头或 JSON 字段：.andExpect(status().isBadRequest())。
                    .andExpect(status().isBadRequest());
            // 通过 MockMvc 执行测试 HTTP 请求，使其经过实际 MVC 与安全配置。
            mockMvc.perform(post(url).with(manager).contentType(APPLICATION_JSON).content("{\"expectedSourceVersion\":-1}"))
                    // 检查 HTTP 响应的状态、响应头或 JSON 字段：.andExpect(status().isBadRequest())。
                    .andExpect(status().isBadRequest());
        }
        // 通过 MockMvc 执行测试 HTTP 请求，使其经过实际 MVC 与安全配置。
        mockMvc.perform(post("/api/v1/admin/knowledge/versions/22/publish").with(manager)
                        // 通过 `.contentType(APPLICATION_JSON).content("{\"expectedSourceVersion\":0,\"confirmation\":\"PUBLISH_KNOWLEDGE_VERSION:22:0\…` 配置或转换当前链中的结果。
                        .contentType(APPLICATION_JSON).content("{\"expectedSourceVersion\":0,\"confirmation\":\"PUBLISH_KNOWLEDGE_VERSION:22:0\"}"))
                // 检查 HTTP 响应的状态、响应头或 JSON 字段：.andExpect(status().isOk()).andExpect(jsonPath("$.data.versionId").value("22"))。
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.versionId").value("22"))
                // 检查 HTTP 响应的状态、响应头或 JSON 字段：.andExpect(jsonPath("$.data.sourceVersion").value(1))。
                .andExpect(jsonPath("$.data.sourceVersion").value(1));
        // 通过 MockMvc 执行测试 HTTP 请求，使其经过实际 MVC 与安全配置。
        mockMvc.perform(post("/api/v1/admin/knowledge/versions/0/publish").with(manager)
                        // 通过 `.contentType(APPLICATION_JSON).content("{\"expectedSourceVersion\":0}"))` 配置或转换当前链中的结果。
                        .contentType(APPLICATION_JSON).content("{\"expectedSourceVersion\":0}"))
                // 检查 HTTP 响应的状态、响应头或 JSON 字段：.andExpect(status().isBadRequest())。
                .andExpect(status().isBadRequest());
    }

    // 标记一个由 JUnit 执行的测试场景。
    @Test
    // 验证知识任务与预览路由能够在授权通过后到达对应控制器。
    void knowledgeJobAndPreviewRoutesReachAuthorizedControllers() throws Exception {
        // 创建manager（var），初始化参数见当前表达式。
        var manager = jwt().jwt(token -> token.subject("7")).authorities(
                // 通过 `new org.springframework.security.core.authority.SimpleGrantedAuthority("knowledge:manage"))` 完成当前依赖调用或数据转换。
                new org.springframework.security.core.authority.SimpleGrantedAuthority("knowledge:manage"));
        // 为依赖调用设置当前测试需要的行为。
        when(knowledgeJobs.list(any(), any(), any(), any(), any()))
                // 配置依赖桩返回指定结果：.thenReturn(new com.example.smartmall.knowledge.domain.KnowledgeIndexJobPage(List.of(), 0, 1, 20))。
                .thenReturn(new com.example.smartmall.knowledge.domain.KnowledgeIndexJobPage(List.of(), 0, 1, 20));
        // 配置依赖桩返回指定结果：when(knowledgeJobs.retry("11")).thenReturn(new com.example.smartmall.knowledge.domain.KnowledgeInde…。
        when(knowledgeJobs.retry("11")).thenReturn(new com.example.smartmall.knowledge.domain.KnowledgeIndexJobRetryResult(
                // 通过 `11L, "RETRY_WAIT", LocalDateTime.of(2026, 10, 19, 6, 0)))` 完成当前依赖调用或数据转换。
                11L, "RETRY_WAIT", LocalDateTime.of(2026, 10, 19, 6, 0)));
        // 为依赖调用设置当前测试需要的行为。
        when(knowledgePreview.preview(org.mockito.ArgumentMatchers.eq("22"), any(), any()))
                // 配置依赖桩返回指定结果：.thenReturn(new com.example.smartmall.knowledge.application.KnowledgeChunkPreviewService.KnowledgeC…。
                .thenReturn(new com.example.smartmall.knowledge.application.KnowledgeChunkPreviewService.KnowledgeChunkPreview(
                        // 提供当前调用所需的固定文本或字段值；内容保持原有接口或测试约定。
                        "test", false, 0, List.of(), 1, 20));
        // 检查 HTTP 响应的状态、响应头或 JSON 字段：mockMvc.perform(get("/api/v1/admin/knowledge/jobs").with(manager)).andExpect(status().isOk())。
        mockMvc.perform(get("/api/v1/admin/knowledge/jobs").with(manager)).andExpect(status().isOk());
        // 检查 HTTP 响应的状态、响应头或 JSON 字段：mockMvc.perform(post("/api/v1/admin/knowledge/jobs/11/retry").with(manager)).andExpect(status().isAccepted())。
        mockMvc.perform(post("/api/v1/admin/knowledge/jobs/11/retry").with(manager)).andExpect(status().isAccepted());
        // 通过 MockMvc 执行测试 HTTP 请求，使其经过实际 MVC 与安全配置。
        mockMvc.perform(get("/api/v1/admin/knowledge/versions/22/chunks/preview").with(manager))
                // 检查 HTTP 响应的状态、响应头或 JSON 字段：.andExpect(status().isOk())。
                .andExpect(status().isOk());
        // 通过 MockMvc 执行测试 HTTP 请求，使其经过实际 MVC 与安全配置。
        mockMvc.perform(get("/api/v1/admin/knowledge/jobs").with(jwt().jwt(token -> token.subject("7"))))
                // 检查 HTTP 响应的状态、响应头或 JSON 字段：.andExpect(status().isForbidden())。
                .andExpect(status().isForbidden());
    }

    // 标记一个由 JUnit 执行的测试场景。
    @Test
    // 验证创建助手会话要求 JWT 身份，并使用不透明会话编号。
    void assistantSessionCreationRequiresJwtAndReturnsOpaqueSessionNo() throws Exception {
        // 创建owner（ConversationOwner），初始化参数见当前表达式。
        ConversationOwner owner = new ConversationOwner(7001L, null);
        // 创建会话（ChatSession），初始化参数见当前表达式。
        ChatSession session = new ChatSession(
                // 将 7101L 作为当前调用的后续参数传入。
                7101L,
                // 提供当前调用所需的固定文本或字段值；内容保持原有接口或测试约定。
                "01K80000000000000000000031",
                // 将 7001L 作为当前调用的后续参数传入。
                7001L,
                // 将 42L 作为当前调用的后续参数传入。
                42L,
                // 提供当前调用所需的固定文本或字段值；内容保持原有接口或测试约定。
                "Headphones",
                // 提供当前调用所需的固定文本或字段值；内容保持原有接口或测试约定。
                "ACTIVE",
                // 通过 `LocalDateTime.of(2026, 10, 17, 12, 0),` 完成当前依赖调用或数据转换。
                LocalDateTime.of(2026, 10, 17, 12, 0),
                // 通过 `LocalDateTime.of(2026, 11, 16, 12, 0),` 完成当前依赖调用或数据转换。
                LocalDateTime.of(2026, 11, 16, 12, 0),
                // 将 0 作为当前调用的后续参数传入。
                0,
                // 通过 `LocalDateTime.of(2026, 10, 17, 12, 0),` 完成当前依赖调用或数据转换。
                LocalDateTime.of(2026, 10, 17, 12, 0),
                // 通过 `LocalDateTime.of(2026, 10, 17, 12, 0))` 完成当前依赖调用或数据转换。
                LocalDateTime.of(2026, 10, 17, 12, 0));
        // 配置依赖桩返回指定结果：when(ragConversationOwnerResolver.requireAuthenticatedOwner()).thenReturn(owner)。
        when(ragConversationOwnerResolver.requireAuthenticatedOwner()).thenReturn(owner);
        // 配置依赖桩返回指定结果：when(ragConversationOwnerResolver.resolve(any(), any())).thenReturn(owner)。
        when(ragConversationOwnerResolver.resolve(any(), any())).thenReturn(owner);
        // 配置依赖桩返回指定结果：when(ragConversationOwnerResolver.resolveExisting(any())).thenReturn(owner)。
        when(ragConversationOwnerResolver.resolveExisting(any())).thenReturn(owner);
        // 配置依赖桩返回指定结果：when(ragConversationOwnerResolver.resolveGuestOwner(any())).thenReturn(new ConversationOwner(null, …。
        when(ragConversationOwnerResolver.resolveGuestOwner(any())).thenReturn(new ConversationOwner(null, new byte[32]));
        // 为依赖调用设置当前测试需要的行为。
        when(ragConversationService.createSession(any(ConversationOwner.class), any(), any()))
                // 配置依赖桩返回指定结果：.thenReturn(session)。
                .thenReturn(session);
        // 为依赖调用设置当前测试需要的行为。
        when(ragConversationService.listSessions(any(ConversationOwner.class), org.mockito.ArgumentMatchers.eq(20)))
                // 配置依赖桩返回指定结果：.thenReturn(List.of(session))。
                .thenReturn(List.of(session));

        // 通过 MockMvc 执行测试 HTTP 请求，使其经过实际 MVC 与安全配置。
        mockMvc.perform(post("/api/v1/assistant/sessions")
                        // 通过 `.with(jwt().jwt(token -> token.subject("7001")))` 配置或转换当前链中的结果。
                        .with(jwt().jwt(token -> token.subject("7001")))
                        // 通过 `.contentType(APPLICATION_JSON)` 配置或转换当前链中的结果。
                        .contentType(APPLICATION_JSON)
                        // 通过 `.content("{\"productId\":\"42\",\"title\":\"Headphones\"}"))` 配置或转换当前链中的结果。
                        .content("{\"productId\":\"42\",\"title\":\"Headphones\"}"))
                // 检查 HTTP 响应的状态、响应头或 JSON 字段：.andExpect(status().isCreated())。
                .andExpect(status().isCreated())
                // 检查 HTTP 响应的状态、响应头或 JSON 字段：.andExpect(jsonPath("$.data.sessionId").value("01K80000000000000000000031"))。
                .andExpect(jsonPath("$.data.sessionId").value("01K80000000000000000000031"))
                // 检查 HTTP 响应的状态、响应头或 JSON 字段：.andExpect(jsonPath("$.data.productId").value("42"))。
                .andExpect(jsonPath("$.data.productId").value("42"))
                // 检查 HTTP 响应的状态、响应头或 JSON 字段：.andExpect(jsonPath("$.data.status").value("ACTIVE"))。
                .andExpect(jsonPath("$.data.status").value("ACTIVE"));

        // 通过 MockMvc 执行测试 HTTP 请求，使其经过实际 MVC 与安全配置。
        mockMvc.perform(get("/api/v1/assistant/sessions")
                        // 通过 `.with(jwt().jwt(token -> token.subject("7001"))))` 配置或转换当前链中的结果。
                        .with(jwt().jwt(token -> token.subject("7001"))))
                // 检查 HTTP 响应的状态、响应头或 JSON 字段：.andExpect(status().isOk())。
                .andExpect(status().isOk())
                // 检查 HTTP 响应的状态、响应头或 JSON 字段：.andExpect(jsonPath("$.data.items[0].sessionId").value("01K80000000000000000000031"))。
                .andExpect(jsonPath("$.data.items[0].sessionId").value("01K80000000000000000000031"))
                // 检查 HTTP 响应的状态、响应头或 JSON 字段：.andExpect(jsonPath("$.data.hasMore").value(false))。
                .andExpect(jsonPath("$.data.hasMore").value(false));

        // 通过 MockMvc 执行测试 HTTP 请求，使其经过实际 MVC 与安全配置。
        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        // 通过 `.delete("/api/v1/assistant/sessions/01K80000000000000000000031")` 配置或转换当前链中的结果。
                        .delete("/api/v1/assistant/sessions/01K80000000000000000000031")
                        // 通过 `.with(jwt().jwt(token -> token.subject("7001"))))` 配置或转换当前链中的结果。
                        .with(jwt().jwt(token -> token.subject("7001"))))
                // 检查 HTTP 响应的状态、响应头或 JSON 字段：.andExpect(status().isOk())。
                .andExpect(status().isOk());

        // 通过 MockMvc 执行测试 HTTP 请求，使其经过实际 MVC 与安全配置。
        mockMvc.perform(post("/api/v1/assistant/sessions")
                        // 通过 `.contentType(APPLICATION_JSON)` 配置或转换当前链中的结果。
                        .contentType(APPLICATION_JSON)
                        // 通过 `.content("{}"))` 配置或转换当前链中的结果。
                        .content("{}"))
                // 检查 HTTP 响应的状态、响应头或 JSON 字段：.andExpect(status().isCreated())。
                .andExpect(status().isCreated())
                // 检查 HTTP 响应的状态、响应头或 JSON 字段：.andExpect(jsonPath("$.data.sessionId").value("01K80000000000000000000031"))。
                .andExpect(jsonPath("$.data.sessionId").value("01K80000000000000000000031"));

        // 通过 MockMvc 执行测试 HTTP 请求，使其经过实际 MVC 与安全配置。
        mockMvc.perform(post("/api/v1/assistant/sessions/01K80000000000000000000031/claim")
                        // 通过 `.with(jwt().jwt(token -> token.subject("7001"))))` 配置或转换当前链中的结果。
                        .with(jwt().jwt(token -> token.subject("7001"))))
                // 检查 HTTP 响应的状态、响应头或 JSON 字段：.andExpect(status().isOk())。
                .andExpect(status().isOk());
    }

    // 标记一个由 JUnit 执行的测试场景。
    @Test
    // 验证反馈接口接受解析后的会话所有者，并拒绝缺少归属证明的请求。
    void assistantFeedbackAcceptsResolvedOwnerAndRejectsMissingProof() throws Exception {
        // 创建owner（ConversationOwner），初始化参数见当前表达式。
        ConversationOwner owner = new ConversationOwner(7001L, null);
        // 创建feedback（RagMessageFeedback），初始化参数见当前表达式。
        RagMessageFeedback feedback = new RagMessageFeedback(7201L,
                // 提供当前调用所需的固定文本或字段值；内容保持原有接口或测试约定。
                "01K80000000000000000000032", 7301L, 7001L, 1,
                // 将 `RagFeedbackReason.NOT_RELEVANT, "too broad"` 作为当前调用的后续参数传入。
                RagFeedbackReason.NOT_RELEVANT, "too broad",
                // 通过 `LocalDateTime.of(2026, 10, 17, 12, 0))` 完成当前依赖调用或数据转换。
                LocalDateTime.of(2026, 10, 17, 12, 0));
        // 配置依赖桩返回指定结果：when(ragConversationOwnerResolver.requireAuthenticatedOwner()).thenReturn(owner)。
        when(ragConversationOwnerResolver.requireAuthenticatedOwner()).thenReturn(owner);
        // 配置依赖桩返回指定结果：when(ragConversationOwnerResolver.resolveExisting(any())).thenReturn(owner)。
        when(ragConversationOwnerResolver.resolveExisting(any())).thenReturn(owner);
        // 为依赖调用设置当前测试需要的行为。
        when(ragConversationService.saveFeedback("01K80000000000000000000032", owner, 1,
                // 提供当前调用所需的固定文本或字段值；内容保持原有接口或测试约定。
                "NOT_RELEVANT", "too broad")).thenReturn(feedback);

        // 通过 MockMvc 执行测试 HTTP 请求，使其经过实际 MVC 与安全配置。
        mockMvc.perform(post("/api/v1/assistant/feedback")
                        // 通过 `.with(jwt().jwt(token -> token.subject("7001")))` 配置或转换当前链中的结果。
                        .with(jwt().jwt(token -> token.subject("7001")))
                        // 通过 `.contentType(APPLICATION_JSON)` 配置或转换当前链中的结果。
                        .contentType(APPLICATION_JSON)
                        // 通过 `.content("{\"messageId\":\"01K80000000000000000000032\","` 配置或转换当前链中的结果。
                        .content("{\"messageId\":\"01K80000000000000000000032\","
                                // 继续拼接当前表达式所需的文本或数值：+ "\"rating\":1,\"reason\":\"NOT_RELEVANT\","。
                                + "\"rating\":1,\"reason\":\"NOT_RELEVANT\","
                                // 继续拼接当前表达式所需的文本或数值：+ "\"comment\":\"too broad\"}"))。
                                + "\"comment\":\"too broad\"}"))
                // 检查 HTTP 响应的状态、响应头或 JSON 字段：.andExpect(status().isOk())。
                .andExpect(status().isOk())
                // 检查 HTTP 响应的状态、响应头或 JSON 字段：.andExpect(jsonPath("$.data.feedbackId").value("7201"))。
                .andExpect(jsonPath("$.data.feedbackId").value("7201"))
                // 检查 HTTP 响应的状态、响应头或 JSON 字段：.andExpect(jsonPath("$.data.messageId").value("01K80000000000000000000032"))。
                .andExpect(jsonPath("$.data.messageId").value("01K80000000000000000000032"))
                // 检查 HTTP 响应的状态、响应头或 JSON 字段：.andExpect(jsonPath("$.data.rating").value(1))。
                .andExpect(jsonPath("$.data.rating").value(1))
                // 检查 HTTP 响应的状态、响应头或 JSON 字段：.andExpect(jsonPath("$.data.reason").value("NOT_RELEVANT"))。
                .andExpect(jsonPath("$.data.reason").value("NOT_RELEVANT"));

        // 配置依赖桩抛出指定异常，用于验证故障分支。
        when(ragConversationOwnerResolver.resolveExisting(any())).thenThrow(
                // 通过 `new com.example.smartmall.shared.error.ApiException(` 完成当前依赖调用或数据转换。
                new com.example.smartmall.shared.error.ApiException(
                        // 将 `com.example.smartmall.shared.error.ErrorCode.UNAUTHORIZED, "Owner proof is required."))` 作为当前调用的后续参数传入。
                        com.example.smartmall.shared.error.ErrorCode.UNAUTHORIZED, "Owner proof is required."));
        // 通过 MockMvc 执行测试 HTTP 请求，使其经过实际 MVC 与安全配置。
        mockMvc.perform(post("/api/v1/assistant/feedback")
                        // 通过 `.contentType(APPLICATION_JSON)` 配置或转换当前链中的结果。
                        .contentType(APPLICATION_JSON)
                        // 通过 `.content("{\"messageId\":\"01K80000000000000000000032\",\"rating\":1}"))` 配置或转换当前链中的结果。
                        .content("{\"messageId\":\"01K80000000000000000000032\",\"rating\":1}"))
                // 检查 HTTP 响应的状态、响应头或 JSON 字段：.andExpect(status().isUnauthorized())。
                .andExpect(status().isUnauthorized());
    }

    // 标记一个由 JUnit 执行的测试场景。
    @Test
    // 验证持有正确归属证明的游客无需 JWT 也可提交反馈。
    void assistantFeedbackAcceptsGuestOwnerWithoutJwt() throws Exception {
        // 创建guest（var），初始化参数见当前表达式。
        var guest = new ConversationOwner(null, new byte[32]);
        // 配置依赖桩返回指定结果：when(ragConversationOwnerResolver.resolveExisting(any())).thenReturn(guest)。
        when(ragConversationOwnerResolver.resolveExisting(any())).thenReturn(guest);
        // 为依赖调用设置当前测试需要的行为。
        when(ragConversationService.saveFeedback("01K80000000000000000000032", guest, -1, null, null))
                // 配置依赖桩返回指定结果：.thenReturn(new RagMessageFeedback(7202L, "01K80000000000000000000032", 7301L,。
                .thenReturn(new RagMessageFeedback(7202L, "01K80000000000000000000032", 7301L,
                        // 通过 `null, -1, null, null, LocalDateTime.of(2026, 10, 19, 12, 0)))` 完成当前依赖调用或数据转换。
                        null, -1, null, null, LocalDateTime.of(2026, 10, 19, 12, 0)));
        // 通过 MockMvc 执行测试 HTTP 请求，使其经过实际 MVC 与安全配置。
        mockMvc.perform(post("/api/v1/assistant/feedback")
                        // 通过 `.cookie(new jakarta.servlet.http.Cookie("rag_guest_key", "A".repeat(43)))` 配置或转换当前链中的结果。
                        .cookie(new jakarta.servlet.http.Cookie("rag_guest_key", "A".repeat(43)))
                        // 通过 `.contentType(APPLICATION_JSON)` 配置或转换当前链中的结果。
                        .contentType(APPLICATION_JSON)
                        // 通过 `.content("{\"messageId\":\"01K80000000000000000000032\",\"rating\":-1}"))` 配置或转换当前链中的结果。
                        .content("{\"messageId\":\"01K80000000000000000000032\",\"rating\":-1}"))
                // 检查 HTTP 响应的状态、响应头或 JSON 字段：.andExpect(status().isOk())。
                .andExpect(status().isOk())
                // 检查 HTTP 响应的状态、响应头或 JSON 字段：.andExpect(jsonPath("$.data.feedbackId").value("7202"))。
                .andExpect(jsonPath("$.data.feedbackId").value("7202"))
                // 检查 HTTP 响应的状态、响应头或 JSON 字段：.andExpect(jsonPath("$.data.rating").value(-1))。
                .andExpect(jsonPath("$.data.rating").value(-1));
    }

    // 标记一个由 JUnit 执行的测试场景。
    @Test
    // 验证消息历史按解析后的归属读取，并返回回答引用。
    void assistantMessageHistoryAcceptsResolvedOwnerAndReturnsCitations() throws Exception {
        // 创建owner（ConversationOwner），初始化参数见当前表达式。
        ConversationOwner owner = new ConversationOwner(7001L, null);
        // 创建消息（RagMessageView），初始化参数见当前表达式。
        RagMessageView message = new RagMessageView("01K80000000000000000000033", 0,
                // 将 `ChatSenderType.ASSISTANT, "answer", ChatMessageStatus.COMPLETED` 作为当前调用的后续参数传入。
                ChatSenderType.ASSISTANT, "answer", ChatMessageStatus.COMPLETED,
                // 通过 `LocalDateTime.of(2026, 10, 17, 12, 0), List.of(new RagMessageCitation(7401L, 1,` 完成当前依赖调用或数据转换。
                LocalDateTime.of(2026, 10, 17, 12, 0), List.of(new RagMessageCitation(7401L, 1,
                        // 提供当前调用所需的固定文本或字段值；内容保持原有接口或测试约定。
                        "Returns policy", 2, 3, "Seven days", null)),null);
        // 配置依赖桩返回指定结果：when(ragConversationOwnerResolver.requireAuthenticatedOwner()).thenReturn(owner)。
        when(ragConversationOwnerResolver.requireAuthenticatedOwner()).thenReturn(owner);
        // 配置依赖桩返回指定结果：when(ragConversationOwnerResolver.resolveExisting(any())).thenReturn(owner)。
        when(ragConversationOwnerResolver.resolveExisting(any())).thenReturn(owner);
        // 为依赖调用设置当前测试需要的行为。
        when(ragConversationService.listMessages("01K80000000000000000000031", owner, 50))
                // 配置依赖桩返回指定结果：.thenReturn(List.of(message))。
                .thenReturn(List.of(message));

        // 通过 MockMvc 执行测试 HTTP 请求，使其经过实际 MVC 与安全配置。
        mockMvc.perform(get("/api/v1/assistant/sessions/01K80000000000000000000031/messages")
                        // 通过 `.with(jwt().jwt(token -> token.subject("7001"))))` 配置或转换当前链中的结果。
                        .with(jwt().jwt(token -> token.subject("7001"))))
                // 检查 HTTP 响应的状态、响应头或 JSON 字段：.andExpect(status().isOk())。
                .andExpect(status().isOk())
                // 检查 HTTP 响应的状态、响应头或 JSON 字段：.andExpect(jsonPath("$.data.items[0].messageId").value("01K80000000000000000000033"))。
                .andExpect(jsonPath("$.data.items[0].messageId").value("01K80000000000000000000033"))
                // 检查 HTTP 响应的状态、响应头或 JSON 字段：.andExpect(jsonPath("$.data.items[0].senderType").value("ASSISTANT"))。
                .andExpect(jsonPath("$.data.items[0].senderType").value("ASSISTANT"))
                // 检查 HTTP 响应的状态、响应头或 JSON 字段：.andExpect(jsonPath("$.data.items[0].citations[0].sourceTitle").value("Returns policy"))。
                .andExpect(jsonPath("$.data.items[0].citations[0].sourceTitle").value("Returns policy"))
                // 检查 HTTP 响应的状态、响应头或 JSON 字段：.andExpect(jsonPath("$.data.hasMore").value(false))。
                .andExpect(jsonPath("$.data.hasMore").value(false));

        // 通过 MockMvc 执行测试 HTTP 请求，使其经过实际 MVC 与安全配置。
        mockMvc.perform(get("/api/v1/assistant/sessions/01K80000000000000000000031/messages"))
                // 检查 HTTP 响应的状态、响应头或 JSON 字段：.andExpect(status().isOk())。
                .andExpect(status().isOk());
    }

    // 标记一个由 JUnit 执行的测试场景。
    @Test
    // 验证重放接口传递 Last-Event-ID，并支持游客归属解析。
    void assistantReplayEndpointUsesLastEventIdAndAllowsGuestOwnerResolution() throws Exception {
        // 创建owner（ConversationOwner），初始化参数见当前表达式。
        ConversationOwner owner = new ConversationOwner(null, new byte[32]);
        // 计算请求追踪号（String）：`"01K80000000000000000000031"`。
        String traceId = "01K80000000000000000000031";
        // 计算lastEventId（String）：`"01K80000000000000000000032"`。
        String lastEventId = "01K80000000000000000000032";
        // 创建emitter（SseEmitter），初始化参数见当前表达式。
        SseEmitter emitter = new SseEmitter(1_000L);
        // 配置依赖桩返回指定结果：when(ragConversationOwnerResolver.resolveExisting(any())).thenReturn(owner)。
        when(ragConversationOwnerResolver.resolveExisting(any())).thenReturn(owner);
        // 配置依赖桩返回指定结果：when(ragChatStreamService.replay(traceId, lastEventId, owner)).thenReturn(emitter)。
        when(ragChatStreamService.replay(traceId, lastEventId, owner)).thenReturn(emitter);

        // 通过 MockMvc 执行测试 HTTP 请求，使其经过实际 MVC 与安全配置。
        mockMvc.perform(get("/api/v1/assistant/chat/stream/{traceId}/replay", traceId)
                        // 通过 `.header("Last-Event-ID", lastEventId))` 配置或转换当前链中的结果。
                        .header("Last-Event-ID", lastEventId))
                // 检查 HTTP 响应的状态、响应头或 JSON 字段：.andExpect(status().isOk())。
                .andExpect(status().isOk())
                // 检查 HTTP 响应的状态、响应头或 JSON 字段：.andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.request()。
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.request()
                        // 通过 `.asyncStarted())` 配置或转换当前链中的结果。
                        .asyncStarted());

        // 核对模拟依赖的调用及次数：org.mockito.Mockito.verify(ragChatStreamService).replay(traceId, lastEventId, owner)。
        org.mockito.Mockito.verify(ragChatStreamService).replay(traceId, lastEventId, owner);
    }

    // 标记一个由 JUnit 执行的测试场景。
    @Test
    // 验证浅层健康检查允许匿名请求，并返回请求追踪号。
    void shallowHealthIsPublicAndTraced() throws Exception {
        // 通过 MockMvc 执行测试 HTTP 请求，使其经过实际 MVC 与安全配置。
        mockMvc.perform(get("/actuator/health"))
                // 检查 HTTP 响应的状态、响应头或 JSON 字段：.andExpect(status().isOk())。
                .andExpect(status().isOk())
                // 检查 HTTP 响应的状态、响应头或 JSON 字段：.andExpect(header().string("X-Trace-Id", org.hamcrest.Matchers.matchesPattern(。
                .andExpect(header().string("X-Trace-Id", org.hamcrest.Matchers.matchesPattern(
                        // 提供当前调用所需的固定文本或字段值；内容保持原有接口或测试约定。
                        "[0-9A-HJKMNP-TV-Z]{26}")))
                // 检查 HTTP 响应的状态、响应头或 JSON 字段：.andExpect(header().string("X-Content-Type-Options", "nosniff"))。
                .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                // 检查 HTTP 响应的状态、响应头或 JSON 字段：.andExpect(header().string("X-Frame-Options", "DENY"))。
                .andExpect(header().string("X-Frame-Options", "DENY"))
                // 检查 HTTP 响应的状态、响应头或 JSON 字段：.andExpect(header().string("Referrer-Policy", "no-referrer"))。
                .andExpect(header().string("Referrer-Policy", "no-referrer"))
                // 检查 HTTP 响应的状态、响应头或 JSON 字段：.andExpect(jsonPath("$.status").value("UP"))。
                .andExpect(jsonPath("$.status").value("UP"));
    }

    // 标记一个由 JUnit 执行的测试场景。
    @Test
    // 验证管理健康接口要求 health:read 权限，并隐藏底层 Actuator 详情。
    void adminHealthRequiresHealthReadAndDoesNotExposeActuatorDetails() throws Exception {
        // 通过 MockMvc 执行测试 HTTP 请求，使其经过实际 MVC 与安全配置。
        mockMvc.perform(get("/api/v1/admin/platform/health"))
                // 检查 HTTP 响应的状态、响应头或 JSON 字段：.andExpect(status().isUnauthorized())。
                .andExpect(status().isUnauthorized());
        // 通过 MockMvc 执行测试 HTTP 请求，使其经过实际 MVC 与安全配置。
        mockMvc.perform(get("/api/v1/admin/platform/health").with(jwt()))
                // 检查 HTTP 响应的状态、响应头或 JSON 字段：.andExpect(status().isForbidden())。
                .andExpect(status().isForbidden());
        // 配置依赖桩返回指定结果：when(adminHealthSnapshotPort.mayRead(anyLong())).thenReturn(true)。
        when(adminHealthSnapshotPort.mayRead(anyLong())).thenReturn(true);
        // 配置依赖桩返回指定结果：when(adminHealthSnapshotPort.snapshot()).thenReturn(new AdminHealthSnapshotPort.AdminHealthSnapshot(。
        when(adminHealthSnapshotPort.snapshot()).thenReturn(new AdminHealthSnapshotPort.AdminHealthSnapshot(
                // 提供当前调用所需的固定文本或字段值；内容保持原有接口或测试约定。
                "UP", Map.of("application", "UP"),
                // 通过 `Map.of("chat", new AdminHealthSnapshotPort.ModelSnapshot("NOT_CONFIGURED", null, null))))` 完成当前依赖调用或数据转换。
                Map.of("chat", new AdminHealthSnapshotPort.ModelSnapshot("NOT_CONFIGURED", null, null))));
        // 配置依赖桩返回指定结果：when(adminHealthSnapshotPort.taskSnapshot()).thenReturn(。
        when(adminHealthSnapshotPort.taskSnapshot()).thenReturn(
                // 通过 `new AdminHealthSnapshotPort.AdminTaskSnapshot(List.of(), List.of()))` 完成当前依赖调用或数据转换。
                new AdminHealthSnapshotPort.AdminTaskSnapshot(List.of(), List.of()));
        // 通过 MockMvc 执行测试 HTTP 请求，使其经过实际 MVC 与安全配置。
        mockMvc.perform(get("/api/v1/admin/platform/health")
                        // 通过 `.with(jwt().jwt(token -> token.subject("7"))` 配置或转换当前链中的结果。
                        .with(jwt().jwt(token -> token.subject("7"))
                                // 通过 `.authorities(new SimpleGrantedAuthority("health:read"))))` 配置或转换当前链中的结果。
                                .authorities(new SimpleGrantedAuthority("health:read"))))
                // 检查 HTTP 响应的状态、响应头或 JSON 字段：.andExpect(status().isOk())。
                .andExpect(status().isOk())
                // 检查 HTTP 响应的状态、响应头或 JSON 字段：.andExpect(jsonPath("$.data.status").exists())。
                .andExpect(jsonPath("$.data.status").exists())
                // 检查 HTTP 响应的状态、响应头或 JSON 字段：.andExpect(jsonPath("$.data.components").exists())。
                .andExpect(jsonPath("$.data.components").exists())
                // 检查 HTTP 响应的状态、响应头或 JSON 字段：.andExpect(jsonPath("$.data.models.chat.status").exists())。
                .andExpect(jsonPath("$.data.models.chat.status").exists())
                // 检查 HTTP 响应的状态、响应头或 JSON 字段：.andExpect(jsonPath("$.data.models.chat.apiKey").doesNotExist())。
                .andExpect(jsonPath("$.data.models.chat.apiKey").doesNotExist())
                // 检查 HTTP 响应的状态、响应头或 JSON 字段：.andExpect(jsonPath("$.data.checkedAt").exists())。
                .andExpect(jsonPath("$.data.checkedAt").exists());
    }

    // 标记一个由 JUnit 执行的测试场景。
    @Test
    // 验证审计接口权限，以及游标分页和导出请求的响应结构。
    void auditEndpointsRequireAuditReadAndExposeCursorPageAndExportRequest() throws Exception {
        // 配置依赖桩返回指定结果：when(auditLogRepository.mayRead(7)).thenReturn(true)。
        when(auditLogRepository.mayRead(7)).thenReturn(true);
        // 配置依赖桩返回指定结果：when(auditLogRepository.find(any())).thenReturn(List.of())。
        when(auditLogRepository.find(any())).thenReturn(List.of());
        // 通过 MockMvc 执行测试 HTTP 请求，使其经过实际 MVC 与安全配置。
        mockMvc.perform(get("/api/v1/admin/platform/audit-logs"))
                // 检查 HTTP 响应的状态、响应头或 JSON 字段：.andExpect(status().isUnauthorized())。
                .andExpect(status().isUnauthorized());
        // 通过 MockMvc 执行测试 HTTP 请求，使其经过实际 MVC 与安全配置。
        mockMvc.perform(get("/api/v1/admin/platform/audit-logs").with(jwt()))
                // 检查 HTTP 响应的状态、响应头或 JSON 字段：.andExpect(status().isForbidden())。
                .andExpect(status().isForbidden());
        // 通过 MockMvc 执行测试 HTTP 请求，使其经过实际 MVC 与安全配置。
        mockMvc.perform(get("/api/v1/admin/platform/audit-logs")
                        // 通过 `.with(jwt().jwt(token -> token.subject("7"))` 配置或转换当前链中的结果。
                        .with(jwt().jwt(token -> token.subject("7"))
                                // 通过 `.authorities(new SimpleGrantedAuthority("audit:read"))))` 配置或转换当前链中的结果。
                                .authorities(new SimpleGrantedAuthority("audit:read"))))
                // 检查 HTTP 响应的状态、响应头或 JSON 字段：.andExpect(status().isOk())。
                .andExpect(status().isOk())
                // 检查 HTTP 响应的状态、响应头或 JSON 字段：.andExpect(jsonPath("$.data.items").isArray())。
                .andExpect(jsonPath("$.data.items").isArray())
                // 检查 HTTP 响应的状态、响应头或 JSON 字段：.andExpect(jsonPath("$.data.hasMore").value(false))。
                .andExpect(jsonPath("$.data.hasMore").value(false));
        // 通过 MockMvc 执行测试 HTTP 请求，使其经过实际 MVC 与安全配置。
        mockMvc.perform(post("/api/v1/admin/platform/audit-logs/export-requests")
                        // 通过 `.with(jwt().jwt(token -> token.subject("7"))` 配置或转换当前链中的结果。
                        .with(jwt().jwt(token -> token.subject("7"))
                                // 通过 `.authorities(new SimpleGrantedAuthority("audit:read")))` 配置或转换当前链中的结果。
                                .authorities(new SimpleGrantedAuthority("audit:read")))
                        // 通过 `.contentType(APPLICATION_JSON)` 配置或转换当前链中的结果。
                        .contentType(APPLICATION_JSON)
                        // 通过 `.content("{\"reason\":\"Quarterly security review evidence collection\",\"confirmationText\":\"EXPORT AUDIT LOGS\"}"))` 配置或转换当前链中的结果。
                        .content("{\"reason\":\"Quarterly security review evidence collection\",\"confirmationText\":\"EXPORT AUDIT LOGS\"}"))
                // 检查 HTTP 响应的状态、响应头或 JSON 字段：.andExpect(status().isAccepted())。
                .andExpect(status().isAccepted())
                // 检查 HTTP 响应的状态、响应头或 JSON 字段：.andExpect(jsonPath("$.data.status").value("PENDING"))。
                .andExpect(jsonPath("$.data.status").value("PENDING"));
    }

    // 标记一个由 JUnit 执行的测试场景。
    @Test
    // 验证告警接口要求 alert:manage 权限。
    void alertEndpointsRequireAlertManage() throws Exception {
        // 为依赖调用设置当前测试需要的行为。
        when(alertEventRepository.findAuthorizedRole(org.mockito.ArgumentMatchers.anyLong()))
                // 配置依赖桩返回指定结果：.thenReturn("PLATFORM_ADMIN")。
                .thenReturn("PLATFORM_ADMIN");
        // 为依赖调用设置当前测试需要的行为。
        when(alertEventRepository.find(any(), any(), any(), org.mockito.ArgumentMatchers.anyInt()))
                // 配置依赖桩返回指定结果：.thenReturn(List.of())。
                .thenReturn(List.of());
        // 通过 MockMvc 执行测试 HTTP 请求，使其经过实际 MVC 与安全配置。
        mockMvc.perform(get("/api/v1/admin/platform/alerts"))
                // 检查 HTTP 响应的状态、响应头或 JSON 字段：.andExpect(status().isUnauthorized())。
                .andExpect(status().isUnauthorized());
        // 通过 MockMvc 执行测试 HTTP 请求，使其经过实际 MVC 与安全配置。
        mockMvc.perform(get("/api/v1/admin/platform/alerts").with(jwt()))
                // 检查 HTTP 响应的状态、响应头或 JSON 字段：.andExpect(status().isForbidden())。
                .andExpect(status().isForbidden());
        // 通过 MockMvc 执行测试 HTTP 请求，使其经过实际 MVC 与安全配置。
        mockMvc.perform(get("/api/v1/admin/platform/alerts")
                        // 通过 `.with(jwt().jwt(token -> token.subject("7"))` 配置或转换当前链中的结果。
                        .with(jwt().jwt(token -> token.subject("7"))
                                // 通过 `.authorities(new SimpleGrantedAuthority("alert:manage"))))` 配置或转换当前链中的结果。
                                .authorities(new SimpleGrantedAuthority("alert:manage"))))
                // 检查 HTTP 响应的状态、响应头或 JSON 字段：.andExpect(status().isOk())。
                .andExpect(status().isOk())
                // 检查 HTTP 响应的状态、响应头或 JSON 字段：.andExpect(jsonPath("$.data").isArray())。
                .andExpect(jsonPath("$.data").isArray());
    }

    // 标记一个由 JUnit 执行的测试场景。
    @Test
    // 验证治理类读取接口同时经过 URL 与方法授权检查。
    void governanceReadEndpointsPassUrlAndMethodAuthorization() throws Exception {
        // 配置依赖桩返回指定结果：when(modelCallBudgetStatusPort.snapshot()).thenReturn(。
        when(modelCallBudgetStatusPort.snapshot()).thenReturn(
                // 通过 `new ModelCallBudgetSnapshot(100, 5, 200, 10, java.time.Instant.parse("2026-10-22T00:00:00Z")))` 完成当前依赖调用或数据转换。
                new ModelCallBudgetSnapshot(100, 5, 200, 10, java.time.Instant.parse("2026-10-22T00:00:00Z")));
        // 配置依赖桩返回指定结果：when(modelBudgetSettingsRepository.mayManage(anyLong())).thenReturn(true)。
        when(modelBudgetSettingsRepository.mayManage(anyLong())).thenReturn(true);
        // 配置依赖桩返回指定结果：when(mcpToolRegistryService.list(null)).thenReturn(List.of())。
        when(mcpToolRegistryService.list(null)).thenReturn(List.of());
        // 为依赖调用设置当前测试需要的行为。
        when(searchAnalyticsQueryService.list(null, null, null, null, null, null, null))
                // 配置依赖桩返回指定结果：.thenReturn(new com.example.smartmall.search.domain.SearchAnalyticsPage(。
                .thenReturn(new com.example.smartmall.search.domain.SearchAnalyticsPage(
                        // 通过 `List.of(), 0, 1, 20))` 完成当前依赖调用或数据转换。
                        List.of(), 0, 1, 20));
        // 为依赖调用设置当前测试需要的行为。
        when(searchAnalyticsTrendService.daily("2026-10-20", "2026-10-21"))
                // 配置依赖桩返回指定结果：.thenReturn(List.of())。
                .thenReturn(List.of());

        // 检查 HTTP 响应的状态、响应头或 JSON 字段：mockMvc.perform(get("/api/v1/admin/platform/model-budget")).andExpect(status().isUnauthorized())。
        mockMvc.perform(get("/api/v1/admin/platform/model-budget")).andExpect(status().isUnauthorized());
        // 检查 HTTP 响应的状态、响应头或 JSON 字段：mockMvc.perform(get("/api/v1/admin/platform/model-budget").with(jwt())).andExpect(status().isForbidden())。
        mockMvc.perform(get("/api/v1/admin/platform/model-budget").with(jwt())).andExpect(status().isForbidden());
        // 通过 MockMvc 执行测试 HTTP 请求，使其经过实际 MVC 与安全配置。
        mockMvc.perform(get("/api/v1/admin/platform/model-budget")
                        // 通过 `.with(jwt().jwt(token -> token.subject("7"))` 配置或转换当前链中的结果。
                        .with(jwt().jwt(token -> token.subject("7"))
                                // 通过 `.authorities(new SimpleGrantedAuthority("config:manage"))))` 配置或转换当前链中的结果。
                                .authorities(new SimpleGrantedAuthority("config:manage"))))
                // 检查 HTTP 响应的状态、响应头或 JSON 字段：.andExpect(status().isOk())。
                .andExpect(status().isOk());
        // 复用请求与断言，检查指定治理读取路由的权限边界。
        assertGovernanceReadRequiresAuthority("/api/v1/admin/mcp/tools", "config:manage");
        // 复用请求与断言，检查指定治理读取路由的权限边界。
        assertGovernanceReadRequiresAuthority(
                // 列出当前路由规则适用的具体请求路径模式。
                "/api/v1/admin/catalog/search-analytics", "catalog:manage");
        // 通过 MockMvc 执行测试 HTTP 请求，使其经过实际 MVC 与安全配置。
        mockMvc.perform(get("/api/v1/admin/catalog/search-analytics/trends")
                        // 通过 `.param("from", "2026-10-20")` 配置或转换当前链中的结果。
                        .param("from", "2026-10-20")
                        // 通过 `.param("to", "2026-10-21")` 配置或转换当前链中的结果。
                        .param("to", "2026-10-21")
                        // 通过 `.with(jwt().authorities(new SimpleGrantedAuthority("catalog:manage"))))` 配置或转换当前链中的结果。
                        .with(jwt().authorities(new SimpleGrantedAuthority("catalog:manage"))))
                // 检查 HTTP 响应的状态、响应头或 JSON 字段：.andExpect(status().isOk())。
                .andExpect(status().isOk());
    }

    // 复用请求与断言，检查指定治理读取路由的权限边界。
    private void assertGovernanceReadRequiresAuthority(String path, String authority) throws Exception {
        // 检查 HTTP 响应的状态、响应头或 JSON 字段：mockMvc.perform(get(path)).andExpect(status().isUnauthorized())。
        mockMvc.perform(get(path)).andExpect(status().isUnauthorized());
        // 检查 HTTP 响应的状态、响应头或 JSON 字段：mockMvc.perform(get(path).with(jwt())).andExpect(status().isForbidden())。
        mockMvc.perform(get(path).with(jwt())).andExpect(status().isForbidden());
        // 通过 MockMvc 执行测试 HTTP 请求，使其经过实际 MVC 与安全配置。
        mockMvc.perform(get(path).with(jwt().authorities(new SimpleGrantedAuthority(authority))))
                // 检查 HTTP 响应的状态、响应头或 JSON 字段：.andExpect(status().isOk())。
                .andExpect(status().isOk());
    }

    // 标记一个由 JUnit 执行的测试场景。
    @Test
    // 验证测试环境能够读取已注册的 OpenAPI 分组。
    void openApiGroupsAreAvailableInTestProfile() throws Exception {
        // 通过 MockMvc 执行测试 HTTP 请求，使其经过实际 MVC 与安全配置。
        mockMvc.perform(get("/v3/api-docs"))
                // 检查 HTTP 响应的状态、响应头或 JSON 字段：.andExpect(status().isOk())。
                .andExpect(status().isOk())
                // 检查 HTTP 响应的状态、响应头或 JSON 字段：.andExpect(jsonPath("$.info.title").value("Smart Mall API"))。
                .andExpect(jsonPath("$.info.title").value("Smart Mall API"))
                // 检查 HTTP 响应的状态、响应头或 JSON 字段：.andExpect(jsonPath("$.components.securitySchemes.bearerAuth").exists())。
                .andExpect(jsonPath("$.components.securitySchemes.bearerAuth").exists());

        // 检查 HTTP 响应的状态、响应头或 JSON 字段：mockMvc.perform(get("/v3/api-docs/consumer")).andExpect(status().isOk())。
        mockMvc.perform(get("/v3/api-docs/consumer")).andExpect(status().isOk());
        // 通过 MockMvc 执行测试 HTTP 请求，使其经过实际 MVC 与安全配置。
        mockMvc.perform(get("/v3/api-docs/consumer"))
                // 检查 HTTP 响应的状态、响应头或 JSON 字段：.andExpect(jsonPath("$.paths['/api/v1/auth/register'].post").exists())。
                .andExpect(jsonPath("$.paths['/api/v1/auth/register'].post").exists());
        // 通过 MockMvc 执行测试 HTTP 请求，使其经过实际 MVC 与安全配置。
        mockMvc.perform(get("/v3/api-docs/consumer"))
                // 检查 HTTP 响应的状态、响应头或 JSON 字段：.andExpect(jsonPath("$.paths['/api/v1/auth/login'].post").exists())。
                .andExpect(jsonPath("$.paths['/api/v1/auth/login'].post").exists());
        // 检查 HTTP 响应的状态、响应头或 JSON 字段：mockMvc.perform(get("/v3/api-docs/admin")).andExpect(status().isOk())。
        mockMvc.perform(get("/v3/api-docs/admin")).andExpect(status().isOk());
        // 检查 HTTP 响应的状态、响应头或 JSON 字段：mockMvc.perform(get("/v3/api-docs/internal")).andExpect(status().isOk())。
        mockMvc.perform(get("/v3/api-docs/internal")).andExpect(status().isOk());
    }

    // 标记一个由 JUnit 执行的测试场景。
    @Test
    // 验证已配置的开发来源能够通过跨域预检。
    void configuredDevelopmentOriginPassesCorsPreflight() throws Exception {
        // 通过 MockMvc 执行测试 HTTP 请求，使其经过实际 MVC 与安全配置。
        mockMvc.perform(options("/api/v1/products")
                        // 通过 `.header(ORIGIN, "http://localhost:5173")` 配置或转换当前链中的结果。
                        .header(ORIGIN, "http://localhost:5173")
                        // 通过 `.header(ACCESS_CONTROL_REQUEST_METHOD, "GET"))` 配置或转换当前链中的结果。
                        .header(ACCESS_CONTROL_REQUEST_METHOD, "GET"))
                // 检查 HTTP 响应的状态、响应头或 JSON 字段：.andExpect(status().isOk())。
                .andExpect(status().isOk())
                // 检查 HTTP 响应的状态、响应头或 JSON 字段：.andExpect(header().string(ACCESS_CONTROL_ALLOW_ORIGIN, "http://localhost:5173"))。
                .andExpect(header().string(ACCESS_CONTROL_ALLOW_ORIGIN, "http://localhost:5173"));
    }

    // 标记一个由 JUnit 执行的测试场景。
    @Test
    // 验证未显式授权的未知路径默认拒绝访问。
    void unknownApplicationRouteIsDeniedByDefault() throws Exception {
        // 通过 MockMvc 执行测试 HTTP 请求，使其经过实际 MVC 与安全配置。
        mockMvc.perform(get("/api/v1/framework-placeholder"))
                // 检查 HTTP 响应的状态、响应头或 JSON 字段：.andExpect(status().isUnauthorized())。
                .andExpect(status().isUnauthorized())
                // 检查 HTTP 响应的状态、响应头或 JSON 字段：.andExpect(header().exists("X-Trace-Id"))。
                .andExpect(header().exists("X-Trace-Id"))
                // 检查 HTTP 响应的状态、响应头或 JSON 字段：.andExpect(jsonPath("$.code").value("ERR-004"))。
                .andExpect(jsonPath("$.code").value("ERR-004"))
                // 检查 HTTP 响应的状态、响应头或 JSON 字段：.andExpect(jsonPath("$.traceId").isNotEmpty())。
                .andExpect(jsonPath("$.traceId").isNotEmpty());
    }

    // 标记一个由 JUnit 执行的测试场景。
    @Test
    // 验证已认证但没有权限的请求返回统一拒绝响应。
    void authenticatedButUnpermittedRouteReturnsAccessDeniedEnvelope() throws Exception {
        // 通过 MockMvc 执行测试 HTTP 请求，使其经过实际 MVC 与安全配置。
        mockMvc.perform(get("/api/v1/framework-placeholder").with(user("framework-user")))
                // 检查 HTTP 响应的状态、响应头或 JSON 字段：.andExpect(status().isForbidden())。
                .andExpect(status().isForbidden())
                // 检查 HTTP 响应的状态、响应头或 JSON 字段：.andExpect(header().exists("X-Trace-Id"))。
                .andExpect(header().exists("X-Trace-Id"))
                // 检查 HTTP 响应的状态、响应头或 JSON 字段：.andExpect(jsonPath("$.code").value("ERR-003"))。
                .andExpect(jsonPath("$.code").value("ERR-003"))
                // 检查 HTTP 响应的状态、响应头或 JSON 字段：.andExpect(jsonPath("$.traceId").isNotEmpty())。
                .andExpect(jsonPath("$.traceId").isNotEmpty());
    }
}
