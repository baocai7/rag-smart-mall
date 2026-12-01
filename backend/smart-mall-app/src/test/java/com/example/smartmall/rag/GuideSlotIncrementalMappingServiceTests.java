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
// 引入 BigDecimal，供当前测试构造依赖、输入或读取结果。
import java.math.BigDecimal;
// 引入集合、UUID 与可选值工具，构造测试数据和缺失状态。
import java.util.*;
// 引入 JUnit 的 *，用于声明测试生命周期或参数化场景。
import org.junit.jupiter.api.*;

// 导购偏好增量合并、保留未提及条件及显式编辑分流测试。
class GuideSlotIncrementalMappingServiceTests {
    // 模拟模型槽位提取服务，要求活动提示词与原文依据，隔离外部调用。
    final GuideSlotExtractionService extraction=mock(GuideSlotExtractionService.class);
    // 模拟目录映射服务，把模型字面标签转换为确定的目录标识，隔离外部调用。
    final GuideCatalogMappingService catalog=mock(GuideCatalogMappingService.class);
    // 模拟目录证明服务，检查分类、规格与品牌仍与当前目录一致，隔离外部调用。
    final GuideCatalogConfirmationService confirmation=mock(GuideCatalogConfirmationService.class);
    // 创建增量槽位服务，仅覆盖明确更新并保留已有条件，注入当前测试的模拟协作者。
    final GuideSlotIncrementalMappingService service=new GuideSlotIncrementalMappingService(extraction,new GuideSlotSafetyPolicy(),catalog,confirmation,new GuideExplicitSlotEditService(catalog,confirmation));
    // 准备完整的已确认偏好，增量修改必须保留未提及字段。
    final GuideSlots base=new GuideSlots("7",new BigDecimal("80.00"),new BigDecimal("120.00"),"通勤",Map.of("color","黑色"),List.of("品牌A"),true);
    // 为已确认偏好的目录证明准备成功结果，增量用例可覆盖目录变更场景。
    @BeforeEach void current(){when(confirmation.fingerprint(any(),anyMap(),anyList())).thenReturn(Optional.of("proof"));}
    // 构造只含本次预算、规格和排除品牌变化的模型提案，不带未提及字段。 参数：specs 表示目录映射后确定的规格代码与值；brands 表示本次明确排除并已映射的品牌。
    GuideSlotProposal delta(GuideSlotProposal.Budget budget,List<GuideSlotProposal.Spec> specs,List<GuideSlotProposal.Term> brands){return new GuideSlotProposal(null,budget,null,specs,brands);}
    // 准备指定 message 的模型增量提取结果及目录映射，区分原文字面值与服务端规格代码。 参数：message 表示本次用户消息原文；delta 表示仅代表当前用户明确更新的槽位提案；specs 表示目录映射后确定的规格代码与值；brands 表示本次明确排除并已映射的品牌。
    void extracted(String message,GuideSlotProposal delta,Map<String,String> specs,List<String> brands){
        // 设置按活动提示词提取本次用户明确表达的槽位时返回 显式构造的 Result 业务基准。
        when(extraction.extract(message)).thenReturn(new GuideSlotExtractionService.Result("PROPOSED",null,delta,8L,1,"GUIDE_SLOT_PROPOSAL_V1"));
        // 设置结合已确认分类映射本次增量规格与排除品牌时返回 显式构造的 Result 业务基准。
        when(catalog.resolveIncrement(any(),any(),anyList(),anyList())).thenReturn(new GuideCatalogMappingService.Result("MAPPED",null,"7",specs,brands));
    }
    // 验证规格增量修改使用已确认分类映射，只覆盖明确提到的规格并保留其他条件。
    @Test void aQuotedSpecUpdateUsesConfirmedCategoryAndPreservesEveryUnmentionedCondition(){
        // 准备本次模型提取且带当前消息原文依据的局部槽位变化。 调用本类夹具准备方法，设置当前场景的身份、目录、候选或供应商输出。
        var delta=delta(null,List.of(new GuideSlotProposal.Spec("颜色","蓝色","颜色改为蓝色")),List.of());extracted("颜色改为蓝色",delta,Map.of("color","蓝色"),List.of());
        // 保存 r：从用户表达产生待确认偏好或明确回退结果，供后续比较真实结果。 检查导购分支决策应等于 "REVIEW_REQUIRED"。 检查是否仍需用户显式确认应为真。
        var r=service.propose("颜色改为蓝色",base);assertThat(r.outcome()).isEqualTo("REVIEW_REQUIRED");assertThat(r.requiresConfirmation()).isTrue();
        // 检查等待用户确认的槽位应等于 明确指定的完整偏好条件。
        assertThat(r.proposedSlots()).isEqualTo(new GuideSlots("7",base.budgetMin(),base.budgetMax(),"通勤",Map.of("color","蓝色"),List.of("品牌A"),true));
        // 核对确实结合已确认分类映射本次增量规格与排除品牌，使用断言中给定的所有者、状态和业务参数。
        verify(catalog).resolveIncrement("7",null,List.of(new GuideCatalogMappingService.Spec("颜色","蓝色")),List.of());
    }
    // 验证只修改预算一侧边界时另一侧边界及规格保持原值。
    @Test void oneBudgetBoundChangesWithoutClearingTheOther(){
        // 准备本次模型提取且带当前消息原文依据的局部槽位变化。 调用本类夹具准备方法，设置当前场景的身份、目录、候选或供应商输出。
        var delta=delta(new GuideSlotProposal.Budget(null,new BigDecimal("200"),"预算上限改为200元"),List.of(),List.of());extracted("预算上限改为200元",delta,Map.of(),List.of());
        // 保存 r：从用户表达产生待确认偏好或明确回退结果，供后续比较真实结果。 检查已确认预算下限应等于 base.budgetMin()。 检查已确认预算上限应按数值等于 "200"。 检查已确认规格约束应等于 base.specs()。
        var r=service.propose("预算上限改为200元",base).proposedSlots();assertThat(r.budgetMin()).isEqualTo(base.budgetMin());assertThat(r.budgetMax()).isEqualByComparingTo("200");assertThat(r.specs()).isEqualTo(base.specs());
    }
    // 验证排除品牌增量追加且保留已有顺序和库存要求。
    @Test void exclusionsAreAdditiveAndExistingOrderAndStockRequirementRemain(){
        // 准备本次模型提取且带当前消息原文依据的局部槽位变化。 调用本类夹具准备方法，设置当前场景的身份、目录、候选或供应商输出。
        var delta=delta(null,List.of(),List.of(new GuideSlotProposal.Term("品牌B","排除品牌B")));extracted("排除品牌B",delta,Map.of(),List.of("品牌B"));
        // 保存 r：从用户表达产生待确认偏好或明确回退结果，供后续比较真实结果。 检查已确认排除品牌应逐项且按顺序等于 "品牌A","品牌B"。 检查只看有货条件应为真。
        var r=service.propose("排除品牌B",base).proposedSlots();assertThat(r.excludeBrands()).containsExactly("品牌A","品牌B");assertThat(r.onlyInStock()).isTrue();
    }
    // 验证预算冲突或合并后集合超限时整体拒绝，不能删除旧条件凑出合法提案。
    @Test void conflictsAndBoundedUnionNeverClearExistingValuesToMakeAProposalFit(){
        // 准备本次模型提取且带当前消息原文依据的局部槽位变化。 调用本类夹具准备方法，设置当前场景的身份、目录、候选或供应商输出。
        var delta=delta(new GuideSlotProposal.Budget(null,new BigDecimal("40"),"预算上限40元"),List.of(),List.of());extracted("预算上限40元",delta,Map.of(),List.of());
        // 检查固定的业务原因码应等于 "MERGED_SLOTS_INVALID"。
        assertThat(service.propose("预算上限40元",base).reason()).isEqualTo("MERGED_SLOTS_INVALID");
        // 准备有序排除品牌集合，用来触发合并数量边界。 准备已经达到排除品牌数量上限的基准偏好。
        var brands=java.util.stream.IntStream.range(0,10).mapToObj(n->"Brand"+n).toList();var full=new GuideSlots("7",null,null,null,Map.of(),brands,false);
        // 切换到新的局部偏好提案，继续验证预算或品牌集合的另一条合并边界。 调用本类夹具准备方法，设置当前场景的身份、目录、候选或供应商输出。
        delta=delta(null,List.of(),List.of(new GuideSlotProposal.Term("品牌B","排除品牌B")));extracted("排除品牌B",delta,Map.of(),List.of("品牌B"));
        // 检查固定的业务原因码应等于 "MERGED_SLOTS_INVALID"。
        assertThat(service.propose("排除品牌B",full).reason()).isEqualTo("MERGED_SLOTS_INVALID");
    }
    // 验证金额仅小数位不同但数值相同时视为无变化，不签发新提案。
    @Test void identicalMoneyWithDifferentScaleDoesNotIssueAChange(){
        // 准备本次模型提取且带当前消息原文依据的局部槽位变化。 调用本类夹具准备方法，设置当前场景的身份、目录、候选或供应商输出。
        var delta=delta(new GuideSlotProposal.Budget(null,new BigDecimal("120"),"预算上限120元"),List.of(),List.of());extracted("预算上限120元",delta,Map.of(),List.of());
        // 保存 r：从用户表达产生待确认偏好或明确回退结果，供后续比较真实结果。 检查固定的业务原因码应等于 "NO_SLOT_CHANGES"。 检查等待用户确认的槽位应为空。
        var r=service.propose("预算上限120元",base);assertThat(r.reason()).isEqualTo("NO_SLOT_CHANGES");assertThat(r.proposedSlots()).isNull();
    }
    // 验证修改分类后重新校验继承规格，不允许静默丢弃旧规格以通过校验。
    @Test void changedCategoryMustValidateInheritedSpecsInsteadOfSilentlyDiscardingThem(){
        // 准备本次模型提取且带当前消息原文依据的局部槽位变化。 调用本类夹具准备方法，设置当前场景的身份、目录、候选或供应商输出。
        var delta=new GuideSlotProposal(new GuideSlotProposal.Term("平板","分类改为平板"),null,null,List.of(),List.of());extracted("分类改为平板",delta,Map.of(),List.of());
        // 设置结合已确认分类映射本次增量规格与排除品牌时返回 显式构造的 Result 业务基准。
        when(catalog.resolveIncrement(any(),any(),anyList(),anyList())).thenReturn(new GuideCatalogMappingService.Result("MAPPED",null,"9",Map.of(),List.of()));
        // 设置验证当前分类、规格与品牌并生成目录一致性指纹时返回空值，模拟身份、会话或活动提示词缺失。
        when(confirmation.fingerprint("9",base.specs(),base.excludeBrands())).thenReturn(Optional.empty());
        // 检查固定的业务原因码应等于 "MERGED_CATALOG_REVIEW_REQUIRED"。
        assertThat(service.propose("分类改为平板",base).reason()).isEqualTo("MERGED_CATALOG_REVIEW_REQUIRED");
    }
    // 验证增量修改中的否定、撤销和歧义转折仍需要语义复核。
    @Test void ambiguousRemovalAlternativesAndNegationAreStillBlocked(){
        // 准备本次模型提取且带当前消息原文依据的局部槽位变化。
        var delta=delta(null,List.of(new GuideSlotProposal.Spec("颜色","蓝色","颜色改为蓝色")),List.of());
        // 对列表中的每个样例重复本用例校验：增量修改中的否定、撤销和歧义转折仍需要语义复核。
        for(String m:List.of("颜色改为蓝色但不要黑色","不要颜色改为蓝色","取消颜色改为蓝色")){
            // 调用本类夹具准备方法，设置当前场景的身份、目录、候选或供应商输出。 检查固定的业务原因码应等于 "SEMANTIC_REVIEW_REQUIRED"。
            extracted(m,delta,Map.of("color","蓝色"),List.of());assertThat(service.propose(m,base).reason()).isEqualTo("SEMANTIC_REVIEW_REQUIRED");
        // 确认目录证明服务未发生额外交互，证明此路径没有继续下游处理。 确认不会结合已确认分类映射本次增量规格与排除品牌；该分支必须在此副作用前停止。
        }verifyNoInteractions(confirmation);verify(catalog,never()).resolveIncrement(any(),any(),any(),any());
    }
    // 验证提取失败或目录映射失败都不返回可确认的部分偏好。
    @Test void extractionAndCatalogFailuresCannotReturnAConfirmableOrPartialState(){
        // 设置按活动提示词提取本次用户明确表达的槽位时返回 显式构造的 Result 业务基准。
        when(extraction.extract("耳机")).thenReturn(new GuideSlotExtractionService.Result("SEARCH_FALLBACK","INVALID_OUTPUT",null,8L,1,"GUIDE_SLOT_PROPOSAL_V1"));
        // 检查固定的业务原因码应等于 "INVALID_OUTPUT"。 确认目录映射服务、目录证明服务未发生额外交互，证明此路径没有继续下游处理。
        assertThat(service.propose("耳机",base).reason()).isEqualTo("INVALID_OUTPUT");verifyNoInteractions(catalog,confirmation);
        // 准备本次模型提取且带当前消息原文依据的局部槽位变化。 调用本类夹具准备方法，设置当前场景的身份、目录、候选或供应商输出。
        var delta=delta(new GuideSlotProposal.Budget(null,new BigDecimal("200"),"预算上限200元"),List.of(),List.of());extracted("预算上限200元",delta,Map.of(),List.of());
        // 使结合已确认分类映射本次增量规格与排除品牌抛出本场景指定异常，观察错误传播与后续调用边界。
        when(catalog.resolveIncrement(any(),any(),anyList(),anyList())).thenThrow(new IllegalStateException("synthetic private dependency"));
        // 检查固定的业务原因码应等于 "CATALOG_UNAVAILABLE"。
        assertThat(service.propose("预算上限200元",base).reason()).isEqualTo("CATALOG_UNAVAILABLE");
    }
    // 验证明确清除命令通过本地解析执行，不调用模型或要求模型提示词版本。
    @Test void explicitEditingDoesNotInvokeModelOrRequireAPromptVersion(){
        // 保存 r：从用户表达产生待确认偏好或明确回退结果，供后续比较真实结果。
        var r=service.propose("取消预算上限，清空场景，不限库存",base);
        // 检查提案实际来源应等于 "EXPLICIT_SLOT_EDIT"。 检查活动提示词记录编号应为空。 检查是否仍需用户显式确认应为真。
        assertThat(r.proposalSource()).isEqualTo("EXPLICIT_SLOT_EDIT");assertThat(r.promptVersionId()).isNull();assertThat(r.requiresConfirmation()).isTrue();
        // 检查等待用户确认的槽位中的已确认预算上限应为空。 检查等待用户确认的槽位应为空。 检查等待用户确认的槽位中的只看有货条件应为假。 确认模型槽位提取服务未发生额外交互，证明此路径没有继续下游处理。
        assertThat(r.proposedSlots().budgetMax()).isNull();assertThat(r.proposedSlots().scenario()).isNull();assertThat(r.proposedSlots().onlyInStock()).isFalse();verifyNoInteractions(extraction);
    }
}
