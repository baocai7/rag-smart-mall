// 将本组单元测试放入 RAG 包，便于访问同包测试夹具与业务类型。
package com.example.smartmall.rag;

// 引入 AssertJ 流式断言，比较业务字段、异常与集合顺序。
import static org.assertj.core.api.Assertions.*;
// 引入 Mockito 的 *，用于模拟依赖行为或核对调用边界。
import static org.mockito.Mockito.*;
// 引入目录领域类型 *，构造商品约束或模拟目录验证。
import com.example.smartmall.catalog.application.*;
// 引入被测 RAG 协作者或数据模型 *。
import com.example.smartmall.rag.application.*;
// 引入本测试使用的 RAG 领域快照、证据和导购数据结构。
import com.example.smartmall.rag.domain.*;
// 引入 *，供当前测试构造依赖、输入或读取结果。
import com.example.smartmall.search.application.*;
// 引入共享类型 *，核验身份、业务错误或模型预算。
import com.example.smartmall.shared.error.*;
// 引入 BigDecimal，供当前测试构造依赖、输入或读取结果。
import java.math.BigDecimal;
// 引入集合、UUID 与可选值工具，构造测试数据和缺失状态。
import java.util.*;
// 引入 JUnit 的 *，用于声明测试生命周期或参数化场景。
import org.junit.jupiter.api.*;
// 引入 Mockito 的 ArgumentCaptor，用于模拟依赖行为或核对调用边界。
import org.mockito.ArgumentCaptor;

