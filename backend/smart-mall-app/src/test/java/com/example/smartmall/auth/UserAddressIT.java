package com.example.smartmall.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.smartmall.auth.domain.AccessTokenIssuer;
import com.example.smartmall.auth.domain.SensitiveValueHasher;
import com.example.smartmall.test.JwtTestKeys;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
class UserAddressIT {

    private static final long OWNER_ID = 9_200_000_000_000_001L;
    private static final long OTHER_OWNER_ID = 9_200_000_000_000_002L;
    private static final long ADMIN_ID = 9_200_000_000_000_003L;
    private static final long CUSTOMER_ROLE_ID = 1L;
    private static final long PLATFORM_ADMIN_ROLE_ID = 5L;
    private static final String ENCRYPTION_KEY = base64("0123456789abcdef0123456789abcdef");
    private static final String HMAC_KEY = base64("abcdef0123456789abcdef0123456789");
    private static final String CREATE_ADDRESS = """
            {
              "receiver":"张三",
              "phone":"13800138000",
              "provinceCode":"110000",
              "cityCode":"110100",
              "districtCode":"110105",
              "detail":"建国路88号测试大厦",
              "addressLabel":"家",
              "isDefault":%s
            }
            """;
    private static final String UPDATE_ADDRESS = """
            {
              "receiver":"李四",
              "phone":"13900139000",
              "provinceCode":"310000",
              "cityCode":"310100",
              "districtCode":"310115",
              "detail":"世纪大道100号更新地址",
              "addressLabel":"公司"
            }
            """;

    @Container
    private static final MySQLContainer<?> MYSQL = new MySQLContainer<>(
            DockerImageName.parse("mysql:8.0.36"))
            .withDatabaseName("smart_mall_address_it")
            .withUsername("smart_mall_test")
            .withPassword("smart_mall_test_password")
            .withCommand("--log-bin-trust-function-creators=1");

    @Container
    private static final GenericContainer<?> REDIS = new GenericContainer<>(
            DockerImageName.parse("redis:7.2.14-alpine"))
            .withExposedPorts(6379);

