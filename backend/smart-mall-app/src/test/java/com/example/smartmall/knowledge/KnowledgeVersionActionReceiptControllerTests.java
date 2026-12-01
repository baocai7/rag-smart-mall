// 知识管理模块：模块边界。
package com.example.smartmall.knowledge;

// 引入 *：AssertJ 结果与异常断言。
import static org.assertj.core.api.Assertions.*;
// 引入 *：Mockito 依赖模拟与交互验证。
import static org.mockito.Mockito.*;

// 引入 AdminKnowledgeVersionActionReceiptController：校验原始操作确认请求，返回历史提交回执和独立当前状态观测。
import com.example.smartmall.knowledge.api.AdminKnowledgeVersionActionReceiptController;
// 引入 KnowledgeVersionActionReceiptService：用原始明确确认的操作查询历史提交回执，在读取前后核验当前发布权限。
import com.example.smartmall.knowledge.application.KnowledgeVersionActionReceiptService;
// 引入 *：知识模块领域模型与持久化端口。
import com.example.smartmall.knowledge.domain.*;
// 引入 *：文件模块共享测试与业务类型。
import com.example.smartmall.shared.error.*;
// 引入 *：文件模块共享测试与业务类型。
import com.example.smartmall.shared.security.*;
// 引入 KnowledgeActionPayloads：KnowledgeActionPayloads 提供的类型或方法支持。
import com.example.smartmall.test.KnowledgeActionPayloads;
// 引入 ObjectMapper：严格 JSON 解析与请求字段校验。
import com.fasterxml.jackson.databind.ObjectMapper;
// 引入 LocalDateTime：UTC 时间、时长和租约截止时间计算。
import java.time.LocalDateTime;
// 引入 *：集合、可选值及数据校验。
import java.util.*;
// 引入 Test：JUnit 测试生命周期与场景标记。
import org.junit.jupiter.api.Test;
// 引入 ParameterizedTest：JUnit 测试生命周期与场景标记。
import org.junit.jupiter.params.ParameterizedTest;
// 引入 *：JUnit 测试生命周期与场景标记。
import org.junit.jupiter.params.provider.*;
// 引入 LinkedMultiValueMap：LinkedMultiValueMap 提供的类型或方法支持。
import org.springframework.util.LinkedMultiValueMap;

// 验证KnowledgeVersionActionReceiptController的正常路径、边界与失败保护。
class KnowledgeVersionActionReceiptControllerTests {
    // 创建 service 的模拟依赖，用于限定外部交互和故障。
    final KnowledgeVersionActionReceiptService service = mock(KnowledgeVersionActionReceiptService.class);
    // 创建 principals 的模拟依赖，用于限定外部交互和故障。
    final CurrentPrincipalProvider principals = mock(CurrentPrincipalProvider.class);
    // 建立 controller（controller）：AdminKnowledgeVersionActionReceiptController 数据。
    final AdminKnowledgeVersionActionReceiptController controller = new AdminKnowledgeVersionActionReceiptController(service, principals);
    // 建立 actor（当前操作身份）：CurrentPrincipal 数据。
    final CurrentPrincipal actor = new CurrentPrincipal(7, Set.of("PLATFORM_ADMIN"), Set.of("knowledge:manage"));
    // 严格 JSON 读取器，拒绝重复键及根节点之后的多余内容。
    static final ObjectMapper JSON = new ObjectMapper();

