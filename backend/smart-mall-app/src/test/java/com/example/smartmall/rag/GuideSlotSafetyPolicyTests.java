package com.example.smartmall.rag;

import static org.assertj.core.api.Assertions.*;
import com.example.smartmall.rag.application.GuideSlotSafetyPolicy;
import com.example.smartmall.rag.domain.GuideSlotProposal;
import java.util.List;
import org.junit.jupiter.api.Test;

class GuideSlotSafetyPolicyTests {
    final GuideSlotSafetyPolicy policy = new GuideSlotSafetyPolicy();
    final GuideSlotProposal empty = new GuideSlotProposal(null, null, null, List.of(), List.of());
    GuideSlotProposal excluded(String quote) { return new GuideSlotProposal(null, null, null, List.of(), List.of(new GuideSlotProposal.Term("品牌A", quote))); }
    @Test void allowsNarrowExplicitExclusionForLaterConfirmation() {
        assertThat(policy.requiresClarification("耳机，颜色黑色，不要品牌A", excluded("不要品牌A"))).isFalse();
        assertThat(policy.requiresClarification("耳机，排除 品牌A", excluded("排除 品牌A"))).isFalse();
    }
    @Test void blocksNegationContrastAlternativesAndBudgetDirectionMarkers() {
        for (var message : List.of("不要耳机", "颜色不是黑色", "并非不要品牌A", "耳机但改成音箱", "耳机或者音箱", "预算不到120元", "预算至少120元", "预算120元以上", "not black", "black or white", "under 120元")) {
            assertThat(policy.requiresClarification(message, empty)).as(message).isTrue();
        }
        assertThat(policy.requiresClarification("并非不要品牌A", excluded("不要品牌A"))).isTrue();
    }
    @Test void incrementalAssignmentsAllowOnlyExplicitFieldFormsAndRetainOtherBlockers(){
        var spec=new GuideSlotProposal(null,null,null,List.of(new GuideSlotProposal.Spec("颜色","蓝色","颜色改为蓝色")),List.of());
        assertThat(policy.requiresIncrementalClarification("颜色改为蓝色",spec)).isFalse();assertThat(policy.requiresClarification("颜色改为蓝色",spec)).isTrue();
        for(String message:List.of("不要颜色改为蓝色","颜色改为蓝色但还是黑色","取消颜色改为蓝色"))assertThat(policy.requiresIncrementalClarification(message,spec)).isTrue();
    }
    @Test void incrementalBudgetDirectionCannotBeReversedByModel(){
        var max=new GuideSlotProposal(null,new GuideSlotProposal.Budget(null,new java.math.BigDecimal("200"),"预算上限改为200元"),null,List.of(),List.of());
        assertThat(policy.requiresIncrementalClarification("预算上限改为200元",max)).isFalse();
        var reversed=new GuideSlotProposal(null,new GuideSlotProposal.Budget(new java.math.BigDecimal("200"),null,"预算上限改为200元"),null,List.of(),List.of());
        assertThat(policy.requiresIncrementalClarification("预算上限改为200元",reversed)).isTrue();
    }
    @Test void brandMentionOrBroadQuoteDoesNotEstablishExclusion() {
        assertThat(policy.requiresClarification("喜欢品牌A", excluded("品牌A"))).isTrue();
        assertThat(policy.requiresClarification("不要品牌A但也不要黑色", excluded("不要品牌A但也不要黑色"))).isTrue();
    }
}
