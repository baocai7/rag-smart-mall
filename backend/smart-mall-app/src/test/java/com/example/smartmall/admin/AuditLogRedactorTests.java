// 声明审计内容脱敏所在的 Java 包，限定该类型在模块中的分层位置。
package com.example.smartmall.admin;

// 引入 assertThat：提供可读的结果与异常断言。
import static org.assertj.core.api.Assertions.assertThat;

// 引入 AuditLogRedactor：管理配置与审计模块提供的类型或工具。
import com.example.smartmall.admin.infrastructure.AuditLogRedactor;
// 引入 JsonNode：解析、校验或序列化 JSON 数据。
import com.fasterxml.jackson.databind.JsonNode;
// 引入 ObjectMapper：解析、校验或序列化 JSON 数据。
import com.fasterxml.jackson.databind.ObjectMapper;
// 引入 Test：声明测试用例、测试生命周期或测试实例约束。
import org.junit.jupiter.api.Test;

// 覆盖审计内容脱敏的正常、异常和权限边界；各场景使用下方夹具与断言验证实际结果。
class AuditLogRedactorTests {
    // 取得Object对象，保存为JSON 编解码器供后续使用。
    private final ObjectMapper mapper = new ObjectMapper();
    // 取得审计内容脱敏对象，保存为审计 JSON 脱敏组件供后续使用。
    private final AuditLogRedactor redactor = new AuditLogRedactor(mapper);

    // 将下方场景注册为自动化测试。
    @Test
    // 验证对外返回的敏感字段被脱敏，非敏感业务字段按约定保留。
    void recursivelyRedactsSensitiveKeysInObjectsAndArrays() throws Exception {
        // 查询当前业务数据。
        String result = redactor.redact("""
                {"status":"ACTIVE","nested":[{"access_token":"secret-token",
                "emailAddress":"person@example.test","identity_card":"id-value",
                "receiverName":"Jane Doe","safeCount":3}]}
                """);

        // 取得读取tree的结果，保存为配置 JSON 文本供后续使用。
        JsonNode json = mapper.readTree(result);
        // 断言实际值等于预期 "ACTIVE"，核对当前场景的业务结果。
        assertThat(json.path("status").asText()).isEqualTo("ACTIVE");
        // 取得配置 JSON 文本经 path 处理得到的业务值，保存为nested供后续使用。
        JsonNode nested = json.path("nested").get(0);
        // 断言实际值等于预期 "[REDACTED]"，核对当前场景的业务结果。
        assertThat(nested.path("access_token").asText()).isEqualTo("[REDACTED]");
        // 断言实际值等于预期 "[REDACTED]"，核对当前场景的业务结果。
        assertThat(nested.path("emailAddress").asText()).isEqualTo("[REDACTED]");
        // 断言实际值等于预期 "[REDACTED]"，核对当前场景的业务结果。
        assertThat(nested.path("identity_card").asText()).isEqualTo("[REDACTED]");
        // 断言实际值等于预期 "[REDACTED]"，核对当前场景的业务结果。
        assertThat(nested.path("receiverName").asText()).isEqualTo("[REDACTED]");
        // 断言实际值等于预期 3，核对当前场景的业务结果。
        assertThat(nested.path("safeCount").asInt()).isEqualTo(3);
    }

    // 将下方场景注册为自动化测试。
    @Test
    // 验证无效格式、类型、范围或数据投影在使用前被拒绝。
    void malformedAuditJsonFailsClosed() {
        // 断言实际值等于预期 "{\"redacted\":true}"，核对当前场景的业务结果。
        assertThat(redactor.redact("{not-json")).isEqualTo("{\"redacted\":true}");
        // 断言可选字段保持为空，未泄露或生成不应出现的数据。
        assertThat(redactor.redact(null)).isNull();
    }
}
