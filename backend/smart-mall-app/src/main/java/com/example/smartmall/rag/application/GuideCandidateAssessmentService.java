// RAG 应用服务所在的包；应用层在此组织业务流程与端口调用。
package com.example.smartmall.rag.application;

// 引入领域契约和快照类型，用于表达业务事实及其校验规则。
import com.example.smartmall.rag.domain.*;
// 引入此处使用的集合、函数或框架类型，支持受限数据转换与应用编排。
import java.util.*;
// 将业务服务注册到 Spring 容器。
import org.springframework.stereotype.Service;

/** Consumes already revalidated candidate SKUs; no additional provider call or change to ranking. */
// 由 Spring 管理此服务或组件，供其他应用流程注入使用。
@Service
// 基于本轮已复核的匹配 SKU 生成约束、场景证据与价格比较，不改变候选排序。
public class GuideCandidateAssessmentService {
    // 从本轮匹配 SKU 构建约束事实、场景证据和两两价格差，再验证快照与商品集合一致。
    public GuideAssessmentSnapshot assess(GuideSlots slots,List<GuidePlanSnapshot.Product> products){
        // 要求必需输入或依赖存在，避免在业务途中出现空指针。
        Objects.requireNonNull(slots);Objects.requireNonNull(products);
        // 构造已确认条件的数量与预算快照，固定当前处理阶段所需的字段。
        var constraints=new GuideAssessmentSnapshot.Constraints(slots.categoryId(),slots.budgetMin(),slots.budgetMax(),slots.specs().size(),slots.excludeBrands().size(),slots.onlyInStock());
        // 建立用于收集展示 SKU 的两两价格比较的列表，按后续处理顺序逐项加入。
        var comparisons=new ArrayList<GuideAssessmentSnapshot.PriceComparison>();
        // 对展示商品两两比较匹配 SKU 价格，每对只计算一次。
        for(int left=0;left<products.size();left++)for(int right=left+1;right<products.size();right++)comparisons.add(GuideAssessmentSnapshot.PriceComparison.between(products.get(left),products.get(right)));
        // 构造当前操作返回的结果，固定当前处理阶段所需的字段。
        var result=new GuideAssessmentSnapshot("CURRENT_CATALOG_SAME_SKU","DISPLAYED_MATCHING_SKUS",constraints,slots.scenario(),
                products.stream().map(p->GuideAssessmentSnapshot.ScenarioMatch.evaluate(p,slots.scenario())).toList(),comparisons);
        // 验证评估或历史快照与当前展示商品集合保持一致。
        result.validateAgainst(products);return result;
    }
    // 把已验证的匹配事实转成可读文本，仅描述当前展示 SKU 的约束与资料依据。
    public String render(GuideAssessmentSnapshot assessment,List<GuidePlanSnapshot.Product> products){
        // 验证评估或历史快照与当前展示商品集合保持一致。
        assessment.validateAgainst(products);var c=assessment.constraints();var text=new StringBuilder("展示商品的匹配SKU在本轮目录复核时已符合分类与预算条件");
        // 追加来自已验证 SKU 或证据的事实说明。
        if(c.specificationCount()>0)text.append("、全部").append(c.specificationCount()).append("项已确认规格");
        // 追加来自已验证 SKU 或证据的事实说明。
        if(c.excludedBrandCount()>0)text.append("、避开").append(c.excludedBrandCount()).append("个已排除品牌");
        // 追加来自已验证 SKU 或证据的事实说明。
        if(c.onlyInStock())text.append("、当前有货条件");
        // 追加来自已验证 SKU 或证据的事实说明。
        text.append("。\n场景依据：");
        // 构造商品 ID 到展示序号的映射，固定当前处理阶段所需的字段。
        var positions=new HashMap<String,Integer>();for(int n=0;n<products.size();n++)positions.put(products.get(n).product().id(),n+1);
        // 逐个商品呈现场景原文证据，区分明确支持、歧义和缺少依据。
        for(var match:assessment.scenarioMatches()){
            // 追加来自已验证 SKU 或证据的事实说明。
            text.append("第").append(positions.get(match.productId())).append("项");
            // 追加来自已验证 SKU 或证据的事实说明。
            if("AVAILABLE".equals(match.state()))text.append("资料明确写有适合当前场景的表述[").append(match.citationOrdinal()).append("]");
            // 追加来自已验证 SKU 或证据的事实说明。
            else if("AMBIGUOUS_SOURCE_STATEMENT".equals(match.reason()))text.append("资料含否定或不确定表述，场景适配需核对");
            // 追加来自已验证 SKU 或证据的事实说明。
            else text.append("缺少可直接支持当前场景的明确资料");
            // 追加来自已验证 SKU 或证据的事实说明。
            text.append("；");
        }
        // 仅存在两张以上可比较的展示商品时追加当前匹配 SKU 的价格比较。
        if(!assessment.priceComparisons().isEmpty()){
            // 追加来自已验证 SKU 或证据的事实说明。
            text.append("\n价格比较仅限本次展示的匹配SKU：");
            // 逐对展示当前匹配 SKU 的同价关系或精确价格差。
            for(var pair:assessment.priceComparisons()){
                // 追加来自已验证 SKU 或证据的事实说明。
                text.append("第").append(positions.get(pair.leftProductId())).append("项与第").append(positions.get(pair.rightProductId())).append("项");
                // 追加来自已验证 SKU 或证据的事实说明。
                if("EQUAL".equals(pair.relation()))text.append("同价");
                // 追加来自已验证 SKU 或证据的事实说明。
                else text.append("相比").append("LESS".equals(pair.relation())?"低":"高").append(pair.difference().toPlainString()).append("元");
                // 追加来自已验证 SKU 或证据的事实说明。
                text.append("；");
            }
        }
        // 返回仅根据已校验事实构建的商品比较说明。
        return text.toString();
    }
}
