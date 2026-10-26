package com.example.smartmall.rag.application;

import com.example.smartmall.rag.domain.*;
import java.util.*;
import org.springframework.stereotype.Service;

/** Consumes already revalidated candidate SKUs; no additional provider call or change to ranking. */
@Service
public class GuideCandidateAssessmentService {
    public GuideAssessmentSnapshot assess(GuideSlots slots,List<GuidePlanSnapshot.Product> products){
        Objects.requireNonNull(slots);Objects.requireNonNull(products);
        var constraints=new GuideAssessmentSnapshot.Constraints(slots.categoryId(),slots.budgetMin(),slots.budgetMax(),slots.specs().size(),slots.excludeBrands().size(),slots.onlyInStock());
        var comparisons=new ArrayList<GuideAssessmentSnapshot.PriceComparison>();
        for(int left=0;left<products.size();left++)for(int right=left+1;right<products.size();right++)comparisons.add(GuideAssessmentSnapshot.PriceComparison.between(products.get(left),products.get(right)));
        var result=new GuideAssessmentSnapshot("CURRENT_CATALOG_SAME_SKU","DISPLAYED_MATCHING_SKUS",constraints,slots.scenario(),
                products.stream().map(p->GuideAssessmentSnapshot.ScenarioMatch.evaluate(p,slots.scenario())).toList(),comparisons);
        result.validateAgainst(products);return result;
    }
    public String render(GuideAssessmentSnapshot assessment,List<GuidePlanSnapshot.Product> products){
        assessment.validateAgainst(products);var c=assessment.constraints();var text=new StringBuilder("展示商品的匹配SKU在本轮目录复核时已符合分类与预算条件");
        if(c.specificationCount()>0)text.append("、全部").append(c.specificationCount()).append("项已确认规格");
        if(c.excludedBrandCount()>0)text.append("、避开").append(c.excludedBrandCount()).append("个已排除品牌");
        if(c.onlyInStock())text.append("、当前有货条件");
        text.append("。\n场景依据：");
        var positions=new HashMap<String,Integer>();for(int n=0;n<products.size();n++)positions.put(products.get(n).product().id(),n+1);
        for(var match:assessment.scenarioMatches()){
            text.append("第").append(positions.get(match.productId())).append("项");
            if("AVAILABLE".equals(match.state()))text.append("资料明确写有适合当前场景的表述[").append(match.citationOrdinal()).append("]");
            else if("AMBIGUOUS_SOURCE_STATEMENT".equals(match.reason()))text.append("资料含否定或不确定表述，场景适配需核对");
            else text.append("缺少可直接支持当前场景的明确资料");
            text.append("；");
        }
        if(!assessment.priceComparisons().isEmpty()){
            text.append("\n价格比较仅限本次展示的匹配SKU：");
            for(var pair:assessment.priceComparisons()){
                text.append("第").append(positions.get(pair.leftProductId())).append("项与第").append(positions.get(pair.rightProductId())).append("项");
                if("EQUAL".equals(pair.relation()))text.append("同价");
                else text.append("相比").append("LESS".equals(pair.relation())?"低":"高").append(pair.difference().toPlainString()).append("元");
                text.append("；");
            }
        }
        return text.toString();
    }
}
