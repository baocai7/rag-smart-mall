// 将本组单元测试放入 RAG 包，便于访问同包测试夹具与业务类型。
package com.example.smartmall.rag;

// 引入 AssertJ 流式断言，比较业务字段、异常与集合顺序。
import static org.assertj.core.api.Assertions.*;
// 引入 Mockito 的 *，用于模拟依赖行为或核对调用边界。
import static org.mockito.Mockito.*;
// 引入 *，供当前测试构造依赖、输入或读取结果。
import static com.example.smartmall.test.GuideSlotProposalFixtures.*;
// 引入目录领域类型 GuideCatalogMappingService，构造商品约束或模拟目录验证。
import com.example.smartmall.catalog.application.GuideCatalogMappingService;
// 引入被测 RAG 协作者或数据模型 *。
import com.example.smartmall.rag.application.*;
// 引入共享类型 RateLimitException，核验身份、业务错误或模型预算。
import com.example.smartmall.shared.error.RateLimitException;
// 引入 JSON 类型 ObjectMapper，验证序列化和严格解析契约。
import com.fasterxml.jackson.databind.ObjectMapper;
// 引入集合或工具类型 List，构造有界测试输入与结果。
import java.util.List;
// 引入集合或工具类型 Map，构造有界测试输入与结果。
import java.util.Map;
// 引入 JUnit 的 Test，用于声明测试生命周期或参数化场景。
import org.junit.jupiter.api.Test;

