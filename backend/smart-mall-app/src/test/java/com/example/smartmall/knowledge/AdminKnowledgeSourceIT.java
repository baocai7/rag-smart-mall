package com.example.smartmall.knowledge;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.smartmall.test.JwtTestKeys;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
class AdminKnowledgeSourceIT {

    private static final long USER_ID = 99500001L;
    private static final long SOURCE_ID = 99500002L;

    @Container
    private static final MySQLContainer<?> MYSQL = new MySQLContainer<>(
            DockerImageName.parse("mysql:8.0.36"))
            .withDatabaseName("smart_mall_admin_knowledge_source_it")
            .withUsername("smart_mall_test")
            .withPassword("smart_mall_test_password");

    @DynamicPropertySource
    static void registerProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", MYSQL::getJdbcUrl);
        registry.add("spring.datasource.username", MYSQL::getUsername);
        registry.add("spring.datasource.password", MYSQL::getPassword);
        registry.add("spring.data.redis.host", () -> "127.0.0.1");
        registry.add("spring.data.redis.port", () -> 1);
        registry.add("smart-mall.security.secrets.pii-encryption-key",
                () -> "MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=");
        registry.add("smart-mall.security.secrets.pii-hmac-key",
                () -> "YWJjZGVmMDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=");
        registry.add("smart-mall.security.secrets.jwt-private-key", JwtTestKeys::privateKey);
        registry.add("smart-mall.security.secrets.jwt-public-key", JwtTestKeys::publicKey);
        registry.add("management.health.redis.enabled", () -> false);
        registry.add("management.health.elasticsearch.enabled", () -> false);
        registry.add("spring.data.redis.repositories.enabled", () -> false);
        registry.add("springdoc.api-docs.enabled", () -> false);
    }

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @BeforeEach
    void insertFixture() {
        jdbcTemplate.update("DELETE FROM ai_knowledge_source WHERE id = ?", SOURCE_ID);
        jdbcTemplate.update("DELETE FROM sys_user WHERE id = ?", USER_ID);
        jdbcTemplate.update("""
                INSERT INTO sys_user (id, username, password_hash, nickname, status)
                VALUES (?, ?, ?, ?, 'ACTIVE')
                """, USER_ID, "knowledge_it_user", "not-a-login-secret", "Knowledge IT");
        jdbcTemplate.update("""
                INSERT INTO ai_knowledge_source
                    (id, source_code, product_id, source_type, title, description,
                     status, created_by, version)
                VALUES (?, ?, NULL, 'MANUAL', ?, ?, 'ENABLED', ?, 0)
                """, SOURCE_ID, "KNOWLEDGE-IT-SOURCE", "Test source", "Test source", USER_ID);
    }

    @Test
    void listIsDenyByDefaultAndRequiresKnowledgePermission() throws Exception {
        mockMvc.perform(get("/api/v1/admin/knowledge/sources"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/api/v1/admin/knowledge/sources").with(jwt()))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/v1/admin/knowledge/sources")
                        .with(jwt().authorities(new SimpleGrantedAuthority("knowledge:manage"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.items[0].id").value(Long.toString(SOURCE_ID)))
                .andExpect(jsonPath("$.data.items[0].status").value("ENABLED"));
    }

    @Test
    void invalidFilterIsRejectedBeforeQuery() throws Exception {
                mockMvc.perform(get("/api/v1/admin/knowledge/sources")
                        .param("status", "ACTIVE")
                        .with(jwt().authorities(new SimpleGrantedAuthority("knowledge:manage"))))
                .andExpect(status().isBadRequest());
    }
}
