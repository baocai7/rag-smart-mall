package com.example.smartmall;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.smartmall.bootstrap.config.FeatureProperties;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class SmartMallApplicationTests {

    @Autowired
    private ApplicationContext applicationContext;

    @Autowired
    private MockMvc mockMvc;

    @Test
    void contextLoads() {
        assertThat(applicationContext).isNotNull();
        FeatureProperties features = applicationContext.getBean(FeatureProperties.class);
        assertThat(features.exchangeEnabled()).isFalse();
        assertThat(features.mcpEnabled()).isFalse();
        assertThat(features.p2Enabled()).isFalse();
    }

    @Test
    void shallowHealthIsPublicAndTraced() throws Exception {
        mockMvc.perform(get("/actuator/health"))
                .andExpect(status().isOk())
                .andExpect(header().string("X-Trace-Id", org.hamcrest.Matchers.matchesPattern(
                        "[0-9A-HJKMNP-TV-Z]{26}")))
                .andExpect(jsonPath("$.status").value("UP"));
    }

    @Test
    void unknownApplicationRouteIsDeniedByDefault() throws Exception {
        mockMvc.perform(get("/api/framework-placeholder"))
                .andExpect(status().isUnauthorized())
                .andExpect(header().exists("X-Trace-Id"))
                .andExpect(jsonPath("$.code").value("ERR-004"))
                .andExpect(jsonPath("$.traceId").isNotEmpty());
    }

    @Test
    void authenticatedButUnpermittedRouteReturnsAccessDeniedEnvelope() throws Exception {
        mockMvc.perform(get("/api/framework-placeholder").with(user("framework-user")))
                .andExpect(status().isForbidden())
                .andExpect(header().exists("X-Trace-Id"))
                .andExpect(jsonPath("$.code").value("ERR-003"))
                .andExpect(jsonPath("$.traceId").isNotEmpty());
    }
}