// 模型字面标签映射为目录槽位并等待确认的测试。
class GuideSlotMappingServiceTests {
    // 模拟模型槽位提取服务，要求活动提示词与原文依据，隔离外部调用。
    final GuideSlotExtractionService extraction = mock(GuideSlotExtractionService.class);
    // 模拟目录映射服务，把模型字面标签转换为确定的目录标识，隔离外部调用。
    final GuideCatalogMappingService catalog = mock(GuideCatalogMappingService.class);
    // 创建槽位全量映射服务，输出待确认的服务端目录条件，注入当前测试的模拟协作者。
    final GuideSlotMappingService service = new GuideSlotMappingService(extraction, new GuideSlotSafetyPolicy(), catalog);
    // 用真实解析器构造带批准提示词版本的提案，使映射测试接收合法提取结果。
    GuideSlotExtractionService.Result proposed() { return new GuideSlotExtractionService.Result("PROPOSED", null,
            new GuideSlotProposalParser(new ObjectMapper()).parse(VALID, MESSAGE), 8L, 2, "GUIDE_SLOT_PROPOSAL_V1"); }
    // 验证成功映射只是待确认提案，并保留模型提示词版本以追溯来源。
    @Test void successfulMappingIsAlwaysConfirmationOnlyWithPromptIdentity() {
        // 设置按活动提示词提取本次用户明确表达的槽位时返回 proposed()。
        when(extraction.extract(MESSAGE)).thenReturn(proposed());
        // 准备模拟行为：把字面分类、规格与品牌映射为合法目录标识，不访问真实外部服务。
        when(catalog.resolve("耳机", List.of(new GuideCatalogMappingService.Spec("颜色", "黑色")), List.of("品牌A")))
                // 让前述模拟依赖返回 显式构造的 Result 业务基准，供被测流程继续检查。
                .thenReturn(new GuideCatalogMappingService.Result("MAPPED", null, "7", Map.of("color", "黑色"), List.of("品牌A")));
        // 保存 result：从用户表达产生待确认偏好或明确回退结果，供后续比较真实结果。
        var result = service.propose(MESSAGE);
        // 检查导购分支决策应等于 "REVIEW_REQUIRED"。 检查是否仍需用户显式确认应为真。
        assertThat(result.outcome()).isEqualTo("REVIEW_REQUIRED"); assertThat(result.requiresConfirmation()).isTrue();
        // 检查等待用户确认的槽位中的已确认商品分类编号应等于 "7"。 检查等待用户确认的槽位中的已确认预算上限应按数值等于 "120"。
        assertThat(result.proposedSlots().categoryId()).isEqualTo("7"); assertThat(result.proposedSlots().budgetMax()).isEqualByComparingTo("120");
        // 检查活动提示词记录编号应等于 8L。 检查活动提示词版本号应等于 2。
        assertThat(result.promptVersionId()).isEqualTo(8L); assertThat(result.promptVersion()).isEqualTo(2);
    }
    // 验证提取回退或否定歧义会阻止目录映射，不能自动替用户确认偏好。
    @Test void extractionFallbackAndNegationBlockCatalogCalls() {
        // 设置按活动提示词提取本次用户明确表达的槽位时返回 显式构造的 Result 业务基准。
        when(extraction.extract(MESSAGE)).thenReturn(new GuideSlotExtractionService.Result("SEARCH_FALLBACK", "INVALID_OUTPUT", null, 8L, 2, "GUIDE_SLOT_PROPOSAL_V1"));
        // 检查固定的业务原因码应等于 "INVALID_OUTPUT"。
        assertThat(service.propose(MESSAGE).reason()).isEqualTo("INVALID_OUTPUT");
        // 设置按活动提示词提取本次用户明确表达的槽位时返回 proposed()。
        when(extraction.extract("不要耳机")).thenReturn(proposed());
        // 检查固定的业务原因码应等于 "SEMANTIC_REVIEW_REQUIRED"。 确认目录映射服务未发生额外交互，证明此路径没有继续下游处理。
        assertThat(service.propose("不要耳机").reason()).isEqualTo("SEMANTIC_REVIEW_REQUIRED"); verifyNoInteractions(catalog);
    }
    // 验证目录拒绝和目录服务故障都不会产生部分槽位。
    @Test void catalogRejectionAndOutageNeverBecomePartialSlots() {
        // 设置按活动提示词提取本次用户明确表达的槽位时返回 proposed()。
        when(extraction.extract(MESSAGE)).thenReturn(proposed());
        // 设置把字面分类、规格与品牌映射为合法目录标识时返回 显式构造的 Result 业务基准。
        when(catalog.resolve(any(), anyList(), anyList())).thenReturn(new GuideCatalogMappingService.Result("REJECTED", "UNKNOWN_SPEC", null, Map.of(), List.of()));
        // 保存 rejected：从用户表达产生待确认偏好或明确回退结果，供后续比较真实结果。 检查固定的业务原因码应等于 "UNKNOWN_SPEC"。 检查等待用户确认的槽位应为空。
        var rejected = service.propose(MESSAGE); assertThat(rejected.reason()).isEqualTo("UNKNOWN_SPEC"); assertThat(rejected.proposedSlots()).isNull();
        // 使把字面分类、规格与品牌映射为合法目录标识抛出本场景指定异常，观察错误传播与后续调用边界。
        when(catalog.resolve(any(), anyList(), anyList())).thenThrow(new IllegalStateException("synthetic private failure"));
        // 检查固定的业务原因码应等于 "CATALOG_UNAVAILABLE"。
        assertThat(service.propose(MESSAGE).reason()).isEqualTo("CATALOG_UNAVAILABLE");
    }
    // 验证每日限流继续作为异常传播，不能降级成普通搜索回退结果。
    @Test void dailyLimitRemainsAnErrorRatherThanSearchFallback() {
        // 模拟依赖 failure 的返回与失败，隔离外部调用。 使按活动提示词提取本次用户明确表达的槽位抛出本场景指定异常，观察错误传播与后续调用边界。
        var failure = mock(RateLimitException.class); when(extraction.extract(MESSAGE)).thenThrow(failure);
        // 验证从用户表达产生待确认偏好或明确回退结果必须抛出异常，且与同一预期实例一致。 确认目录映射服务未发生额外交互，证明此路径没有继续下游处理。
        assertThatThrownBy(() -> service.propose(MESSAGE)).isSameAs(failure); verifyNoInteractions(catalog);
    }
}