    @DynamicPropertySource
    static void registerProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", MYSQL::getJdbcUrl);
        registry.add("spring.datasource.username", MYSQL::getUsername);
        registry.add("spring.datasource.password", MYSQL::getPassword);
        registry.add("spring.data.redis.host", REDIS::getHost);
        registry.add("spring.data.redis.port", () -> REDIS.getMappedPort(6379));
        registry.add("spring.data.redis.password", () -> "");
        registry.add("smart-mall.security.secrets.pii-encryption-key", () -> ENCRYPTION_KEY);
        registry.add("smart-mall.security.secrets.pii-hmac-key", () -> HMAC_KEY);
        registry.add("smart-mall.security.secrets.jwt-private-key", JwtTestKeys::privateKey);
        registry.add("smart-mall.security.secrets.jwt-public-key", JwtTestKeys::publicKey);
        registry.add("smart-mall.security.cors.allowed-origins[0]", () -> "http://localhost:5173");
        registry.add("management.health.elasticsearch.enabled", () -> "false");
        registry.add("spring.data.redis.repositories.enabled", () -> "false");
        registry.add("springdoc.api-docs.enabled", () -> "false");
    }

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private StringRedisTemplate redisTemplate;

    @Autowired
    private AccessTokenIssuer accessTokenIssuer;

    @Autowired
    private SensitiveValueHasher valueHasher;

    @Autowired
    private ObjectMapper objectMapper;

    @BeforeEach
    void resetState() {
        jdbcTemplate.execute("DROP TRIGGER IF EXISTS test_reject_default_address");
        clearRbacCache();
        deleteTestData();
        createUser(OWNER_ID, "address_owner");
        createUser(OTHER_OWNER_ID, "address_other");
        createUser(ADMIN_ID, "address_admin");
        assignRole(OWNER_ID, CUSTOMER_ROLE_ID);
        assignRole(OTHER_OWNER_ID, CUSTOMER_ROLE_ID);
        assignRole(ADMIN_ID, PLATFORM_ADMIN_ROLE_ID);
    }

    @AfterEach
    void cleanFailureTrigger() {
        jdbcTemplate.execute("DROP TRIGGER IF EXISTS test_reject_default_address");
    }

    @Test
    void addressEndpointsRequireAuthenticationAndCustomerRole() throws Exception {
        mockMvc.perform(get("/api/v1/users/me/addresses"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("ERR-004"));

        mockMvc.perform(get("/api/v1/users/me/addresses")
                        .header(HttpHeaders.AUTHORIZATION, bearer(token(ADMIN_ID, "address_admin"))))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ERR-003"));
    }

    @Test
    void createsFirstAddressAsDefaultAndStoresOnlyProtectedPii() throws Exception {
        MvcResult result = mockMvc.perform(postAddress(OWNER_ID, false))
                .andExpect(status().isCreated())
                .andExpect(header().string(HttpHeaders.LOCATION,
                        org.hamcrest.Matchers.matchesPattern("/api/v1/users/me/addresses/[0-9]+")))
                .andExpect(jsonPath("$.data.receiverMasked").value("张*"))
                .andExpect(jsonPath("$.data.phoneMasked").value("138****8000"))
                .andExpect(jsonPath("$.data.detailMasked").value("建国路***"))
                .andExpect(jsonPath("$.data.isDefault").value(true))
                .andReturn();
        long addressId = addressId(result);

        var stored = jdbcTemplate.queryForMap("""
                SELECT receiver_cipher, phone_cipher, phone_hash, detail_cipher, is_default
                FROM sys_user_address WHERE id = ?
                """, addressId);
        assertThat((byte[]) stored.get("receiver_cipher"))
                .asString(StandardCharsets.UTF_8).doesNotContain("张三");
        assertThat((byte[]) stored.get("phone_cipher"))
                .asString(StandardCharsets.UTF_8).doesNotContain("13800138000");
        assertThat((byte[]) stored.get("detail_cipher"))
                .asString(StandardCharsets.UTF_8).doesNotContain("建国路88号测试大厦");
        assertThat((byte[]) stored.get("phone_hash"))
                .containsExactly(valueHasher.hash("13800138000"));
        assertThat(stored.get("is_default")).isEqualTo(Boolean.TRUE);
        assertThat(result.getResponse().getContentAsString())
                .doesNotContain("张三", "13800138000", "建国路88号测试大厦");
    }

    @Test
    void listsUpdatesAndSoftDeletesOnlyCurrentUsersAddresses() throws Exception {
        long ownerAddress = createAddress(OWNER_ID, false);
        long otherAddress = createAddress(OTHER_OWNER_ID, false);

        mockMvc.perform(get("/api/v1/users/me/addresses")
                        .header(HttpHeaders.AUTHORIZATION, bearer(token(OWNER_ID, "address_owner"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(1))
                .andExpect(jsonPath("$.data[0].id").value(Long.toString(ownerAddress)));

        mockMvc.perform(patch("/api/v1/users/me/addresses/{addressId}", ownerAddress)
                        .header(HttpHeaders.AUTHORIZATION, bearer(token(OWNER_ID, "address_owner")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(UPDATE_ADDRESS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.receiverMasked").value("李*"))
                .andExpect(jsonPath("$.data.phoneMasked").value("139****9000"))
                .andExpect(jsonPath("$.data.addressLabel").value("公司"));

        mockMvc.perform(delete("/api/v1/users/me/addresses/{addressId}", otherAddress)
                        .header(HttpHeaders.AUTHORIZATION, bearer(token(OWNER_ID, "address_owner"))))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("ERR-005"));

        mockMvc.perform(delete("/api/v1/users/me/addresses/{addressId}", ownerAddress)
                        .header(HttpHeaders.AUTHORIZATION, bearer(token(OWNER_ID, "address_owner"))))
                .andExpect(status().isNoContent());

        assertThat(jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM sys_user_address
                WHERE id = ? AND deleted_at IS NOT NULL AND is_default = 0
                """, Integer.class, ownerAddress)).isEqualTo(1);
        assertThat(jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM sys_user_address
                WHERE id = ? AND deleted_at IS NULL
                """, Integer.class, otherAddress)).isEqualTo(1);
    }

    @Test
    void hidesOtherOwnersAddressAcrossMutationEndpoints() throws Exception {
        long otherAddress = createAddress(OTHER_OWNER_ID, false);
        String ownerToken = bearer(token(OWNER_ID, "address_owner"));

        mockMvc.perform(patch("/api/v1/users/me/addresses/{addressId}", otherAddress)
                        .header(HttpHeaders.AUTHORIZATION, ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(UPDATE_ADDRESS))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("ERR-005"));
        mockMvc.perform(patch("/api/v1/users/me/addresses/{addressId}/default", otherAddress)
                        .header(HttpHeaders.AUTHORIZATION, ownerToken))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("ERR-005"));
        mockMvc.perform(delete("/api/v1/users/me/addresses/{addressId}", otherAddress)
                        .header(HttpHeaders.AUTHORIZATION, ownerToken))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("ERR-005"));
    }

    @Test
    void switchesDefaultAndPromotesRemainingAddressWhenDefaultIsDeleted() throws Exception {
        long first = createAddress(OWNER_ID, false);
        long second = createAddress(OWNER_ID, false);

        mockMvc.perform(patch("/api/v1/users/me/addresses/{addressId}/default", second)
                        .header(HttpHeaders.AUTHORIZATION, bearer(token(OWNER_ID, "address_owner"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.isDefault").value(true));
        assertThat(defaultAddressIds(OWNER_ID)).containsExactly(second);

        mockMvc.perform(delete("/api/v1/users/me/addresses/{addressId}", second)
                        .header(HttpHeaders.AUTHORIZATION, bearer(token(OWNER_ID, "address_owner"))))
                .andExpect(status().isNoContent());

        assertThat(defaultAddressIds(OWNER_ID)).containsExactly(first);
    }

    @Test
    void concurrentDefaultChangesRemainSerializedAndUnique() throws Exception {
        createAddress(OWNER_ID, false);
        long second = createAddress(OWNER_ID, false);
        long third = createAddress(OWNER_ID, false);
        String ownerToken = bearer(token(OWNER_ID, "address_owner"));
        CyclicBarrier start = new CyclicBarrier(2);
        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            Future<Integer> setSecond = executor.submit(() -> {
                start.await();
                return responseStatus(patch(
                        "/api/v1/users/me/addresses/{addressId}/default", second)
                        .header(HttpHeaders.AUTHORIZATION, ownerToken));
            });
            Future<Integer> setThird = executor.submit(() -> {
                start.await();
                return responseStatus(patch(
                        "/api/v1/users/me/addresses/{addressId}/default", third)
                        .header(HttpHeaders.AUTHORIZATION, ownerToken));
            });

            assertThat(List.of(setSecond.get(), setThird.get())).containsOnly(200);
        } finally {
            executor.shutdownNow();
        }

        assertThat(defaultAddressIds(OWNER_ID)).hasSize(1);
    }

    @Test
    void failedDefaultWriteRollsBackClearedDefault() throws Exception {
        long first = createAddress(OWNER_ID, false);
        long second = createAddress(OWNER_ID, false);
        jdbcTemplate.execute("""
                CREATE TRIGGER test_reject_default_address
                BEFORE UPDATE ON sys_user_address
                FOR EACH ROW
                BEGIN
                  IF NEW.id = %d AND NEW.is_default = 1 THEN
                    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'test default failure';
                  END IF;
                END
                """.formatted(second));

        mockMvc.perform(patch("/api/v1/users/me/addresses/{addressId}/default", second)
                        .header(HttpHeaders.AUTHORIZATION, bearer(token(OWNER_ID, "address_owner"))))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.code").value("ERR-017"));

        assertThat(defaultAddressIds(OWNER_ID)).containsExactly(first);
    }

    @Test
    void rejectsInvalidAddressInputBeforeWriting() throws Exception {
        String invalid = CREATE_ADDRESS.formatted(false).replace("13800138000", "1380000");

        mockMvc.perform(post("/api/v1/users/me/addresses")
                        .header(HttpHeaders.AUTHORIZATION, bearer(token(OWNER_ID, "address_owner")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(invalid))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("ERR-001"))
                .andExpect(jsonPath("$.fieldErrors[0].field").value("phone"));

        assertThat(jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM sys_user_address WHERE user_id = ?
                """, Integer.class, OWNER_ID)).isZero();
    }

    private org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder postAddress(
            long userId,
            boolean defaultAddress) {
        String username = userId == OWNER_ID ? "address_owner" : "address_other";
        return post("/api/v1/users/me/addresses")
                .header(HttpHeaders.AUTHORIZATION, bearer(token(userId, username)))
                .contentType(MediaType.APPLICATION_JSON)
                .content(CREATE_ADDRESS.formatted(defaultAddress));
    }

    private long createAddress(long userId, boolean defaultAddress) throws Exception {
        return addressId(mockMvc.perform(postAddress(userId, defaultAddress))
                .andExpect(status().isCreated())
                .andReturn());
    }

    private long addressId(MvcResult result) throws Exception {
        JsonNode body = objectMapper.readTree(result.getResponse().getContentAsByteArray());
        return Long.parseUnsignedLong(body.path("data").path("id").asText());
    }

    private int responseStatus(
            org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder request)
            throws Exception {
        return mockMvc.perform(request).andReturn().getResponse().getStatus();
    }

    private String token(long userId, String username) {
        return accessTokenIssuer.issue(userId, username, List.of("JWT_CLAIM_IS_NOT_AUTHORITY")).value();
    }

    private String bearer(String token) {
        return "Bearer " + token;
    }

    private void createUser(long userId, String username) {
        jdbcTemplate.update("""
                INSERT INTO sys_user (id, username, password_hash, nickname, status)
                VALUES (?, ?, '$2a$12$test-only-unused-hash', ?, 'ACTIVE')
                """, userId, username, username);
    }

    private void assignRole(long userId, long roleId) {
        jdbcTemplate.update("""
                INSERT INTO sys_user_role (user_id, role_id, assigned_by)
                VALUES (?, ?, NULL)
                """, userId, roleId);
    }

    private List<Long> defaultAddressIds(long userId) {
        return jdbcTemplate.queryForList("""
                SELECT id FROM sys_user_address
                WHERE user_id = ? AND is_default = 1 AND deleted_at IS NULL
                """, Long.class, userId);
    }

    private void clearRbacCache() {
        Set<String> keys = redisTemplate.keys("smart-mall:rbac:*");
        if (keys != null && !keys.isEmpty()) {
            redisTemplate.delete(keys);
        }
    }

    private void deleteTestData() {
        for (long userId : List.of(OWNER_ID, OTHER_OWNER_ID, ADMIN_ID)) {
            jdbcTemplate.update("DELETE FROM sys_user_address WHERE user_id = ?", userId);
            jdbcTemplate.update("DELETE FROM sys_user_role WHERE user_id = ?", userId);
            jdbcTemplate.update("DELETE FROM sys_user WHERE id = ?", userId);
        }
    }

    private static String base64(String value) {
        return Base64.getEncoder().encodeToString(value.getBytes(StandardCharsets.UTF_8));
    }
}
