package com.example.smartmall.rag.domain;

// 引入 BigDecimal，提供时间、集合、数值或传输等基础类型。
import java.math.BigDecimal;
// 引入 RoundingMode，提供时间、集合、数值或传输等基础类型。
import java.math.RoundingMode;
// 引入 *，提供时间、集合、数值或传输等基础类型。
import java.util.*;

/** Bounded, reproducible reasons: current same-SKU constraints, attributed scenario statements and displayed prices. */
// 保存可复算的同 SKU 约束、场景来源陈述和展示价格比较；不保存模型自由评价。
// 字段 basis：评估所使用的事实基础代码。
// 字段 comparisonScope：比较仅涵盖本次展示的匹配 SKU。
// 字段 constraints：本轮评估使用的受控分类、预算与约束计数。
// 字段 scenario：用户明确给出的使用场景。
public record GuideAssessmentSnapshot(String basis,String comparisonScope,Constraints constraints,String scenario,
        // 逐商品的场景来源陈述判定；展示商品两两价格比较；历史场景证据策略版本。
        List<ScenarioMatch> scenarioMatches,List<PriceComparison> priceComparisons,String scenarioPolicy) {
    // 兼容未显式提供策略版本的调用，默认使用当前场景证据规则。
    public GuideAssessmentSnapshot(String basis,String comparisonScope,Constraints constraints,String scenario,List<ScenarioMatch> scenarioMatches,List<PriceComparison> priceComparisons){
        // 把当前场景策略版本写入快照，保证历史复核知道所用规则。
        this(basis,comparisonScope,constraints,scenario,scenarioMatches,priceComparisons,GuideScenarioEvidencePolicy.VERSION);
    }
    // 固定评估明细并校验来源基础、策略版本和数量边界。
    public GuideAssessmentSnapshot {
        // 旧记录没有策略标记时归为旧版本，避免误用新语义解释历史。
        if(scenarioPolicy==null)scenarioPolicy=GuideScenarioEvidencePolicy.LEGACY_VERSION;
        // 复制场景匹配与价格比较列表，固定当时评估事实。
        scenarioMatches=List.copyOf(scenarioMatches);priceComparisons=List.copyOf(priceComparisons);
        // 评估仅基于当前目录同 SKU、已展示 SKU 比较和支持的策略版本；最多三条商品明细。
        if(!"CURRENT_CATALOG_SAME_SKU".equals(basis) || !"DISPLAYED_MATCHING_SKUS".equals(comparisonScope) || constraints==null
                || !Set.of(GuideScenarioEvidencePolicy.LEGACY_VERSION,GuideScenarioEvidencePolicy.VERSION).contains(scenarioPolicy)
                || scenario==null || scenario.isBlank() || scenario.length()>200 || scenario.chars().anyMatch(Character::isISOControl)
                || scenarioMatches.isEmpty() || scenarioMatches.size()>3 || priceComparisons.size()>3)throw invalid();
    }
    // 评估约束只保存分类、预算、规格数、排除品牌数及库存开关等受限事实。
    // 字段 categoryId：受控商品分类 ID。
    // 字段 budgetMin：用户预算下限。
    // 字段 budgetMax：用户预算上限。
    // 字段 specificationCount：当前已确认规格约束条数。
    // 字段 excludedBrandCount：当前排除品牌条数。
    // 字段 onlyInStock：是否仅接受有货的商品。
    public record Constraints(String categoryId,BigDecimal budgetMin,BigDecimal budgetMax,int specificationCount,int excludedBrandCount,boolean onlyInStock){
        // 验证分类、预算存在性及约束数量，规范金额表示。
        public Constraints{
            // 分类 ID 必须有效，预算至少有一端，规格和品牌计数在零至十之间。
            if(!id(categoryId) || budgetMin==null && budgetMax==null || specificationCount<0 || specificationCount>10 || excludedBrandCount<0 || excludedBrandCount>10)throw invalid();
            // 金额统一为两位小数，拒绝负值、精度越界或超上限金额。
            budgetMin=money(budgetMin);budgetMax=money(budgetMax);
            // 同时提供上下限时，下限不能超过上限。
            if(budgetMin!=null && budgetMax!=null && budgetMin.compareTo(budgetMax)>0)throw invalid();
        }
    }
    // 一条商品的场景陈述匹配状态及依据引用序号。
    // 字段 productId：关联商品标识，未限定商品时允许为空。
    // 字段 state：可用性或执行状态代码。
    // 字段 reason：受控业务原因代码。
    // 字段 citationOrdinal：支撑该场景陈述的回答引用序号。
    public record ScenarioMatch(String productId,String state,String reason,Integer citationOrdinal){
        // 校验商品身份与可用或不可用场景证据之间的一致性。
        public ScenarioMatch{
            // 场景结论必须绑定合法商品 ID。
            if(!id(productId))throw invalid();
            // 可用场景依据必须有明确肯定来源陈述和一至三的引用序号。
            if("AVAILABLE".equals(state)){
                // 防止没有直接肯定来源却宣称场景适用。
                if(!"EXPLICIT_POSITIVE_SOURCE_STATEMENT".equals(reason) || citationOrdinal==null || citationOrdinal<1 || citationOrdinal>3)throw invalid();
            // 不可用状态只允许已定义原因，且不能夹带有效引用序号。
            }else if(!"UNAVAILABLE".equals(state) || !Set.of("NO_PRODUCT_EVIDENCE","NO_EXPLICIT_SCENARIO_STATEMENT","AMBIGUOUS_SOURCE_STATEMENT").contains(reason) || citationOrdinal!=null)throw invalid();
        }
        // 根据方案商品的来源引文重算场景依据，不把模型推荐文案当事实。
        public static ScenarioMatch evaluate(GuidePlanSnapshot.Product product,String scenario){
            // 读取商品来源引文及商品 ID，准备执行字面证据策略。
            var evidence=product.recommendation();String id=product.product().id();
            // 缺少可用商品证据时直接标记 NO_PRODUCT_EVIDENCE。
            if(evidence==null || !"AVAILABLE".equals(evidence.state()))return new ScenarioMatch(id,"UNAVAILABLE","NO_PRODUCT_EVIDENCE",null);
            // 用商品标题、用户场景与精确引文判定是否有直接来源陈述。
            String rejection=GuideScenarioEvidencePolicy.rejectionReason(product.product().title(),scenario,evidence.quote());
            // 保存字面规则给出的拒绝原因，不生成额外适用性断言。
            if(rejection!=null)return new ScenarioMatch(id,"UNAVAILABLE",rejection,null);
            // 通过规则后记录明确肯定来源及对应引用序号。
            return new ScenarioMatch(id,"AVAILABLE","EXPLICIT_POSITIVE_SOURCE_STATEMENT",evidence.citationOrdinal());
        }
    }
    // 保存两个已展示商品匹配 SKU 的价格关系和绝对差额。
    // 字段 leftProductId：价格比较左侧商品 ID。
    // 字段 rightProductId：价格比较右侧商品 ID。
    // 字段 relation：左侧相对右侧的 LESS、EQUAL 或 GREATER 价格关系。
    // 字段 difference：两商品已展示 SKU 的绝对价格差额。
    public record PriceComparison(String leftProductId,String rightProductId,String relation,BigDecimal difference){
        // 校验两商品不同、关系枚举有效且相等关系与零差额一致。
        public PriceComparison{
            // 差额按业务金额规则固定为两位小数。
            difference=money(difference);
            // 两个商品 ID 必须合法且不同，差额非空，EQUAL 当且仅当差额为零。
            if(!id(leftProductId) || !id(rightProductId) || leftProductId.equals(rightProductId) || difference==null
                    || !Set.of("LESS","EQUAL","GREATER").contains(relation) || (difference.signum()==0)!=relation.equals("EQUAL"))throw invalid();
        }
        // 直接使用同一方案中展示的 matchingPrice 计算两商品价格比较。
        public static PriceComparison between(GuidePlanSnapshot.Product a,GuidePlanSnapshot.Product b){
            // BigDecimal 比较不受金额表示精度不同影响。
            int compare=a.matchingPrice().compareTo(b.matchingPrice());
            // 根据比较符号选择 LESS、GREATER、EQUAL，并保存绝对价格差。
            return new PriceComparison(a.product().id(),b.product().id(),compare<0?"LESS":compare>0?"GREATER":"EQUAL",a.matchingPrice().subtract(b.matchingPrice()).abs());
        }
    }
    // 重算并核对评估是否确实来自方案中的商品与价格。
    public void validateAgainst(List<GuidePlanSnapshot.Product> products){
        // 方案必须有一至三个商品，场景明细数量与商品数一致。
        if(products==null || products.isEmpty() || products.size()>3 || scenarioMatches.size()!=products.size())throw invalid();
        // 按展示顺序逐项核对分类、预算和重算场景结论。
        for(int n=0;n<products.size();n++){
            // 取本位置的商品，确保场景明细没有错配或换序。
            var p=products.get(n);
            // 商品分类必须匹配评估约束，价格在预算内，场景结论必须等于规则重算结果。
            if(!constraints.categoryId().equals(p.product().categoryId())
                    || constraints.budgetMin()!=null && p.matchingPrice().compareTo(constraints.budgetMin())<0
                    || constraints.budgetMax()!=null && p.matchingPrice().compareTo(constraints.budgetMax())>0
                    || !scenarioMatches.get(n).equals(ScenarioMatch.evaluate(p,scenario)))throw invalid();
        }
        // 创建从方案商品重新计算的价格比较列表。
        var expected=new ArrayList<PriceComparison>();
        // 枚举每对不同商品且不重复，按固定顺序计算展示价格关系。
        for(int left=0;left<products.size();left++)for(int right=left+1;right<products.size();right++)expected.add(PriceComparison.between(products.get(left),products.get(right)));
        // 已保存的价格比较必须与重算结果完全一致。
        if(!expected.equals(priceComparisons))throw invalid();
    }
    // 验证非负、两位以内精度和金额上限，再统一小数位。
    private static BigDecimal money(BigDecimal value){
        // 空金额代表未提供该端预算，继续保留为空。
        if(value==null)return null;
        // 拒绝负金额、超两位有效小数或超过业务最大金额的值。
        if(value.signum()<0 || value.stripTrailingZeros().scale()>2 || value.compareTo(new BigDecimal("9999999999.99"))>0)throw invalid();
        // 不允许舍入损失，固定为两位小数。
        return value.setScale(2,RoundingMode.UNNECESSARY);
    }
    // 正整数文本必须既匹配位数规则又能解析为正 long。
    private static boolean id(String value){try{return value!=null && value.matches("[1-9][0-9]{0,18}") && Long.parseLong(value)>0;}catch(NumberFormatException ex){return false;}}
    // 对外统一报告导购评估快照无效，隐藏具体内部结构。
    private static IllegalArgumentException invalid(){return new IllegalArgumentException("Invalid guide assessment.");}
}
