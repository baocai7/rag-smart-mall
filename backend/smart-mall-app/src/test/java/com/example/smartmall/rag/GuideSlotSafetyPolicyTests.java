// 将本组单元测试放入 RAG 包，便于访问同包测试夹具与业务类型。
package com.example.smartmall.rag;

// 引入 AssertJ 流式断言，比较业务字段、异常与集合顺序。
import static org.assertj.core.api.Assertions.*;
// 引入被测 RAG 协作者或数据模型 GuideSlotSafetyPolicy。
import com.example.smartmall.rag.application.GuideSlotSafetyPolicy;
// 引入被测 RAG 协作者或数据模型 GuideSlotProposal。
import com.example.smartmall.rag.domain.GuideSlotProposal;
// 引入集合或工具类型 List，构造有界测试输入与结果。
import java.util.List;
// 引入 JUnit 的 Test，用于声明测试生命周期或参数化场景。
import org.junit.jupiter.api.Test;

// 导购槽位中的否定、转折、排除和预算方向歧义测试。
class GuideSlotSafetyPolicyTests {
    // 创建槽位语义安全策略，识别否定、转折与预算方向歧义，注入当前测试的模拟协作者。
    final GuideSlotSafetyPolicy policy = new GuideSlotSafetyPolicy();
    // 记录 empty 对应的实际业务结果，供后续检查状态、内容与副作用。
    final GuideSlotProposal empty = new GuideSlotProposal(null, null, null, List.of(), List.of());
    // 构造品牌 A 排除提案，并由 quote 指定其在用户消息中的依据。 参数：quote 表示必须能核对到原文的摘录文本。
    GuideSlotProposal excluded(String quote) { return new GuideSlotProposal(null, null, null, List.of(), List.of(new GuideSlotProposal.Term("品牌A", quote))); }
    // 验证明确且范围窄的品牌排除语句可进入后续人工确认。
    @Test void allowsNarrowExplicitExclusionForLaterConfirmation() {
        // 检查判断槽位表达是否需要人工澄清而不能直接应用后的结果应为假。
        assertThat(policy.requiresClarification("耳机，颜色黑色，不要品牌A", excluded("不要品牌A"))).isFalse();
        // 检查判断槽位表达是否需要人工澄清而不能直接应用后的结果应为假。
        assertThat(policy.requiresClarification("耳机，排除 品牌A", excluded("排除 品牌A"))).isFalse();
    }
    // 验证否定、转折、二选一及含方向预算语句不能未经澄清直接赋值。
    @Test void blocksNegationContrastAlternativesAndBudgetDirectionMarkers() {
        // 对列表中的每个样例重复本用例校验：否定、转折、二选一及含方向预算语句不能未经澄清直接赋值。
        for (var message : List.of("不要耳机", "颜色不是黑色", "并非不要品牌A", "耳机但改成音箱", "耳机或者音箱", "预算不到120元", "预算至少120元", "预算120元以上", "not black", "black or white", "under 120元")) {
            // 检查判断槽位表达是否需要人工澄清而不能直接应用后的结果应为真。
            assertThat(policy.requiresClarification(message, empty)).as(message).isTrue();
        }
        // 检查判断槽位表达是否需要人工澄清而不能直接应用后的结果应为真。
        assertThat(policy.requiresClarification("并非不要品牌A", excluded("不要品牌A"))).isTrue();
    }
    // 验证增量模式只放行清晰的字段赋值，仍阻止否定、转折和撤销语义。
    @Test void incrementalAssignmentsAllowOnlyExplicitFieldFormsAndRetainOtherBlockers(){
        // 准备明确要求颜色更新且带原文依据的规格提案。
        var spec=new GuideSlotProposal(null,null,null,List.of(new GuideSlotProposal.Spec("颜色","蓝色","颜色改为蓝色")),List.of());
        // 检查判断增量赋值是否含否定、歧义或预算方向不一致后的结果应为假。 检查判断槽位表达是否需要人工澄清而不能直接应用后的结果应为真。
        assertThat(policy.requiresIncrementalClarification("颜色改为蓝色",spec)).isFalse();assertThat(policy.requiresClarification("颜色改为蓝色",spec)).isTrue();
        // 检查判断增量赋值是否含否定、歧义或预算方向不一致后的结果应为真。
        for(String message:List.of("不要颜色改为蓝色","颜色改为蓝色但还是黑色","取消颜色改为蓝色"))assertThat(policy.requiresIncrementalClarification(message,spec)).isTrue();
    }
    // 验证模型不能把用户指定的预算上限误写为下限。
    @Test void incrementalBudgetDirectionCannotBeReversedByModel(){
        // 准备正确把“预算上限”提取为 max 的预算提案。
        var max=new GuideSlotProposal(null,new GuideSlotProposal.Budget(null,new java.math.BigDecimal("200"),"预算上限改为200元"),null,List.of(),List.of());
        // 检查判断增量赋值是否含否定、歧义或预算方向不一致后的结果应为假。
        assertThat(policy.requiresIncrementalClarification("预算上限改为200元",max)).isFalse();
        // 准备故意把上限原文错映射到 min 的提案。
        var reversed=new GuideSlotProposal(null,new GuideSlotProposal.Budget(new java.math.BigDecimal("200"),null,"预算上限改为200元"),null,List.of(),List.of());
        // 检查判断增量赋值是否含否定、歧义或预算方向不一致后的结果应为真。
        assertThat(policy.requiresIncrementalClarification("预算上限改为200元",reversed)).isTrue();
    }
    // 验证只提到品牌或引用范围过大的原文不能证明用户要排除该品牌。
    @Test void brandMentionOrBroadQuoteDoesNotEstablishExclusion() {
        // 检查判断槽位表达是否需要人工澄清而不能直接应用后的结果应为真。
        assertThat(policy.requiresClarification("喜欢品牌A", excluded("品牌A"))).isTrue();
        // 检查判断槽位表达是否需要人工澄清而不能直接应用后的结果应为真。
        assertThat(policy.requiresClarification("不要品牌A但也不要黑色", excluded("不要品牌A但也不要黑色"))).isTrue();
    }
}