// 已确认偏好驱动候选检索、追问主题及最终轮回退的测试。
class GuideTurnPlanningServiceTests {
    // 模拟导购候选查询服务，按确认条件返回当前有效的有序窗口，隔离外部调用。
    final GuideCandidateService candidates=mock(GuideCandidateService.class);
    // 模拟目录证明服务，检查分类、规格与品牌仍与当前目录一致，隔离外部调用。
    final GuideCatalogConfirmationService catalog=mock(GuideCatalogConfirmationService.class);
    // 创建导购轮次规划器，根据窗口与缺失偏好决定推荐或追问，注入当前测试的模拟协作者。
    final GuideTurnPlanningService service=new GuideTurnPlanningService(candidates,catalog,new GuideStateProperties(null,null));
    // 准备目录已经确认的分类、预算、规格和库存条件。
    final GuideSlots slots=new GuideSlots("7",BigDecimal.TEN,new BigDecimal("120"),"commute",Map.of("color","black"),List.of("Excluded"),true);
    // 按传入槽位与轮次构造已初始化导购状态，并生成独立修订号。 参数：slots 表示当前已经确认的偏好条件；round 表示消息元数据记录的导购轮次。
    GuideStateSnapshot state(GuideSlots slots,int round){return new GuideStateSnapshot(UUID.randomUUID().toString(),round,slots,true);}
    // 准备当前目录校验通过的指纹，确保候选计划使用有效已确认条件。
    @BeforeEach void visible(){when(catalog.fingerprint(any(),anyMap(),anyList())).thenReturn(Optional.of("synthetic"));}
    // 创建带匹配 SKU 与精确金额的合成商品卡片，编号由参数指定。 参数：n 表示合成商品编号或当前引用上限。
    GuideProductCard card(int n){return new GuideProductCard(new PublicProductCard(""+n,"Synthetic","Allowed","","7","Synthetic","",""+(n+100)),BigDecimal.TEN);}
    // 按给定数量构造有序候选窗口，并记录是否达到百条窗口上限。 参数：count 表示当前模拟候选窗口的数量。
    void count(int count){when(candidates.find(any(GuideCandidateRequest.class))).thenReturn(new GuideCandidateService.Result(
            java.util.stream.IntStream.rangeClosed(1,count).mapToObj(this::card).toList(),count,false,count==100,"CANDIDATES"));}
    // 验证缺少分类时先追问分类和预算，不提前访问目录或候选检索。
    @Test void missingCategoryAsksWithoutCallingCatalogOrCandidateDependencies(){
        // 保存 plan：根据已确认偏好、候选窗口和当前轮次决定推荐或追问，供后续比较真实结果。 检查导购分支决策应等于 "CLARIFY"。
        var plan=service.plan("推荐",state(GuideSlots.empty(),1));assertThat(plan.outcome()).isEqualTo("CLARIFY");
        // 检查本轮允许追问的主题应包含 GuideQuestionTopic.CATEGORY,GuideQuestionTopic.BUDGET。
        assertThat(plan.allowedTopics()).contains(GuideQuestionTopic.CATEGORY,GuideQuestionTopic.BUDGET);
        // 检查是否真实执行过候选查询应为假。 确认导购候选查询服务未发生额外交互，证明此路径没有继续下游处理。 确认不会验证当前分类、规格与品牌并生成目录一致性指纹；该分支必须在此副作用前停止。
        assertThat(plan.queryPerformed()).isFalse();verifyNoInteractions(candidates);verify(catalog,never()).fingerprint(any(),any(),any());
    }
    // 验证所有硬条件完整传入候选检索，展示前三个时保持向量检索顺序。
    @Test void allHardConstraintsAreForwardedAndTopThreePreserveVectorOrder(){
        // 调用本类夹具准备方法，设置当前场景的身份、目录、候选或供应商输出。 保存 plan：根据已确认偏好、候选窗口和当前轮次决定推荐或追问，供后续比较真实结果。 检查导购分支决策应等于 "CANDIDATES"。
        count(4);var plan=service.plan("推荐耳机",state(slots,2));assertThat(plan.outcome()).isEqualTo("CANDIDATES");
        // 检查保持业务顺序的商品卡片应逐项且按顺序等于 "1","2","3"。 检查当前窗口内候选计数应等于 4。
        assertThat(plan.products()).extracting(c->c.product().id()).containsExactly("1","2","3");assertThat(plan.candidateCount()).isEqualTo(4);
        // 捕获完整目录条件或候选查询请求的参数容器。 核对确实按完整已确认条件获取当前有效候选窗口，使用断言中给定的所有者、状态和业务参数。
        var input=ArgumentCaptor.forClass(GuideCandidateRequest.class);verify(candidates).find(input.capture());
        // 检查捕获到的实际业务参数应等于 显式构造的 GuideCandidateRequest 业务基准。
        assertThat(input.getValue()).isEqualTo(new GuideCandidateRequest("推荐耳机","7",BigDecimal.TEN,new BigDecimal("120"),"commute",Map.of("color","black"),List.of("Excluded"),true));
    }
    // 验证当前候选窗口大小与尚未确认的偏好共同决定追问主题。
    @Test void currentWindowAndMissingPreferencesDetermineQuestions(){
        // 调用本类夹具准备方法，设置当前场景的身份、目录、候选或供应商输出。 准备已确认分类但缺少预算和场景的偏好。
        count(2);var missing=new GuideSlots("7",null,null,null,Map.of(),List.of(),false);
        // 保存 plan：根据已确认偏好、候选窗口和当前轮次决定推荐或追问，供后续比较真实结果。 检查本轮允许追问的主题应逐项且按顺序等于 GuideQuestionTopic.BUDGET,GuideQuestionTopic.SCENARIO。
        var plan=service.plan("推荐",state(missing,2));assertThat(plan.allowedTopics()).containsExactly(GuideQuestionTopic.BUDGET,GuideQuestionTopic.SCENARIO);
        // 调用本类夹具准备方法，设置当前场景的身份、目录、候选或供应商输出。 检查固定的业务原因码应等于 "NEEDS_NARROWING"。
        count(21);assertThat(service.plan("推荐",state(slots,2)).reason()).isEqualTo("NEEDS_NARROWING");
        // 调用本类夹具准备方法，设置当前场景的身份、目录、候选或供应商输出。 保存 empty：根据已确认偏好、候选窗口和当前轮次决定推荐或追问，供后续比较真实结果。 检查本轮允许追问的主题应逐项且按顺序等于 GuideQuestionTopic.CONSTRAINTS。
        count(0);var empty=service.plan("推荐",state(slots,2));assertThat(empty.allowedTopics()).containsExactly(GuideQuestionTopic.CONSTRAINTS);
        // 检查固定的业务原因码应等于 "NO_CANDIDATES_IN_WINDOW"。
        assertThat(empty.reason()).isEqualTo("NO_CANDIDATES_IN_WINDOW");
    }
    // 验证最后一轮停止追问，候选充分时仍可推荐，否则进入普通搜索回退。
    @Test void finalRoundNeverAsksAgainButCanStillReturnSufficientCandidates(){
        // 调用本类夹具准备方法，设置当前场景的身份、目录、候选或供应商输出。 准备达到服务端轮次上限时生成的计划。 检查导购分支决策应等于 "SEARCH_FALLBACK"。 检查本轮允许追问的主题应为空集合。
        count(21);var finalRound=service.plan("推荐",state(slots,5));assertThat(finalRound.outcome()).isEqualTo("SEARCH_FALLBACK");assertThat(finalRound.allowedTopics()).isEmpty();
        // 调用本类夹具准备方法，设置当前场景的身份、目录、候选或供应商输出。 检查导购分支决策应等于 "CANDIDATES"。
        count(2);assertThat(service.plan("推荐",state(slots,5)).outcome()).isEqualTo("CANDIDATES");
    }
    // 验证目录校验失败或依赖故障分别报冲突或不可用，不能返回空候选成功。
    @Test void invalidCurrentCatalogAndDependenciesAreNotEmptySuccess(){
        // 设置验证当前分类、规格与品牌并生成目录一致性指纹时返回空值，模拟身份、会话或活动提示词缺失。
        when(catalog.fingerprint(any(),anyMap(),anyList())).thenReturn(Optional.empty());
        // 验证根据已确认偏好、候选窗口和当前轮次决定推荐或追问必须抛出异常，且等于 ErrorCode.STATE_CONFLICT。
        assertThatThrownBy(()->service.plan("推荐",state(slots,1))).isInstanceOfSatisfying(ApiException.class,e->assertThat(e.errorCode()).isEqualTo(ErrorCode.STATE_CONFLICT));
        // 确认导购候选查询服务未发生额外交互，证明此路径没有继续下游处理。 使验证当前分类、规格与品牌并生成目录一致性指纹抛出本场景指定异常，观察错误传播与后续调用边界。
        verifyNoInteractions(candidates);when(catalog.fingerprint(any(),anyMap(),anyList())).thenThrow(new IllegalStateException("private endpoint"));
        // 验证根据已确认偏好、候选窗口和当前轮次决定推荐或追问必须抛出异常，且错误文本固定为 "Guide catalog is temporarily unavailable."。
        assertThatThrownBy(()->service.plan("推荐",state(slots,1))).hasMessage("Guide catalog is temporarily unavailable.");
    }
    // 验证查询过长时明确不执行检索，不能截断输入或放宽条件。
    @Test void longQueryDoesNotSilentlyTruncateOrRelaxConstraints(){
        // 保存 plan：根据已确认偏好、候选窗口和当前轮次决定推荐或追问，供后续比较真实结果。 检查固定的业务原因码应等于 "UNSUPPORTED_QUERY_LENGTH"。
        var plan=service.plan("x".repeat(201),state(slots,1));assertThat(plan.reason()).isEqualTo("UNSUPPORTED_QUERY_LENGTH");
        // 检查是否真实执行过候选查询应为假。 确认导购候选查询服务未发生额外交互，证明此路径没有继续下游处理。
        assertThat(plan.queryPerformed()).isFalse();verifyNoInteractions(candidates);
    }
}
