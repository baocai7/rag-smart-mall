package com.example.smartmall.fulfillment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.smartmall.auth.application.UserAddressService;
import com.example.smartmall.test.JwtTestKeys;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

@SpringBootTest(properties = {"smart-mall.rag.recovery.enabled=false",
        "smart-mall.knowledge.index-worker.enabled=false", "smart-mall.search.product-worker.enabled=false",
        "spring.data.redis.host=127.0.0.1", "spring.data.redis.port=1"})
@AutoConfigureMockMvc
@Testcontainers
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class FulfillmentQueueIT {

    @Autowired private javax.sql.DataSource faultDataSource;
    @org.springframework.test.context.bean.override.mockito.MockitoSpyBean
    private com.example.smartmall.fulfillment.infrastructure.JdbcFulfillmentShipmentRepository faultRepository;

    @org.springframework.test.context.bean.override.mockito.MockitoSpyBean
    private com.example.smartmall.fulfillment.infrastructure.JdbcFulfillmentClaimRepository claimFaultRepository;

    @org.springframework.test.context.bean.override.mockito.MockitoSpyBean
    private com.example.smartmall.fulfillment.infrastructure.JdbcFulfillmentQueueRepository queueFaultRepository;

    @Autowired private org.springframework.context.ApplicationContext tokenContext;
    @Container private static final GenericContainer<?> REDIS =
            new GenericContainer<>("redis:7.2.14-alpine").withImagePullPolicy(name -> false).withExposedPorts(6379);

    private static final long OPERATOR_ID = 9_829_100_000_000_001L;
    private static final long VIEWER_ID = 9_829_100_000_000_002L;
    private static final long ADMIN_ID = 9_829_100_000_000_003L;
    private static final long CUSTOMER_ID = 9_829_100_000_000_004L;
    private static final long CATEGORY_ID = 9_829_100_000_000_010L;
    private static final long PRODUCT_ID = 9_829_100_000_000_011L;
    private static final long SKU_ONE_ID = 9_829_100_000_000_012L;
    private static final long SKU_TWO_ID = 9_829_100_000_000_013L;
    private static final long WAREHOUSE_ONE_ID = 9_829_100_000_000_020L;
    private static final long WAREHOUSE_TWO_ID = 9_829_100_000_000_021L;
    private static final long INVENTORY_ONE_ID = 9_829_100_000_000_022L;
    private static final long INVENTORY_TWO_ID = 9_829_100_000_000_023L;
    private static final long ORDER_ONE_ID = 9_829_100_000_000_030L;
    private static final long ORDER_TWO_ID = 9_829_100_000_000_031L;
    private static final long ORDER_THREE_ID = 9_829_100_000_000_032L;
    private static final String ENCRYPTION_KEY = base64(
            "0123456789abcdef0123456789abcdef");
    private static final String HMAC_KEY = base64(
            "abcdef0123456789abcdef0123456789");

    @Container
    private static final MySQLContainer<?> MYSQL = new MySQLContainer<>(
            DockerImageName.parse("mysql:8.0.36"))
            .withImagePullPolicy(name -> false)
            .withDatabaseName("smart_mall_fulfillment_queue_it")
            .withUsername("smart_mall_test")
            .withPassword("smart_mall_test_password");

    @DynamicPropertySource
    static void registerProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.data.redis.host", REDIS::getHost);
        registry.add("spring.data.redis.port", () -> REDIS.getMappedPort(6379));
        registry.add("spring.data.redis.password", () -> "");
        registry.add("spring.datasource.url", MYSQL::getJdbcUrl);
        registry.add("spring.datasource.username", MYSQL::getUsername);
        registry.add("spring.datasource.password", MYSQL::getPassword);
        registry.add("smart-mall.security.secrets.pii-encryption-key", () -> ENCRYPTION_KEY);
        registry.add("smart-mall.security.secrets.pii-hmac-key", () -> HMAC_KEY);
        registry.add("smart-mall.security.secrets.jwt-private-key", JwtTestKeys::privateKey);
        registry.add("smart-mall.security.secrets.jwt-public-key", JwtTestKeys::publicKey);
        registry.add("smart-mall.security.cors.allowed-origins[0]", () -> "http://localhost:5173");
        registry.add("management.health.redis.enabled", () -> "false");
        registry.add("management.health.elasticsearch.enabled", () -> "false");
        registry.add("spring.data.redis.repositories.enabled", () -> "false");
        registry.add("springdoc.api-docs.enabled", () -> "false");
    }

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private UserAddressService userAddressService;

    @Autowired
    private ObjectMapper objectMapper;

    @BeforeEach
    void resetState() {
        deleteFixtures();
        insertFixtures();
        for (long user:List.of(OPERATOR_ID,VIEWER_ID,ADMIN_ID,CUSTOMER_ID))
            com.example.smartmall.test.TestAccessTokens.invalidateAuthorization(tokenContext,user);
    }

    @Test
    void queueReadUsesCurrentScopeAndRejectsCommittedRevocationBeforeReturningRows() throws Exception {
        String admin=signedBearer(ADMIN_ID),staff=signedBearer(OPERATOR_ID);
        String url="/api/v1/admin/fulfillment/orders";
        mockMvc.perform(get(url).header("Authorization",admin)).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(4));
        jdbcTemplate.update("UPDATE sys_user_role SET role_id=(SELECT id FROM sys_role WHERE role_code='FULFILLMENT_OPERATOR') WHERE user_id=?",ADMIN_ID);
        try {
            assertThat(com.example.smartmall.test.FulfillmentAuthorizationProbe.roles(tokenContext,ADMIN_ID)).contains("PLATFORM_ADMIN");
            mockMvc.perform(get(url).header("Authorization",admin)).andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.items.length()").value(0));
        } finally {
            jdbcTemplate.update("UPDATE sys_user_role SET role_id=(SELECT id FROM sys_role WHERE role_code='PLATFORM_ADMIN') WHERE user_id=?",ADMIN_ID);
        }
        mockMvc.perform(get(url).header("Authorization",staff)).andExpect(status().isOk());
        org.mockito.Mockito.doAnswer(invocation -> {
            Object result=invocation.callRealMethod();
            independentlyRevokeFulfillmentPermission();
            return result;
        }).when(queueFaultRepository).findQueue(org.mockito.ArgumentMatchers.any(),org.mockito.ArgumentMatchers.any());
        try {
            String response=mockMvc.perform(get(url).header("Authorization",staff))
                    .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("ERR-003"))
                    .andReturn().getResponse().getContentAsString();
            assertThat(response).doesNotContain("FQ-ORDER","Queue item","recipient");
        } finally {
            restoreFulfillmentPermission();
            org.mockito.Mockito.doCallRealMethod().when(queueFaultRepository).findQueue(org.mockito.ArgumentMatchers.any(),org.mockito.ArgumentMatchers.any());
        }
        mockMvc.perform(get(url).header("Authorization",staff)).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(2));
    }

    @Test
    void ordinaryEventWriteAndExistingReplayRecheckCommittedCurrentPermission() throws Exception {
        String staff=signedBearer(OPERATOR_ID);
        long shipment=signedClaim(ORDER_TWO_ID,WAREHOUSE_ONE_ID,staff);
        String body=eventBody("PICKED",Instant.now(),"Current hub","Synthetic current event",true);
        org.mockito.Mockito.doAnswer(invocation -> {
            Object result=invocation.callRealMethod();
            assertThat(eventCount(shipment)).isEqualTo(1);
            independentlyRevokeFulfillmentPermission();
            return result;
        }).when(faultRepository).insertShipmentEvent(org.mockito.ArgumentMatchers.any());
        try {
            mockMvc.perform(post(eventUrl(shipment)).header("Authorization",staff).contentType(MediaType.APPLICATION_JSON).content(body))
                    .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("ERR-003"));
            assertThat(eventCount(shipment)).isZero();
        } finally {
            restoreFulfillmentPermission();
            org.mockito.Mockito.doCallRealMethod().when(faultRepository).insertShipmentEvent(org.mockito.ArgumentMatchers.any());
        }
        mockMvc.perform(post(eventUrl(shipment)).header("Authorization",staff).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated());
        org.mockito.Mockito.doAnswer(invocation -> {
            Object result=invocation.callRealMethod();
            assertThat(((java.util.Optional<?>)result).isPresent()).isTrue();
            independentlyRevokeFulfillmentPermission();
            return result;
        }).when(faultRepository).findDuplicateShipmentEvent(org.mockito.ArgumentMatchers.anyLong(),org.mockito.ArgumentMatchers.anyString(),
                org.mockito.ArgumentMatchers.any(),org.mockito.ArgumentMatchers.any(),org.mockito.ArgumentMatchers.anyString(),
                org.mockito.ArgumentMatchers.anyBoolean(),org.mockito.ArgumentMatchers.anyString());
        try {
            mockMvc.perform(post(eventUrl(shipment)).header("Authorization",staff).contentType(MediaType.APPLICATION_JSON).content(body))
                    .andExpect(status().isForbidden());
            assertThat(eventCount(shipment)).isEqualTo(1);
        } finally {
            restoreFulfillmentPermission();
            org.mockito.Mockito.doCallRealMethod().when(faultRepository).findDuplicateShipmentEvent(org.mockito.ArgumentMatchers.anyLong(),org.mockito.ArgumentMatchers.anyString(),
                    org.mockito.ArgumentMatchers.any(),org.mockito.ArgumentMatchers.any(),org.mockito.ArgumentMatchers.anyString(),
                    org.mockito.ArgumentMatchers.anyBoolean(),org.mockito.ArgumentMatchers.anyString());
        }
        mockMvc.perform(post(eventUrl(shipment)).header("Authorization",staff).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk());
        assertThat(eventCount(shipment)).isEqualTo(1);
    }

    @Test
    void mockLogisticsKeepsAdministratorAndFulfillmentGrantWithoutOrderReadRequirement() throws Exception {
        String admin=signedBearer(ADMIN_ID);
        long shipment=signedClaim(ORDER_THREE_ID,WAREHOUSE_TWO_ID,admin);
        String body=eventBody("PICKED",Instant.now(),"Mock hub","Synthetic admin event",true);
        jdbcTemplate.update("UPDATE sys_permission SET permission_code='synthetic:revoked-order-read' WHERE permission_code='order:read-authorized'");
        try {
            mockMvc.perform(post(eventUrl(shipment)).header("Authorization",admin).contentType(MediaType.APPLICATION_JSON).content(body))
                    .andExpect(status().isForbidden());
            mockMvc.perform(post(mockEventUrl(shipment)).header("Authorization",admin).contentType(MediaType.APPLICATION_JSON).content(body))
                    .andExpect(status().isCreated()).andExpect(jsonPath("$.data.source").value("MOCK_LOGISTICS"));
            mockMvc.perform(post(mockEventUrl(shipment)).header("Authorization",admin).contentType(MediaType.APPLICATION_JSON).content(body))
                    .andExpect(status().isOk());
            jdbcTemplate.update("UPDATE sys_user_role SET role_id=(SELECT id FROM sys_role WHERE role_code='FULFILLMENT_OPERATOR') WHERE user_id=?",ADMIN_ID);
            try {
                assertThat(com.example.smartmall.test.FulfillmentAuthorizationProbe.roles(tokenContext,ADMIN_ID)).contains("PLATFORM_ADMIN");
                mockMvc.perform(post(mockEventUrl(shipment)).header("Authorization",admin).contentType(MediaType.APPLICATION_JSON).content(body))
                        .andExpect(status().isForbidden());
                assertThat(eventCount(shipment)).isEqualTo(1);
            } finally {
                jdbcTemplate.update("UPDATE sys_user_role SET role_id=(SELECT id FROM sys_role WHERE role_code='PLATFORM_ADMIN') WHERE user_id=?",ADMIN_ID);
            }
        } finally {
            jdbcTemplate.update("UPDATE sys_permission SET permission_code='order:read-authorized' WHERE permission_code='synthetic:revoked-order-read'");
        }
    }

    @Test
    void mockEventInsertRollsBackWhenCurrentGrantIsRevokedAfterRealWrite() throws Exception {
        String admin=signedBearer(ADMIN_ID);
        long shipment=signedClaim(ORDER_THREE_ID,WAREHOUSE_TWO_ID,admin);
        String body=eventBody("PICKED",Instant.now(),"Mock hub","Synthetic rollback event",true);
        org.mockito.Mockito.doAnswer(invocation -> {
            Object result=invocation.callRealMethod();
            assertThat(eventCount(shipment)).isEqualTo(1);
            independentlyRevokeFulfillmentPermission();
            return result;
        }).when(faultRepository).insertShipmentEvent(org.mockito.ArgumentMatchers.any());
        try {
            mockMvc.perform(post(mockEventUrl(shipment)).header("Authorization",admin).contentType(MediaType.APPLICATION_JSON).content(body))
                    .andExpect(status().isForbidden());
            assertThat(eventCount(shipment)).isZero();
        } finally {
            restoreFulfillmentPermission();
            org.mockito.Mockito.doCallRealMethod().when(faultRepository).insertShipmentEvent(org.mockito.ArgumentMatchers.any());
        }
        mockMvc.perform(post(mockEventUrl(shipment)).header("Authorization",admin).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated());
        assertThat(eventCount(shipment)).isEqualTo(1);
    }

    private int eventCount(long shipment) {
        return jdbcTemplate.queryForObject("SELECT COUNT(*) FROM mall_shipment_event WHERE shipment_id=?",Integer.class,shipment);
    }

    @Test
    void warmJwtCurrentGrantRevocationBlocksBothClaimAndShip() throws Exception {
        String staff=signedBearer(OPERATOR_ID);
        long shipment=signedClaim(ORDER_ONE_ID,WAREHOUSE_ONE_ID,staff);
        assertThat(com.example.smartmall.test.FulfillmentAuthorizationProbe.permissions(tokenContext,OPERATOR_ID))
                .contains("fulfillment:manage","order:read-authorized");
        for (String permission:List.of("fulfillment:manage","order:read-authorized")) {
            jdbcTemplate.update("UPDATE sys_permission SET permission_code=? WHERE permission_code=?",
                    "synthetic:revoked-fulfillment",permission);
            try {
                rejectClaimAndShip(staff,shipment);
            } finally {
                jdbcTemplate.update("UPDATE sys_permission SET permission_code=? WHERE permission_code='synthetic:revoked-fulfillment'",permission);
            }
        }
        jdbcTemplate.update("UPDATE sys_user SET status='DISABLED' WHERE id=?",OPERATOR_ID);
        try { rejectClaimAndShip(staff,shipment); }
        finally { jdbcTemplate.update("UPDATE sys_user SET status='ACTIVE' WHERE id=?",OPERATOR_ID); }
        jdbcTemplate.update("UPDATE sys_role SET status='DISABLED' WHERE role_code='FULFILLMENT_OPERATOR'");
        try { rejectClaimAndShip(staff,shipment); }
        finally { jdbcTemplate.update("UPDATE sys_role SET status='ACTIVE' WHERE role_code='FULFILLMENT_OPERATOR'"); }
        assertThat(jdbcTemplate.queryForObject("SELECT status FROM mall_shipment WHERE id=?",String.class,shipment)).isEqualTo("PICKING");
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM mall_inventory_log WHERE biz_type='SHIP_DEDUCT' AND order_id=?",Integer.class,ORDER_ONE_ID)).isZero();
    }

    @Test
    void cachedAdministratorDowngradeCannotClaimOrShipAnUnassignedWarehouse() throws Exception {
        String admin=signedBearer(ADMIN_ID);
        long shipment=signedClaim(ORDER_THREE_ID,WAREHOUSE_TWO_ID,admin);
        jdbcTemplate.update("UPDATE sys_user_role SET role_id=(SELECT id FROM sys_role WHERE role_code='FULFILLMENT_OPERATOR') WHERE user_id=?",ADMIN_ID);
        try {
            assertThat(com.example.smartmall.test.FulfillmentAuthorizationProbe.roles(tokenContext,ADMIN_ID))
                    .contains("PLATFORM_ADMIN");
            mockMvc.perform(post(claimUrl(ORDER_ONE_ID,WAREHOUSE_TWO_ID)).header("Authorization",admin))
                    .andExpect(status().isForbidden());
            mockMvc.perform(post(shipUrl(shipment)).header("Authorization",admin)
                    .contentType(MediaType.APPLICATION_JSON).content(shippingBody("CURRENT-ADMIN",0)))
                    .andExpect(status().isForbidden());
            assertThat(jdbcTemplate.queryForObject("SELECT status FROM mall_shipment WHERE id=?",String.class,shipment)).isEqualTo("PICKING");
        } finally {
            jdbcTemplate.update("UPDATE sys_user_role SET role_id=(SELECT id FROM sys_role WHERE role_code='PLATFORM_ADMIN') WHERE user_id=?",ADMIN_ID);
        }
    }

    @Test
    void explicitCustomRoleWithBothGrantsCanClaimAndShipOnlyItsWarehouse() throws Exception {
        jdbcTemplate.update("INSERT INTO sys_role(id,role_code,role_name,built_in,status) VALUES (957101,'SYNTHETIC_FULFILLMENT','Synthetic fulfillment',0,'ACTIVE')");
        jdbcTemplate.update("INSERT INTO sys_role_permission(role_id,permission_id) SELECT 957101,id FROM sys_permission WHERE permission_code IN ('fulfillment:manage','order:read-authorized')");
        jdbcTemplate.update("UPDATE sys_user_role SET role_id=957101 WHERE user_id=?",VIEWER_ID);
        jdbcTemplate.update("INSERT INTO sys_user_warehouse(user_id,warehouse_id,assigned_by) VALUES (?,?,?)",VIEWER_ID,WAREHOUSE_ONE_ID,ADMIN_ID);
        String custom=signedBearer(VIEWER_ID);
        // VIEWER_ID is also used in the older journey; invalidate only its synthetic cache key.
        com.example.smartmall.test.TestAccessTokens.invalidateAuthorization(tokenContext,VIEWER_ID);
        long shipment=signedClaim(ORDER_TWO_ID,WAREHOUSE_ONE_ID,custom);
        mockMvc.perform(post(claimUrl(ORDER_THREE_ID,WAREHOUSE_TWO_ID)).header("Authorization",custom))
                .andExpect(status().isForbidden());
        mockMvc.perform(post(shipUrl(shipment)).header("Authorization",custom)
                .contentType(MediaType.APPLICATION_JSON).content(shippingBody("CUSTOM-GRANTED",0)))
                .andExpect(status().isOk());
        assertThat(jdbcTemplate.queryForObject("SELECT actor_user_id FROM mall_inventory_log WHERE order_id=? AND biz_type='SHIP_DEDUCT'",Long.class,ORDER_TWO_ID)).isEqualTo(VIEWER_ID);
        com.example.smartmall.test.TestAccessTokens.invalidateAuthorization(tokenContext,VIEWER_ID);
    }

    @Test
    void committedRevocationAfterClaimWriteRollsBackOrderAndShipmentThenRecovers() throws Exception {
        String staff=signedBearer(OPERATOR_ID);
        org.mockito.Mockito.doAnswer(invocation -> {
            Object result=invocation.callRealMethod();
            assertThat(org.springframework.transaction.support.TransactionSynchronizationManager.isActualTransactionActive()).isTrue();
            assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM mall_shipment WHERE order_id=?",Integer.class,ORDER_ONE_ID)).isEqualTo(1);
            independentlyRevokeFulfillmentPermission();
            return result;
        }).when(claimFaultRepository).insertClaim(org.mockito.ArgumentMatchers.any());
        try {
            mockMvc.perform(post(claimUrl(ORDER_ONE_ID,WAREHOUSE_ONE_ID)).header("Authorization",staff))
                    .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("ERR-003"));
            assertThat(jdbcTemplate.queryForObject("SELECT status FROM mall_order WHERE id=?",String.class,ORDER_ONE_ID)).isEqualTo("PAID");
            assertThat(jdbcTemplate.queryForObject("SELECT version FROM mall_order WHERE id=?",Integer.class,ORDER_ONE_ID)).isEqualTo(2);
            assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM mall_shipment WHERE order_id=?",Integer.class,ORDER_ONE_ID)).isZero();
            assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM mall_order_status_log WHERE order_id=?",Integer.class,ORDER_ONE_ID)).isZero();
        } finally {
            restoreFulfillmentPermission();
            org.mockito.Mockito.doCallRealMethod().when(claimFaultRepository).insertClaim(org.mockito.ArgumentMatchers.any());
        }
        signedClaim(ORDER_ONE_ID,WAREHOUSE_ONE_ID,staff);
    }

    @Test
    void committedRevocationAfterShipmentWritesRollsBackEveryFactThenRecovers() throws Exception {
        String staff=signedBearer(OPERATOR_ID);
        long shipment=signedClaim(ORDER_TWO_ID,WAREHOUSE_ONE_ID,staff);
        var before=jdbcTemplate.queryForMap("SELECT on_hand_qty,reserved_qty,version FROM mall_inventory WHERE id=?",INVENTORY_ONE_ID);
        org.mockito.Mockito.doAnswer(invocation -> {
            Object result=invocation.callRealMethod();
            assertThat(jdbcTemplate.queryForObject("SELECT status FROM mall_shipment WHERE id=?",String.class,shipment)).isEqualTo("SHIPPED");
            assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM mall_inventory_log WHERE order_id=? AND biz_type='SHIP_DEDUCT'",Integer.class,ORDER_TWO_ID)).isEqualTo(1);
            independentlyRevokeFulfillmentPermission();
            return result;
        }).when(faultRepository).insertShipmentEvent(org.mockito.ArgumentMatchers.any());
        try {
            mockMvc.perform(post(shipUrl(shipment)).header("Authorization",staff)
                    .contentType(MediaType.APPLICATION_JSON).content(shippingBody("REVOKED-AFTER-WRITES",0)))
                    .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("ERR-003"));
            assertThat(jdbcTemplate.queryForMap("SELECT on_hand_qty,reserved_qty,version FROM mall_inventory WHERE id=?",INVENTORY_ONE_ID)).isEqualTo(before);
            assertThat(jdbcTemplate.queryForObject("SELECT status FROM mall_shipment WHERE id=?",String.class,shipment)).isEqualTo("PICKING");
            assertThat(jdbcTemplate.queryForObject("SELECT version FROM mall_shipment WHERE id=?",Integer.class,shipment)).isZero();
            assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM mall_inventory_log WHERE order_id=? AND biz_type='SHIP_DEDUCT'",Integer.class,ORDER_TWO_ID)).isZero();
            assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM mall_shipment_event WHERE shipment_id=?",Integer.class,shipment)).isZero();
            assertThat(jdbcTemplate.queryForObject("SELECT shipped_qty FROM mall_order_item WHERE order_id=?",Integer.class,ORDER_TWO_ID)).isZero();
            assertThat(jdbcTemplate.queryForObject("SELECT status FROM mall_order WHERE id=?",String.class,ORDER_TWO_ID)).isEqualTo("PICKING");
            assertThat(jdbcTemplate.queryForObject("SELECT version FROM mall_order WHERE id=?",Integer.class,ORDER_TWO_ID)).isEqualTo(2);
        } finally {
            restoreFulfillmentPermission();
            org.mockito.Mockito.doCallRealMethod().when(faultRepository).insertShipmentEvent(org.mockito.ArgumentMatchers.any());
        }
        mockMvc.perform(post(shipUrl(shipment)).header("Authorization",staff)
                .contentType(MediaType.APPLICATION_JSON).content(shippingBody("REVOKED-AFTER-WRITES",0)))
                .andExpect(status().isOk());
    }

    private long signedClaim(long order,long warehouse,String token) throws Exception {
        String body=mockMvc.perform(post(claimUrl(order,warehouse)).header("Authorization",token))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return Long.parseLong(objectMapper.readTree(body).path("data").path("shipmentId").asText());
    }

    private void rejectClaimAndShip(String token,long shipment) throws Exception {
        mockMvc.perform(post(claimUrl(ORDER_TWO_ID,WAREHOUSE_ONE_ID)).header("Authorization",token))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("ERR-003"));
        mockMvc.perform(post(shipUrl(shipment)).header("Authorization",token)
                .contentType(MediaType.APPLICATION_JSON).content(shippingBody("CURRENT-REVOKED",0)))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("ERR-003"));
    }

    private void independentlyRevokeFulfillmentPermission() throws Exception {
        java.util.concurrent.CompletableFuture.runAsync(() -> {
            assertThat(org.springframework.transaction.support.TransactionSynchronizationManager.isActualTransactionActive()).isFalse();
            try (var connection=faultDataSource.getConnection();var statement=connection.prepareStatement(
                    "UPDATE sys_permission SET permission_code='synthetic:revoked-fulfillment' WHERE permission_code='fulfillment:manage'")) {
                assertThat(connection.getAutoCommit()).isTrue();
                statement.setQueryTimeout(2);
                assertThat(statement.executeUpdate()).isEqualTo(1);
            } catch (java.sql.SQLException failure) { throw new IllegalStateException(failure); }
        }).get(5,java.util.concurrent.TimeUnit.SECONDS);
    }

    private void restoreFulfillmentPermission() {
        jdbcTemplate.update("UPDATE sys_permission SET permission_code='fulfillment:manage' WHERE permission_code='synthetic:revoked-fulfillment'");
    }

    @Test
    void requiresAuthenticationAndBothFulfillmentPermissions() throws Exception {
        mockMvc.perform(get("/api/v1/admin/fulfillment/orders"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/api/v1/admin/fulfillment/orders")
                        .with(jwt().jwt(token -> token.subject(Long.toString(VIEWER_ID)))))
                .andExpect(status().isForbidden());

        mockMvc.perform(post(claimUrl(ORDER_ONE_ID, WAREHOUSE_ONE_ID))
                        .with(jwt().jwt(token -> token.subject(Long.toString(VIEWER_ID)))
                                .authorities(new SimpleGrantedAuthority("fulfillment:manage"))))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/v1/admin/fulfillment/orders")
                        .with(jwt().jwt(token -> token.subject(Long.toString(VIEWER_ID)))
                                .authorities(new SimpleGrantedAuthority("fulfillment:manage"))))
                .andExpect(status().isForbidden());

        long shipmentId = claim(
                ORDER_ONE_ID, WAREHOUSE_ONE_ID, platformAdministrator());
        mockMvc.perform(post(shipUrl(shipmentId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(shippingBody("TRACK-UNAUTHENTICATED", 0)))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(post(shipUrl(shipmentId))
                        .with(jwt().jwt(token -> token.subject(Long.toString(VIEWER_ID)))
                                .authorities(new SimpleGrantedAuthority("fulfillment:manage")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(shippingBody("TRACK-MISSING-PERMISSION", 0)))
                .andExpect(status().isForbidden());

        assertThat(jdbcTemplate.queryForObject(
                "SELECT status FROM mall_shipment WHERE id = ?", String.class, shipmentId))
                .isEqualTo("PICKING");
    }

    @Test
    void returnsOnlyAuthorizedWarehouseGroupsWithMaskedRecipientData() throws Exception {
        String response = mockMvc.perform(get("/api/v1/admin/fulfillment/orders")
                        .with(fulfillmentOperator()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(2))
                .andExpect(jsonPath("$.data.items[0].orderId")
                        .value(Long.toString(ORDER_ONE_ID)))
                .andExpect(jsonPath("$.data.items[0].warehouse.id")
                        .value(Long.toString(WAREHOUSE_ONE_ID)))
                .andExpect(jsonPath("$.data.items[0].recipient.receiver").value("李**"))
                .andExpect(jsonPath("$.data.items[0].recipient.phone").value("138****8000"))
                .andExpect(jsonPath("$.data.items[0].recipient.detail").value("科技园***"))
                .andExpect(jsonPath("$.data.items[0].lines[0].remainingQuantity").value(2))
                .andExpect(jsonPath("$.data.items[1].orderId")
                        .value(Long.toString(ORDER_TWO_ID)))
                .andReturn().getResponse().getContentAsString();

        assertThat(response)
                .doesNotContain("李小明")
                .doesNotContain("13800138000")
                .doesNotContain("科技园88号8栋");
    }

    @Test
    void administratorCanReadAllWarehouseGroups() throws Exception {
        mockMvc.perform(get("/api/v1/admin/fulfillment/orders")
                        .with(platformAdministrator()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(4))
                .andExpect(jsonPath("$.data.items[1].orderId")
                        .value(Long.toString(ORDER_ONE_ID)))
                .andExpect(jsonPath("$.data.items[1].warehouse.id")
                        .value(Long.toString(WAREHOUSE_TWO_ID)))
                .andExpect(jsonPath("$.data.items[3].orderId")
                        .value(Long.toString(ORDER_THREE_ID)));
    }

    @Test
    void filtersByWarehouseStatusPaidRangeAndPaginatesInFixedOrder() throws Exception {
        mockMvc.perform(get("/api/v1/admin/fulfillment/orders")
                        .queryParam("warehouseId", Long.toString(WAREHOUSE_TWO_ID))
                        .queryParam("status", "PAID")
                        .queryParam("paidFrom", "2026-10-02T10:30:00Z")
                        .queryParam("paidTo", "2026-10-02T12:00:00Z")
                        .with(platformAdministrator()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.items[0].orderId")
                        .value(Long.toString(ORDER_THREE_ID)));

        mockMvc.perform(get("/api/v1/admin/fulfillment/orders")
                        .queryParam("page", "2")
                        .queryParam("size", "1")
                        .with(fulfillmentOperator()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(2))
                .andExpect(jsonPath("$.data.items[0].orderId")
                        .value(Long.toString(ORDER_TWO_ID)));
    }

    @Test
    void validatesFiltersWithoutExpandingWarehouseScope() throws Exception {
        mockMvc.perform(get("/api/v1/admin/fulfillment/orders")
                        .queryParam("warehouseId", Long.toString(WAREHOUSE_TWO_ID))
                        .with(fulfillmentOperator()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(0));

        mockMvc.perform(get("/api/v1/admin/fulfillment/orders")
                        .queryParam("status", "SHIPPED")
                        .with(fulfillmentOperator()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("ERR-001"));

        mockMvc.perform(get("/api/v1/admin/fulfillment/orders")
                        .queryParam("paidFrom", "2026-10-03T00:00:00Z")
                        .queryParam("paidTo", "2026-10-02T00:00:00Z")
                        .with(fulfillmentOperator()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("ERR-001"));

        mockMvc.perform(get("/api/v1/admin/fulfillment/orders")
                        .queryParam("paidFrom", "not-a-date")
                        .with(fulfillmentOperator()))
                .andExpect(status().isBadRequest())
                .andExpect(content().string(org.hamcrest.Matchers.not(
                        org.hamcrest.Matchers.containsString("not-a-date"))));
    }

    @Test
    void claimsAuthorizedGroupAndMovesItOutOfTheUnclaimedQueue() throws Exception {
        mockMvc.perform(post(claimUrl(ORDER_ONE_ID, WAREHOUSE_ONE_ID))
                        .with(fulfillmentOperator()))
                .andExpect(status().isCreated())
                .andExpect(result -> assertThat(result.getResponse().getHeader("Location"))
                        .startsWith("/api/v1/admin/fulfillment/shipments/"))
                .andExpect(jsonPath("$.data.shipmentStatus").value("PICKING"))
                .andExpect(jsonPath("$.data.orderId").value(Long.toString(ORDER_ONE_ID)))
                .andExpect(jsonPath("$.data.orderStatus").value("PICKING"))
                .andExpect(jsonPath("$.data.orderVersion").value(3))
                .andExpect(jsonPath("$.data.warehouseId")
                        .value(Long.toString(WAREHOUSE_ONE_ID)))
                .andExpect(jsonPath("$.data.lines[0].quantity").value(2));

        assertThat(jdbcTemplate.queryForObject(
                "SELECT status FROM mall_order WHERE id = ?", String.class, ORDER_ONE_ID))
                .isEqualTo("PICKING");
        assertThat(jdbcTemplate.queryForObject("""
                SELECT COUNT(*)
                FROM mall_order_status_log
                WHERE order_id = ? AND from_status = 'PAID' AND to_status = 'PICKING'
                  AND actor_user_id = ? AND actor_type = 'STAFF' AND accepted = 1
                """, Integer.class, ORDER_ONE_ID, OPERATOR_ID)).isEqualTo(1);
        assertThat(jdbcTemplate.queryForObject("""
                SELECT COUNT(*)
                FROM mall_shipment s
                JOIN mall_shipment_item si ON si.shipment_id = s.id
                WHERE s.order_id = ? AND s.warehouse_id = ? AND s.status = 'PICKING'
                  AND si.quantity = 2
                """, Integer.class, ORDER_ONE_ID, WAREHOUSE_ONE_ID)).isEqualTo(1);

        mockMvc.perform(get("/api/v1/admin/fulfillment/orders")
                        .with(fulfillmentOperator()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.items[0].orderId")
                        .value(Long.toString(ORDER_TWO_ID)));
    }

    @Test
    void rejectsWarehouseOutsideCurrentScopeWithoutChangingOrder() throws Exception {
        mockMvc.perform(post(claimUrl(ORDER_ONE_ID, WAREHOUSE_TWO_ID))
                        .with(fulfillmentOperator()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ERR-003"));

        assertThat(jdbcTemplate.queryForObject(
                "SELECT status FROM mall_order WHERE id = ?", String.class, ORDER_ONE_ID))
                .isEqualTo("PAID");
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM mall_shipment WHERE order_id = ?",
                Integer.class, ORDER_ONE_ID)).isZero();
    }

    @Test
    void rejectsOrderOutsidePaidOrPickingState() throws Exception {
        jdbcTemplate.update(
                "UPDATE mall_order SET status = 'CANCELLED' WHERE id = ?", ORDER_THREE_ID);

        mockMvc.perform(post(claimUrl(ORDER_THREE_ID, WAREHOUSE_TWO_ID))
                        .with(platformAdministrator()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ERR-006"));

        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM mall_shipment WHERE order_id = ?",
                Integer.class, ORDER_THREE_ID)).isZero();
    }

    @Test
    void rejectsDuplicateClaimForTheSameOrderAndWarehouse() throws Exception {
        mockMvc.perform(post(claimUrl(ORDER_ONE_ID, WAREHOUSE_ONE_ID))
                        .with(fulfillmentOperator()))
                .andExpect(status().isCreated());

        mockMvc.perform(post(claimUrl(ORDER_ONE_ID, WAREHOUSE_ONE_ID))
                        .with(fulfillmentOperator()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ERR-006"));

        assertThat(jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM mall_shipment
                WHERE order_id = ? AND warehouse_id = ?
                """, Integer.class, ORDER_ONE_ID, WAREHOUSE_ONE_ID)).isEqualTo(1);
    }

    @Test
    void administratorCanClaimDifferentWarehousesWithOneOrderTransition() throws Exception {
        mockMvc.perform(post(claimUrl(ORDER_ONE_ID, WAREHOUSE_ONE_ID))
                        .with(platformAdministrator()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.orderStatus").value("PICKING"));

        mockMvc.perform(post(claimUrl(ORDER_ONE_ID, WAREHOUSE_TWO_ID))
                        .with(platformAdministrator()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.orderStatus").value("PICKING"))
                .andExpect(jsonPath("$.data.warehouseId")
                        .value(Long.toString(WAREHOUSE_TWO_ID)));

        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM mall_shipment WHERE order_id = ?",
                Integer.class, ORDER_ONE_ID)).isEqualTo(2);
        assertThat(jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM mall_order_status_log
                WHERE order_id = ? AND from_status = 'PAID' AND to_status = 'PICKING'
                """, Integer.class, ORDER_ONE_ID)).isEqualTo(1);
    }

    @Test
    void concurrentClaimsHaveExactlyOneWinner() throws Exception {
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        try (ExecutorService executor = Executors.newFixedThreadPool(2)) {
            Callable<Integer> claim = () -> {
                ready.countDown();
                start.await();
                return mockMvc.perform(post(claimUrl(ORDER_ONE_ID, WAREHOUSE_ONE_ID))
                                .with(fulfillmentOperator()))
                        .andReturn().getResponse().getStatus();
            };
            Future<Integer> first = executor.submit(claim);
            Future<Integer> second = executor.submit(claim);
            ready.await();
            start.countDown();

            assertThat(List.of(first.get(), second.get()))
                    .containsExactlyInAnyOrder(201, 409);
        }

        assertThat(jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM mall_shipment
                WHERE order_id = ? AND warehouse_id = ?
                """, Integer.class, ORDER_ONE_ID, WAREHOUSE_ONE_ID)).isEqualTo(1);
        assertThat(jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM mall_order_status_log
                WHERE order_id = ? AND from_status = 'PAID' AND to_status = 'PICKING'
                """, Integer.class, ORDER_ONE_ID)).isEqualTo(1);
    }

    @Test
    void shipsCrossWarehouseOrderAndTransitionsOrderAfterFinalGroup() throws Exception {
        long firstShipmentId = claim(
                ORDER_ONE_ID, WAREHOUSE_ONE_ID, platformAdministrator());
        mockMvc.perform(post(shipUrl(firstShipmentId))
                        .with(platformAdministrator())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(shippingBody("TRACK-FQ-A", 0)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.shipmentStatus").value("SHIPPED"))
                .andExpect(jsonPath("$.data.shipmentVersion").value(1))
                .andExpect(jsonPath("$.data.orderStatus").value("PICKING"))
                .andExpect(jsonPath("$.data.inventoryChanges[0].beforeOnHand").value(10))
                .andExpect(jsonPath("$.data.inventoryChanges[0].afterOnHand").value(8))
                .andExpect(jsonPath("$.data.inventoryChanges[0].beforeReserved").value(3))
                .andExpect(jsonPath("$.data.inventoryChanges[0].afterReserved").value(1));

        long secondShipmentId = claim(
                ORDER_ONE_ID, WAREHOUSE_TWO_ID, platformAdministrator());
        mockMvc.perform(post(shipUrl(secondShipmentId))
                        .with(platformAdministrator())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(shippingBody("TRACK-FQ-B", 0)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.orderStatus").value("SHIPPED"))
                .andExpect(jsonPath("$.data.orderVersion").value(4));

        jdbcTemplate.update("""
                INSERT INTO mall_shipment_event (
                    id, shipment_id, event_type, event_time, location,
                    description, visible_to_user, source
                ) VALUES (?, ?, 'TRANSIT', ?, NULL, 'internal routing note', 0, 'MALL')
                """, 9_829_100_000_000_090L, secondShipmentId,
                Timestamp.from(Instant.now().plusSeconds(60)));

        mockMvc.perform(get("/api/v1/orders/{orderId}", ORDER_ONE_ID)
                        .with(customer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.shipment.company").value("顺丰速运"))
                .andExpect(jsonPath("$.data.shipment.trackingNo").value("TRACK-FQ-B"))
                .andExpect(jsonPath("$.data.shipment.events.length()").value(1))
                .andExpect(jsonPath("$.data.shipment.events[0].status").value("SHIPPED"))
                .andExpect(jsonPath("$.data.shipment.events[0].actor").value("MALL"));

        assertThat(jdbcTemplate.queryForObject(
                "SELECT status FROM mall_order WHERE id = ?", String.class, ORDER_ONE_ID))
                .isEqualTo("SHIPPED");
        assertThat(jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM mall_order_status_log
                WHERE order_id = ? AND from_status = 'PICKING' AND to_status = 'SHIPPED'
                  AND actor_type = 'STAFF' AND accepted = 1
                """, Integer.class, ORDER_ONE_ID)).isEqualTo(1);
        assertThat(jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM mall_shipment_event e
                JOIN mall_shipment s ON s.id = e.shipment_id
                WHERE s.order_id = ? AND e.event_type = 'SHIPPED'
                """, Integer.class, ORDER_ONE_ID)).isEqualTo(2);
        assertThat(jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM mall_inventory_log
                WHERE order_id = ? AND biz_type = 'SHIP_DEDUCT'
                """, Integer.class, ORDER_ONE_ID)).isEqualTo(2);
    }

    @Test
    void signedCustomerAndStaffTokensCompletePaymentToReceiptAcrossTwoWarehouses() throws Exception {
        // Start from synthetic persisted order/reservations, not a fabricated paid order transition.
        jdbcTemplate.update("UPDATE mall_order SET status = 'PENDING_PAYMENT', paid_amount = 0, paid_at = NULL, version = 0 WHERE id = ?", ORDER_ONE_ID);
        String buyer = signedBearer(CUSTOMER_ID);
        String otherBuyer = signedBearer(VIEWER_ID);
        String staff = signedBearer(OPERATOR_ID);
        String admin = signedBearer(ADMIN_ID);
        String payment = objectMapper.writeValueAsString(Map.of("orderId", Long.toString(ORDER_ONE_ID), "result", "SUCCESS"));
        mockMvc.perform(post("/api/v1/payments/mock-pay").header("Authorization", otherBuyer)
                        .header("Idempotency-Key", "fq-journey-foreign").contentType(MediaType.APPLICATION_JSON).content(payment))
                .andExpect(status().isNotFound());
        mockMvc.perform(post("/api/v1/payments/mock-pay").header("Authorization", buyer)
                        .header("Idempotency-Key", "fq-journey-pay").contentType(MediaType.APPLICATION_JSON).content(payment))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.data.amount").value("100.00"));
        mockMvc.perform(post("/api/v1/payments/mock-pay").header("Authorization", buyer)
                        .header("Idempotency-Key", "fq-journey-pay").contentType(MediaType.APPLICATION_JSON).content(payment))
                .andExpect(status().isOk());
        mockMvc.perform(post(claimUrl(ORDER_ONE_ID, WAREHOUSE_ONE_ID)).header("Authorization", buyer))
                .andExpect(status().isForbidden());
        mockMvc.perform(post(claimUrl(ORDER_ONE_ID, WAREHOUSE_TWO_ID)).header("Authorization", staff))
                .andExpect(status().isForbidden());
        String first = mockMvc.perform(post(claimUrl(ORDER_ONE_ID, WAREHOUSE_ONE_ID)).header("Authorization", staff))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        long shipmentOne = Long.parseLong(objectMapper.readTree(first).path("data").path("shipmentId").asText());
        mockMvc.perform(post(shipUrl(shipmentOne)).header("Authorization", staff).contentType(MediaType.APPLICATION_JSON)
                        .content(shippingBody("JOURNEY-A", 0)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.orderStatus").value("PICKING"));
        mockMvc.perform(post("/api/v1/orders/{orderId}/confirm", ORDER_ONE_ID).header("Authorization", buyer))
                .andExpect(status().isConflict());
        String second = mockMvc.perform(post(claimUrl(ORDER_ONE_ID, WAREHOUSE_TWO_ID)).header("Authorization", admin))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        long shipmentTwo = Long.parseLong(objectMapper.readTree(second).path("data").path("shipmentId").asText());
        mockMvc.perform(post(shipUrl(shipmentTwo)).header("Authorization", staff).contentType(MediaType.APPLICATION_JSON)
                        .content(shippingBody("JOURNEY-B", 0)))
                .andExpect(status().isForbidden());
        mockMvc.perform(post(shipUrl(shipmentTwo)).header("Authorization", admin).contentType(MediaType.APPLICATION_JSON)
                        .content(shippingBody("JOURNEY-B", 0)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.orderStatus").value("SHIPPED"));
        mockMvc.perform(post("/api/v1/orders/{orderId}/confirm", ORDER_ONE_ID).header("Authorization", otherBuyer))
                .andExpect(status().isNotFound());
        for (int i = 0; i < 2; i++) {
            mockMvc.perform(post("/api/v1/orders/{orderId}/confirm", ORDER_ONE_ID).header("Authorization", buyer))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.data.status").value("COMPLETED"));
        }
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM mall_payment WHERE order_id = ? AND status = 'SUCCESS'", Integer.class, ORDER_ONE_ID)).isEqualTo(1);
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM mall_order_status_log WHERE order_id = ? AND to_status = 'COMPLETED' AND accepted = 1", Integer.class, ORDER_ONE_ID)).isEqualTo(1);
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM mall_inventory_log WHERE order_id = ? AND biz_type = 'SHIP_DEDUCT'", Integer.class, ORDER_ONE_ID)).isEqualTo(2);
        assertThat(jdbcTemplate.queryForObject("SELECT on_hand_qty FROM mall_inventory WHERE id = ?", Integer.class, INVENTORY_ONE_ID)).isEqualTo(8);
        assertThat(jdbcTemplate.queryForObject("SELECT on_hand_qty FROM mall_inventory WHERE id = ?", Integer.class, INVENTORY_TWO_ID)).isEqualTo(9);
        assertThat(jdbcTemplate.queryForObject("SELECT SUM(reserved_qty) FROM mall_inventory WHERE id IN (?, ?)", Integer.class, INVENTORY_ONE_ID, INVENTORY_TWO_ID)).isEqualTo(2);
    }

    private String signedBearer(long userId) {
        // Deliberately omit role claims: the real converter must load persisted RBAC assignments.
        return com.example.smartmall.test.TestAccessTokens.bearerWithoutRoleClaims(tokenContext, userId);
    }

    @Test
    void disconnectAfterStockDeductionRollsBackShipmentAndCanRecover() throws Exception {
        long shipment = claim(ORDER_ONE_ID, WAREHOUSE_ONE_ID, fulfillmentOperator());
        int orderVersion = jdbcTemplate.queryForObject("SELECT version FROM mall_order WHERE id = ?", Integer.class, ORDER_ONE_ID);
        var armed = new java.util.concurrent.atomic.AtomicBoolean(true);
        org.mockito.Mockito.doAnswer(call -> {
            if (armed.compareAndSet(true, false)) {
                assertThat(jdbcTemplate.queryForObject("SELECT on_hand_qty FROM mall_inventory WHERE id = ?", Integer.class, INVENTORY_ONE_ID)).isEqualTo(8);
                com.example.smartmall.test.MySqlTransactionDisconnect.killCurrentTransaction(jdbcTemplate, faultDataSource);
            }
            return call.callRealMethod();
        }).when(faultRepository).insertInventoryDeduction(org.mockito.ArgumentMatchers.any());
        var response = mockMvc.perform(post(shipUrl(shipment)).with(fulfillmentOperator()).contentType(MediaType.APPLICATION_JSON)
                        .content(shippingBody("DISCONNECT-RECOVERY", 0)))
                .andExpect(status().isServiceUnavailable()).andExpect(jsonPath("$.code").value("ERR-009"))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.header().string("Retry-After", "1"))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.header().string("Cache-Control", "no-store"))
                .andReturn().getResponse().getContentAsString();
        assertThat(response).doesNotContain("jdbc:mysql", "smart_mall_test", "Communications link", "HikariPool");
        assertThat(armed).isFalse();
        assertThat(jdbcTemplate.queryForObject("SELECT on_hand_qty FROM mall_inventory WHERE id = ?", Integer.class, INVENTORY_ONE_ID)).isEqualTo(10);
        assertThat(jdbcTemplate.queryForObject("SELECT reserved_qty FROM mall_inventory WHERE id = ?", Integer.class, INVENTORY_ONE_ID)).isEqualTo(3);
        assertThat(jdbcTemplate.queryForObject("SELECT version FROM mall_inventory WHERE id = ?", Integer.class, INVENTORY_ONE_ID)).isZero();
        assertThat(jdbcTemplate.queryForObject("SELECT SUM(shipped_qty) FROM mall_order_item WHERE order_id = ?", Integer.class, ORDER_ONE_ID)).isZero();
        assertThat(jdbcTemplate.queryForObject("SELECT status FROM mall_shipment WHERE id = ?", String.class, shipment)).isEqualTo("PICKING");
        assertThat(jdbcTemplate.queryForObject("SELECT version FROM mall_shipment WHERE id = ?", Integer.class, shipment)).isZero();
        assertThat(jdbcTemplate.queryForObject("SELECT version FROM mall_order WHERE id = ?", Integer.class, ORDER_ONE_ID)).isEqualTo(orderVersion);
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM mall_inventory_log WHERE order_id = ? AND biz_type = 'SHIP_DEDUCT'", Integer.class, ORDER_ONE_ID)).isZero();
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM mall_shipment_event WHERE shipment_id = ?", Integer.class, shipment)).isZero();
        mockMvc.perform(post(shipUrl(shipment)).with(fulfillmentOperator()).contentType(MediaType.APPLICATION_JSON)
                        .content(shippingBody("DISCONNECT-RECOVERY", 0)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.shipmentStatus").value("SHIPPED"));
        mockMvc.perform(post(shipUrl(shipment)).with(fulfillmentOperator()).contentType(MediaType.APPLICATION_JSON)
                        .content(shippingBody("DISCONNECT-RECOVERY", 0)))
                .andExpect(status().isConflict());
        assertThat(jdbcTemplate.queryForObject("SELECT on_hand_qty FROM mall_inventory WHERE id = ?", Integer.class, INVENTORY_ONE_ID)).isEqualTo(8);
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM mall_inventory_log WHERE order_id = ? AND biz_type = 'SHIP_DEDUCT'", Integer.class, ORDER_ONE_ID)).isEqualTo(1);
    }

    @Test
    void rejectsShippingOutsideWarehouseScope() throws Exception {
        long shipmentId = claim(
                ORDER_ONE_ID, WAREHOUSE_TWO_ID, platformAdministrator());

        mockMvc.perform(post(shipUrl(shipmentId))
                        .with(fulfillmentOperator())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(shippingBody("TRACK-FORBIDDEN", 0)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ERR-003"));

        assertThat(jdbcTemplate.queryForObject(
                "SELECT status FROM mall_shipment WHERE id = ?", String.class, shipmentId))
                .isEqualTo("PICKING");
    }

    @Test
    void appendsVisibleEventsAndDeduplicatesReplayWhileHidingInternalNotes() throws Exception {
        long shipmentId = claim(
                ORDER_ONE_ID, WAREHOUSE_ONE_ID, fulfillmentOperator());
        mockMvc.perform(post(shipUrl(shipmentId))
                        .with(fulfillmentOperator())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(shippingBody("TRACK-EVENTS", 0)))
                .andExpect(status().isOk());

        Instant shippedAt = latestEventTime(shipmentId);
        String transitBody = eventBody(
                "TRANSIT", shippedAt.plusSeconds(60), "深圳转运中心", "已到达转运中心", true);
        mockMvc.perform(post(eventUrl(shipmentId))
                        .with(fulfillmentOperator())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(transitBody))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.eventType").value("TRANSIT"))
                .andExpect(jsonPath("$.data.source").value("MALL"))
                .andExpect(jsonPath("$.data.replayed").value(false));

        mockMvc.perform(post(eventUrl(shipmentId))
                        .with(fulfillmentOperator())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(transitBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.replayed").value(true));

        Instant transitAt = latestEventTime(shipmentId);
        mockMvc.perform(post(eventUrl(shipmentId))
                        .with(fulfillmentOperator())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(eventBody(
                                "EXCEPTION", transitAt.plusSeconds(60), null,
                                "内部物流备注", false)))
                .andExpect(status().isCreated());

        mockMvc.perform(get("/api/v1/orders/{orderId}", ORDER_ONE_ID)
                        .with(customer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.shipment.events.length()").value(2))
                .andExpect(jsonPath("$.data.shipment.events[0].status").value("TRANSIT"));

        mockMvc.perform(post(eventUrl(shipmentId))
                        .with(fulfillmentOperator())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(eventBody(
                                "PICKED", transitAt.minusSeconds(1), null,
                                "过期事件", true)))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("ERR-007"));

        assertThat(jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM mall_shipment_event
                WHERE shipment_id = ? AND event_type = 'TRANSIT'
                """, Integer.class, shipmentId)).isEqualTo(1);
    }

    @Test
    void rejectsShipmentEventOutsideWarehouseScope() throws Exception {
        long shipmentId = claim(
                ORDER_ONE_ID, WAREHOUSE_TWO_ID, platformAdministrator());

        mockMvc.perform(post(eventUrl(shipmentId))
                        .with(fulfillmentOperator())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(eventBody(
                                "PICKED", Instant.now(), null, "已拣货", true)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ERR-003"));
    }

    @Test
    void acceptsMockLogisticsEventOnlyFromPlatformAdministrator() throws Exception {
        long shipmentId = claim(
                ORDER_ONE_ID, WAREHOUSE_ONE_ID, platformAdministrator());
        mockMvc.perform(post(shipUrl(shipmentId))
                        .with(platformAdministrator())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(shippingBody("TRACK-MOCK", 0)))
                .andExpect(status().isOk());

        String eventBody = eventBody(
                "TRANSIT", latestEventTime(shipmentId).plusSeconds(60),
                "Mock hub", "Mock transit event", true);
        mockMvc.perform(post(mockEventUrl(shipmentId))
                        .with(platformAdministrator())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(eventBody))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.source").value("MOCK_LOGISTICS"));

        mockMvc.perform(post(mockEventUrl(shipmentId))
                        .with(fulfillmentOperator())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(eventBody))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ERR-003"));
    }

    @Test
    void rejectsDuplicateShippingWithoutDoubleDeduction() throws Exception {
        long shipmentId = claim(
                ORDER_ONE_ID, WAREHOUSE_ONE_ID, fulfillmentOperator());
        mockMvc.perform(post(shipUrl(shipmentId))
                        .with(fulfillmentOperator())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(shippingBody("TRACK-ONCE", 0)))
                .andExpect(status().isOk());

        mockMvc.perform(post(shipUrl(shipmentId))
                        .with(fulfillmentOperator())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(shippingBody("TRACK-TWICE", 1)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ERR-006"));

        assertThat(jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM mall_inventory_log
                WHERE order_id = ? AND warehouse_id = ? AND biz_type = 'SHIP_DEDUCT'
                """, Integer.class, ORDER_ONE_ID, WAREHOUSE_ONE_ID)).isEqualTo(1);
        assertThat(jdbcTemplate.queryForObject(
                "SELECT on_hand_qty FROM mall_inventory WHERE id = ?",
                Integer.class, INVENTORY_ONE_ID)).isEqualTo(8);
    }

    @Test
    void validatesShippingRequestBeforeChangingFacts() throws Exception {
        long shipmentId = claim(
                ORDER_ONE_ID, WAREHOUSE_ONE_ID, fulfillmentOperator());

        mockMvc.perform(post(shipUrl(shipmentId))
                        .with(fulfillmentOperator())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(shippingBody("bad tracking", 0)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("ERR-001"));

        assertThat(jdbcTemplate.queryForObject(
                "SELECT status FROM mall_shipment WHERE id = ?", String.class, shipmentId))
                .isEqualTo("PICKING");
        assertThat(jdbcTemplate.queryForObject(
                "SELECT on_hand_qty FROM mall_inventory WHERE id = ?",
                Integer.class, INVENTORY_ONE_ID)).isEqualTo(10);
    }

    @Test
    void concurrentShippingHasExactlyOneWinner() throws Exception {
        long shipmentId = claim(
                ORDER_TWO_ID, WAREHOUSE_ONE_ID, fulfillmentOperator());
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        try (ExecutorService executor = Executors.newFixedThreadPool(2)) {
            Callable<Integer> ship = () -> {
                ready.countDown();
                start.await();
                return mockMvc.perform(post(shipUrl(shipmentId))
                                .with(fulfillmentOperator())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(shippingBody(
                                        "TRACK-CONCURRENT-" + Thread.currentThread().threadId(),
                                        0)))
                        .andReturn().getResponse().getStatus();
            };
            Future<Integer> first = executor.submit(ship);
            Future<Integer> second = executor.submit(ship);
            ready.await();
            start.countDown();

            assertThat(List.of(first.get(), second.get()))
                    .containsExactlyInAnyOrder(200, 409);
        }

        assertThat(jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM mall_inventory_log
                WHERE order_id = ? AND warehouse_id = ? AND biz_type = 'SHIP_DEDUCT'
                """, Integer.class, ORDER_TWO_ID, WAREHOUSE_ONE_ID)).isEqualTo(1);
        assertThat(jdbcTemplate.queryForObject(
                "SELECT status FROM mall_order WHERE id = ?", String.class, ORDER_TWO_ID))
                .isEqualTo("SHIPPED");
    }

    private org.springframework.security.test.web.servlet.request
            .SecurityMockMvcRequestPostProcessors.JwtRequestPostProcessor fulfillmentOperator() {
        return jwt()
                .jwt(token -> token.subject(Long.toString(OPERATOR_ID)))
                .authorities(
                        new SimpleGrantedAuthority("ROLE_FULFILLMENT_OPERATOR"),
                        new SimpleGrantedAuthority("fulfillment:manage"),
                        new SimpleGrantedAuthority("order:read-authorized"));
    }

    private String claimUrl(long orderId, long warehouseId) {
        return "/api/v1/admin/fulfillment/orders/" + orderId
                + "/warehouses/" + warehouseId + "/claim";
    }

    private long claim(
            long orderId,
            long warehouseId,
            org.springframework.security.test.web.servlet.request
                    .SecurityMockMvcRequestPostProcessors.JwtRequestPostProcessor principal)
            throws Exception {
        String response = mockMvc.perform(post(claimUrl(orderId, warehouseId)).with(principal))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return Long.parseLong(objectMapper.readTree(response)
                .path("data").path("shipmentId").asText());
    }

    private String shipUrl(long shipmentId) {
        return "/api/v1/admin/fulfillment/shipments/" + shipmentId + "/ship";
    }

    private String eventUrl(long shipmentId) {
        return "/api/v1/admin/fulfillment/shipments/" + shipmentId + "/events";
    }

    private String mockEventUrl(long shipmentId) {
        return "/api/v1/admin/fulfillment/shipments/" + shipmentId + "/mock-events";
    }

    @Test
    void subMillisecondEventsUseStoredPrecisionForReplayAndOrdering() throws Exception {
        String admin = signedBearer(ADMIN_ID);
        for (boolean mockLogistics : new boolean[] {false, true}) {
            long shipment = signedClaim(mockLogistics ? ORDER_THREE_ID : ORDER_ONE_ID,
                    mockLogistics ? WAREHOUSE_TWO_ID : WAREHOUSE_ONE_ID, admin);
            String url = mockLogistics ? mockEventUrl(shipment) : eventUrl(shipment);
            Instant incoming = Instant.parse("2026-10-30T08:09:10.123456789Z");
            Instant stored = Instant.parse("2026-10-30T08:09:10.123Z");
            String body = eventBody("PICKED", incoming, "Precision depot", "Synthetic precision event", true);
            var first = precisionEvent(url, admin, body, 201, false, stored);
            String eventId = first.path("eventId").asText();
            assertThat(latestEventTime(shipment)).isEqualTo(stored);

            assertThat(precisionEvent(url, admin, body, 200, true, stored).path("eventId").asText())
                    .isEqualTo(eventId);
            String fractionVariant = eventBody("PICKED", Instant.parse("2026-10-30T08:09:10.123999999Z"),
                    "Precision depot", "Synthetic precision event", true);
            assertThat(precisionEvent(url, admin, fractionVariant, 200, true, stored).path("eventId").asText())
                    .isEqualTo(eventId);
            assertThat(eventCount(shipment)).isEqualTo(1);

            precisionEvent(url, admin, eventBody("PICKED", incoming, "Precision depot",
                    "Different synthetic description", true), 201, false, stored);
            precisionEvent(url, admin, eventBody("TRANSIT", Instant.parse("2026-10-30T08:09:10.124999999Z"),
                    "Precision depot", "Later synthetic event", true), 201, false,
                    Instant.parse("2026-10-30T08:09:10.124Z"));
            assertThat(precisionEvent(url, admin, body, 200, true, stored).path("eventId").asText())
                    .isEqualTo(eventId);
            mockMvc.perform(post(url).header("Authorization", admin).contentType(MediaType.APPLICATION_JSON)
                            .content(eventBody("TRANSIT", Instant.parse("2026-10-30T08:09:10.122999999Z"),
                                    "Precision depot", "Earlier synthetic event", true)))
                    .andExpect(status().isUnprocessableEntity())
                    .andExpect(jsonPath("$.code").value("ERR-007"));
            assertThat(eventCount(shipment)).isEqualTo(3);
            assertThat(jdbcTemplate.queryForObject(
                    "SELECT COUNT(*) FROM mall_shipment_event WHERE shipment_id = ? AND source = ?",
                    Integer.class, shipment, mockLogistics ? "MOCK_LOGISTICS" : "MALL")).isEqualTo(3);
        }
    }

    @Test
    void concurrentSubMillisecondVariantsReplayOneStoredEvent() throws Exception {
        String admin = signedBearer(ADMIN_ID);
        for (boolean mockLogistics : new boolean[] {false, true}) {
            long shipment = signedClaim(mockLogistics ? ORDER_THREE_ID : ORDER_ONE_ID,
                    mockLogistics ? WAREHOUSE_TWO_ID : WAREHOUSE_ONE_ID, admin);
            String url = mockLogistics ? mockEventUrl(shipment) : eventUrl(shipment);
            CountDownLatch ready = new CountDownLatch(2);
            CountDownLatch start = new CountDownLatch(1);
            ExecutorService executor = Executors.newFixedThreadPool(2);
            try {
                List<Future<org.springframework.test.web.servlet.MvcResult>> requests = new java.util.ArrayList<>();
                for (String timestamp : List.of("2026-10-30T08:09:10.123100001Z", "2026-10-30T08:09:10.123900009Z")) {
                    String body = eventBody("PICKED", Instant.parse(timestamp), "Concurrent precision depot",
                            "Synthetic concurrent precision event", true);
                    requests.add(executor.submit(() -> {
                        ready.countDown();
                        if (!start.await(10, java.util.concurrent.TimeUnit.SECONDS)) {
                            throw new IllegalStateException("Synthetic event start timed out.");
                        }
                        return mockMvc.perform(post(url).header("Authorization", admin)
                                .contentType(MediaType.APPLICATION_JSON).content(body)).andReturn();
                    }));
                }
                assertThat(ready.await(10, java.util.concurrent.TimeUnit.SECONDS)).isTrue();
                start.countDown();
                var first = requests.get(0).get(10, java.util.concurrent.TimeUnit.SECONDS);
                var second = requests.get(1).get(10, java.util.concurrent.TimeUnit.SECONDS);
                assertThat(List.of(first.getResponse().getStatus(), second.getResponse().getStatus()))
                        .containsExactlyInAnyOrder(201, 200);
                var firstData = objectMapper.readTree(first.getResponse().getContentAsString()).path("data");
                var secondData = objectMapper.readTree(second.getResponse().getContentAsString()).path("data");
                assertThat(firstData.path("eventId").asText()).isEqualTo(secondData.path("eventId").asText());
                assertThat(List.of(firstData.path("replayed").asBoolean(), secondData.path("replayed").asBoolean()))
                        .containsExactlyInAnyOrder(false, true);
                Instant stored = Instant.parse("2026-10-30T08:09:10.123Z");
                assertThat(Instant.parse(firstData.path("eventTime").asText())).isEqualTo(stored);
                assertThat(Instant.parse(secondData.path("eventTime").asText())).isEqualTo(stored);
                assertThat(latestEventTime(shipment)).isEqualTo(stored);
                assertThat(eventCount(shipment)).isEqualTo(1);
            } finally {
                start.countDown();
                executor.shutdownNow();
            }
        }
    }

    private com.fasterxml.jackson.databind.JsonNode precisionEvent(String url, String bearer,
            String body, int expectedStatus, boolean replayed, Instant expectedTime) throws Exception {
        var response = mockMvc.perform(post(url).header("Authorization", bearer)
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().is(expectedStatus))
                .andExpect(jsonPath("$.data.replayed").value(replayed)).andReturn();
        var data = objectMapper.readTree(response.getResponse().getContentAsString()).path("data");
        assertThat(Instant.parse(data.path("eventTime").asText())).isEqualTo(expectedTime);
        return data;
    }

    private String eventBody(
            String eventType,
            Instant eventTime,
            String location,
            String description,
            boolean visibleToUser) throws Exception {
        return objectMapper.writeValueAsString(Map.of(
                "eventType", eventType,
                "eventTime", eventTime.toString(),
                "location", location == null ? "" : location,
                "description", description,
                "visibleToUser", visibleToUser));
    }

    private Instant latestEventTime(long shipmentId) {
        return jdbcTemplate.queryForObject(
                "SELECT MAX(event_time) FROM mall_shipment_event WHERE shipment_id = ?",
                Timestamp.class, shipmentId).toInstant();
    }

    private String shippingBody(String trackingNo, int version) throws Exception {
        return objectMapper.writeValueAsString(Map.of(
                "carrierCode", "SF",
                "carrierName", "顺丰速运",
                "trackingNo", trackingNo,
                "version", version));
    }

    private org.springframework.security.test.web.servlet.request
            .SecurityMockMvcRequestPostProcessors.JwtRequestPostProcessor platformAdministrator() {
        return jwt()
                .jwt(token -> token.subject(Long.toString(ADMIN_ID)))
                .authorities(
                        new SimpleGrantedAuthority("ROLE_PLATFORM_ADMIN"),
                        new SimpleGrantedAuthority("fulfillment:manage"),
                        new SimpleGrantedAuthority("order:read-authorized"));
    }

    private org.springframework.security.test.web.servlet.request
            .SecurityMockMvcRequestPostProcessors.JwtRequestPostProcessor customer() {
        return jwt()
                .jwt(token -> token.subject(Long.toString(CUSTOMER_ID)))
                .authorities(
                        new SimpleGrantedAuthority("ROLE_CUSTOMER"),
                        new SimpleGrantedAuthority("order:read-own"));
    }

    private void insertFixtures() {
        insertUsersAndCatalog();
        insertWarehouses();
        insertInventories();
        insertOrder(
                ORDER_ONE_ID, "FQ-ORDER-1", "PAID", "2026-10-02T10:00:00Z", 100);
        insertOrder(
                ORDER_TWO_ID, "FQ-ORDER-2", "PICKING", "2026-10-02T11:00:00Z", 20);
        insertOrder(
                ORDER_THREE_ID, "FQ-ORDER-3", "PAID", "2026-10-02T12:00:00Z", 60);

        insertAddress(ORDER_ONE_ID, 50, "李小明", "13800138000", "科技园88号8栋");
        insertAddress(ORDER_TWO_ID, 51, "王小红", "13900139000", "创新路66号");
        insertAddress(ORDER_THREE_ID, 52, "赵小刚", "13700137000", "软件园99号");

        insertItem(40, ORDER_ONE_ID, SKU_ONE_ID, "FQ-SKU-1", "Queue item one", 20, 2);
        insertItem(41, ORDER_ONE_ID, SKU_TWO_ID, "FQ-SKU-2", "Queue item two", 60, 1);
        insertItem(42, ORDER_TWO_ID, SKU_ONE_ID, "FQ-SKU-1", "Queue item one", 20, 1);
        insertItem(43, ORDER_THREE_ID, SKU_TWO_ID, "FQ-SKU-2", "Queue item two", 60, 1);

        insertReserveLog(60, ORDER_ONE_ID, WAREHOUSE_ONE_ID, SKU_ONE_ID, 2, "fq-reserve-1");
        insertReserveLog(61, ORDER_ONE_ID, WAREHOUSE_TWO_ID, SKU_TWO_ID, 1, "fq-reserve-2");
        insertReserveLog(62, ORDER_TWO_ID, WAREHOUSE_ONE_ID, SKU_ONE_ID, 1, "fq-reserve-3");
        insertReserveLog(63, ORDER_THREE_ID, WAREHOUSE_TWO_ID, SKU_TWO_ID, 1, "fq-reserve-4");
    }

    private void insertUsersAndCatalog() {
        jdbcTemplate.update("""
                INSERT INTO sys_user (id, username, password_hash, nickname, status)
                VALUES
                  (?, 'fulfillment_queue_operator', '$2a$12$test-only-unused-hash', 'Operator', 'ACTIVE'),
                  (?, 'fulfillment_queue_viewer', '$2a$12$test-only-unused-hash', 'Viewer', 'ACTIVE'),
                  (?, 'fulfillment_queue_admin', '$2a$12$test-only-unused-hash', 'Admin', 'ACTIVE'),
                  (?, 'fulfillment_queue_customer', '$2a$12$test-only-unused-hash', 'Customer', 'ACTIVE')
                """, OPERATOR_ID, VIEWER_ID, ADMIN_ID, CUSTOMER_ID);
        for (var role : Map.of(CUSTOMER_ID, "CUSTOMER", VIEWER_ID, "CUSTOMER",
                OPERATOR_ID, "FULFILLMENT_OPERATOR", ADMIN_ID, "PLATFORM_ADMIN").entrySet()) {
            jdbcTemplate.update("INSERT INTO sys_user_role (user_id, role_id) SELECT ?, id FROM sys_role WHERE role_code = ?", role.getKey(), role.getValue());
        }
        jdbcTemplate.update("""
                INSERT INTO mall_category
                  (id, parent_id, category_code, name, level, path, status)
                VALUES (?, NULL, 'TEST_FULFILLMENT_QUEUE', 'Queue root', 1, '/', 'ENABLED')
                """, CATEGORY_ID);
        jdbcTemplate.update("""
                INSERT INTO mall_product
                  (id, product_no, category_id, title, status, created_by, updated_by)
                VALUES (?, 'TEST-FQ-PRODUCT', ?, 'Queue product', 'ON_SALE', ?, ?)
                """, PRODUCT_ID, CATEGORY_ID, ADMIN_ID, ADMIN_ID);
        jdbcTemplate.update("""
                INSERT INTO mall_sku
                  (id, product_id, sku_code, spec_json, spec_hash, sale_price, status)
                VALUES
                  (?, ?, 'FQ-SKU-1', JSON_OBJECT('color', 'black'),
                   UNHEX(SHA2('fq-sku-1', 256)), 20.00, 'ENABLED'),
                  (?, ?, 'FQ-SKU-2', JSON_OBJECT('color', 'white'),
                   UNHEX(SHA2('fq-sku-2', 256)), 60.00, 'ENABLED')
                """, SKU_ONE_ID, PRODUCT_ID, SKU_TWO_ID, PRODUCT_ID);
    }

    private void insertWarehouses() {
        jdbcTemplate.update("""
                INSERT INTO mall_warehouse (id, warehouse_code, name, status)
                VALUES
                  (?, 'FQ-WH-A', 'Queue warehouse A', 'ENABLED'),
                  (?, 'FQ-WH-B', 'Queue warehouse B', 'ENABLED')
                """, WAREHOUSE_ONE_ID, WAREHOUSE_TWO_ID);
        jdbcTemplate.update("""
                INSERT INTO sys_user_warehouse (user_id, warehouse_id, assigned_by)
                VALUES (?, ?, ?)
                """, OPERATOR_ID, WAREHOUSE_ONE_ID, ADMIN_ID);
    }

    private void insertInventories() {
        jdbcTemplate.update("""
                INSERT INTO mall_inventory
                  (id, warehouse_id, sku_id, on_hand_qty, reserved_qty, version)
                VALUES
                  (?, ?, ?, 10, 3, 0),
                  (?, ?, ?, 10, 2, 0)
                """, INVENTORY_ONE_ID, WAREHOUSE_ONE_ID, SKU_ONE_ID,
                INVENTORY_TWO_ID, WAREHOUSE_TWO_ID, SKU_TWO_ID);
    }

    private void insertOrder(
            long orderId, String orderNo, String status, String paidAt, int amount) {
        jdbcTemplate.update("""
                INSERT INTO mall_order
                  (id, order_no, user_id, status, subtotal, discount_amount,
                   shipping_fee, payable_amount, paid_amount, idempotency_key,
                   request_hash, preview_token_hash, source, paid_at, version)
                VALUES (?, ?, ?, ?, ?, 0.00, 0.00, ?, ?, ?,
                        UNHEX(SHA2(?, 256)), UNHEX(SHA2(CONCAT(?, '-preview'), 256)),
                        'WEB', ?, 2)
                """,
                orderId, orderNo, CUSTOMER_ID, status, amount, amount, amount,
                "fq-key-" + orderId, orderNo, orderNo, Timestamp.from(Instant.parse(paidAt)));
    }

    private void insertAddress(
            long orderId, long suffix, String receiver, String phone, String detail) {
        var protectedAddress = userAddressService.protectAddressSnapshot(
                receiver, phone, detail);
        jdbcTemplate.update("""
                INSERT INTO mall_order_address
                  (id, order_id, receiver_cipher, phone_cipher, phone_hash,
                   province_code, city_code, district_code, detail_cipher, snapshot_hash)
                VALUES (?, ?, ?, ?, UNHEX(SHA2(?, 256)),
                        '440000', '440300', '440305', ?, UNHEX(SHA2(?, 256)))
                """,
                9_829_100_000_000_000L + suffix,
                orderId,
                protectedAddress.receiverCipher(),
                protectedAddress.phoneCipher(),
                phone,
                protectedAddress.detailCipher(),
                "snapshot-" + orderId);
    }

    private void insertItem(
            long suffix,
            long orderId,
            long skuId,
            String skuCode,
            String title,
            int unitPrice,
            int quantity) {
        jdbcTemplate.update("""
                INSERT INTO mall_order_item
                  (id, order_id, product_id, sku_id, product_no_snapshot,
                   sku_code_snapshot, title_snapshot, spec_snapshot, unit_price,
                   quantity, discount_amount, line_amount)
                VALUES (?, ?, ?, ?, 'TEST-FQ-PRODUCT', ?, ?,
                        JSON_OBJECT('color', 'test'), ?, ?, 0.00, ?)
                """,
                9_829_100_000_000_000L + suffix,
                orderId, PRODUCT_ID, skuId, skuCode, title,
                unitPrice, quantity, unitPrice * quantity);
    }

    private void insertReserveLog(
            long suffix,
            long orderId,
            long warehouseId,
            long skuId,
            int quantity,
            String key) {
        jdbcTemplate.update("""
                INSERT INTO mall_inventory_log
                  (id, warehouse_id, sku_id, order_id, biz_type, idempotency_key,
                   delta_on_hand, delta_reserved, before_on_hand, after_on_hand,
                   before_reserved, after_reserved, reason, actor_user_id, trace_id)
                VALUES (?, ?, ?, ?, 'RESERVE', ?, 0, ?, 10, 10, 0, ?,
                        'Queue fixture reservation', ?, '01K6HT00000000000000000000')
                """,
                9_829_100_000_000_000L + suffix,
                warehouseId, skuId, orderId, key, quantity, quantity, CUSTOMER_ID);
    }

    private void deleteFixtures() {
        jdbcTemplate.update("DELETE FROM mall_payment WHERE order_id IN (?, ?, ?)", ORDER_ONE_ID, ORDER_TWO_ID, ORDER_THREE_ID);
        jdbcTemplate.update("""
                DELETE e FROM mall_shipment_event e
                JOIN mall_shipment s ON s.id = e.shipment_id
                WHERE s.order_id IN (?, ?, ?)
                """, ORDER_ONE_ID, ORDER_TWO_ID, ORDER_THREE_ID);
        jdbcTemplate.update("""
                DELETE si FROM mall_shipment_item si
                JOIN mall_shipment s ON s.id = si.shipment_id
                WHERE s.order_id IN (?, ?, ?)
                """, ORDER_ONE_ID, ORDER_TWO_ID, ORDER_THREE_ID);
        jdbcTemplate.update("DELETE FROM mall_shipment WHERE order_id IN (?, ?, ?)",
                ORDER_ONE_ID, ORDER_TWO_ID, ORDER_THREE_ID);
        jdbcTemplate.update("DELETE FROM mall_inventory_log WHERE order_id IN (?, ?, ?)",
                ORDER_ONE_ID, ORDER_TWO_ID, ORDER_THREE_ID);
        jdbcTemplate.update("DELETE FROM mall_order_status_log WHERE order_id IN (?, ?, ?)",
                ORDER_ONE_ID, ORDER_TWO_ID, ORDER_THREE_ID);
        jdbcTemplate.update("DELETE FROM mall_order_item WHERE order_id IN (?, ?, ?)",
                ORDER_ONE_ID, ORDER_TWO_ID, ORDER_THREE_ID);
        jdbcTemplate.update("DELETE FROM mall_order_address WHERE order_id IN (?, ?, ?)",
                ORDER_ONE_ID, ORDER_TWO_ID, ORDER_THREE_ID);
        jdbcTemplate.update("DELETE FROM mall_order WHERE id IN (?, ?, ?)",
                ORDER_ONE_ID, ORDER_TWO_ID, ORDER_THREE_ID);
        jdbcTemplate.update("DELETE FROM sys_user_warehouse WHERE user_id IN (?, ?, ?, ?)", OPERATOR_ID, VIEWER_ID, ADMIN_ID, CUSTOMER_ID);
        jdbcTemplate.update("DELETE FROM mall_inventory WHERE id IN (?, ?)",
                INVENTORY_ONE_ID, INVENTORY_TWO_ID);
        jdbcTemplate.update("DELETE FROM mall_warehouse WHERE id IN (?, ?)",
                WAREHOUSE_ONE_ID, WAREHOUSE_TWO_ID);
        jdbcTemplate.update("DELETE FROM mall_sku WHERE id IN (?, ?)", SKU_ONE_ID, SKU_TWO_ID);
        jdbcTemplate.update("DELETE FROM mall_product WHERE id = ?", PRODUCT_ID);
        jdbcTemplate.update("DELETE FROM mall_category WHERE id = ?", CATEGORY_ID);
        jdbcTemplate.update("DELETE FROM sys_user_role WHERE user_id IN (?, ?, ?, ?)",
                OPERATOR_ID, VIEWER_ID, ADMIN_ID, CUSTOMER_ID);
        jdbcTemplate.update("DELETE FROM sys_user WHERE id IN (?, ?, ?, ?)",
                OPERATOR_ID, VIEWER_ID, ADMIN_ID, CUSTOMER_ID);
    }

    private static String base64(String value) {
        return Base64.getEncoder().encodeToString(value.getBytes(StandardCharsets.UTF_8));
    }
}