    // 使用多组输入重复验证同一业务约束。
    @ParameterizedTest @ValueSource(strings = {"publish", "rollback", "disable"})
    // 验证响应分别映射历史提交回执及后来观测到的当前状态。
    void mapsHistoricalReceiptSeparatelyFromCurrentObservation(String action) throws Exception {
        // 模拟 读取当前线程中的登录身份，可缺失时由调用方拒绝继续；本场景返回 Optional.of(actor)（当前操作身份）。
        when(principals.current()).thenReturn(Optional.of(actor));
        // 计算并保存 body（原始 JSON 请求体）：KnowledgeActionPayloads中的原始 JSON 请求体。
        var body = KnowledgeActionPayloads.body(2, action, 4);
        // 建立 consent（用户对目标、操作及源版本的明确确认）：KnowledgeVersionActionConsent 数据。
        var consent = new KnowledgeVersionActionConsent(2, 4, KnowledgeVersionActionConsent.Operation.valueOf(action.toUpperCase(Locale.ROOT)),
                // 打开私有对象输入流，调用者负责关闭。
                body.get("confirmation").toString(), action.equals("rollback") ? body.get("reason").toString() : null);
        // 计算并保存 status（业务状态）：action.equals("disable") ? "DISABLED" : "ACTIVE"（业务或审计操作）。
        String status = action.equals("disable") ? "DISABLED" : "ACTIVE";
        // 模拟 读取匹配原始确认内容的历史结果或探测私有对象当前事实。
        when(service.observe(actor, consent)).thenReturn(new KnowledgeVersionActionObservation("COMMITTED",
                // 提供当前测试或业务映射需要的具体数据样本：Receipt 数据。
                new KnowledgeVersionActionObservation.Receipt(99, LocalDateTime.of(2026, 10, 29, 1, 2),
                        // 提供当前测试或业务映射需要的具体数据样本：版本变更后的生效状态、知识源新乐观锁版本及被替换版本。
                        new KnowledgeVersionActionResult(2, 3, status, 5, null)), "DISABLED", 9));
        // 建立 response（response）：读取匹配原始确认内容的历史结果或探测私有对象当前事实。
        var response = controller.observe("2", action, new LinkedMultiValueMap<>(), JSON.writeValueAsString(body));
        // 检查response.getHeaders().getCacheControl()；要求精确等于 "no-store"。
        assertThat(response.getHeaders().getCacheControl()).isEqualTo("no-store");
        // 计算并保存 value（待校验值）：response.getBody().data()。
        var value = response.getBody().data();
        // 检查待校验值的历史提交与当前状态的观测结果；要求精确等于 "COMMITTED"。
        assertThat(value.observation()).isEqualTo("COMMITTED");
        // 检查待校验值中的可持久验证的历史提交回执；要求精确等于 业务状态。
        assertThat(value.receipt().result().status()).isEqualTo(status);
        // 检查待校验值中的可持久验证的历史提交回执；要求精确等于 5。
        assertThat(value.receipt().result().sourceVersion()).isEqualTo(5);
        // 检查待校验值中的可持久验证的历史提交回执；要求精确等于 "99"。
        assertThat(value.receipt().auditId()).isEqualTo("99");
        // 检查待校验值中的可持久验证的历史提交回执，下方断言限定预期状态或数据。
        assertThat(value.receipt().recordedAt().getOffset().getTotalSeconds()).isZero();
        // 检查待校验值的当前观测到的知识源版本；要求精确等于 9。
        assertThat(value.observedSourceVersion()).isEqualTo(9);
        // 确认发生预期调用：读取匹配原始确认内容的历史结果或探测私有对象当前事实。
        verify(service).observe(actor, consent);
    }
    // 使用多组输入重复验证同一业务约束。
    @ParameterizedTest @MethodSource("com.example.smartmall.knowledge.KnowledgeVersionActionControllerTests#invalidBodies")
    // 验证查询历史回执与执行原操作使用同样严格的明确确认校验。
    void sharesStrictOriginalActionValidation(String action, String body) {
        // 构造输入字段或业务规则校验失败的错误。
        invalid(() -> controller.observe("2", action, new LinkedMultiValueMap<>(), body));
        // 确认被保护的依赖没有额外调用，失败路径不得产生后续副作用。
        verifyNoInteractions(service);
    }
    // 使用多组输入重复验证同一业务约束。
    @ParameterizedTest @ValueSource(strings = {"0", "01", "+2", "-1", "9223372036854775808"})
    // 测试 invalidIdsCannotReadHistory：非法输入在触及后续业务副作用前被拒绝。
    void invalidIdsCannotReadHistory(String id) throws Exception {
        // 构造输入字段或业务规则校验失败的错误。
        invalid(() -> controller.observe(id, "publish", new LinkedMultiValueMap<>(), JSON.writeValueAsString(KnowledgeActionPayloads.body(2, "publish", 4))));
        // 确认被保护的依赖没有额外调用，失败路径不得产生后续副作用。
        verifyNoInteractions(service);
    }
    // 验证请求不能由客户端覆盖当前操作用户或服务端确定的范围。
    @Test void noCallerScopeOverride() throws Exception {
        // 建立 query（查询条件）：LinkedMultiValueMap 数据。
        var query = new LinkedMultiValueMap<String, String>();
        // 将当前数据追加到结果集合或按顺序排列的 SQL 绑定参数。
        query.add("actorId", "9");
        // 构造输入字段或业务规则校验失败的错误。
        invalid(() -> controller.observe("2", "publish", query, JSON.writeValueAsString(KnowledgeActionPayloads.body(2, "publish", 4))));
        // 确认被保护的依赖没有额外调用，失败路径不得产生后续副作用。
        verifyNoInteractions(service);
    }
    // 使用多组输入重复验证同一业务约束。
    @ParameterizedTest @ValueSource(strings = {"PUBLISH", "rebuild", "receipt"})
    // 验证操作名称只接受接口文档允许的值。
    void onlyDocumentedOperationNames(String operation) {
        // 构造输入字段或业务规则校验失败的错误。
        invalid(() -> controller.observe("2", operation, new LinkedMultiValueMap<>(), "{}"));
        // 确认被保护的依赖没有额外调用，失败路径不得产生后续副作用。
        verifyNoInteractions(service);
    }
    // 验证未登录请求不能读取操作历史回执。
    @Test void unauthenticatedRequestCannotObserve() throws Exception {
        // 执行应失败的业务动作，断言其异常类型和稳定错误分类。
        assertThatThrownBy(() -> controller.observe("2", "publish", new LinkedMultiValueMap<>(), JSON.writeValueAsString(KnowledgeActionPayloads.body(2, "publish", 4))))
                // 断言异常或对象类型为 本次业务参数的组合结果。
                .isInstanceOf(ApiException.class).satisfies(e -> assertThat(((ApiException)e).errorCode()).isEqualTo(ErrorCode.UNAUTHORIZED));
        // 确认被保护的依赖没有额外调用，失败路径不得产生后续副作用。
        verifyNoInteractions(service);
    }
    // 构造输入字段或业务规则校验失败的错误。
    void invalid(org.assertj.core.api.ThrowableAssert.ThrowingCallable work) {
        // 执行应失败的业务动作，断言其异常类型和稳定错误分类。
        assertThatThrownBy(work).isInstanceOf(ApiException.class).satisfies(e -> assertThat(((ApiException)e).errorCode()).isEqualTo(ErrorCode.VALIDATION_FAILED));
    }
}
