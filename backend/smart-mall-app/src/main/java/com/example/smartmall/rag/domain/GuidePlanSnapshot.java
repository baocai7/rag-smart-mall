package com.example.smartmall.rag.domain;

// 引入 BigDecimal，提供时间、集合、数值或传输等基础类型。
import java.math.BigDecimal;
// 引入 *，提供时间、集合、数值或传输等基础类型。
import java.util.*;

/** Historical public plan values, bounded source evidence and declared assessment facts; no raw metadata or model prose. */
// 保存可回溯展示的历史导购方案：受控追问、受限商品卡片、来源引文、普通搜索降级和可复算评估。
// 字段 outcome：导购结果类型：追问、候选或普通搜索降级。
// 字段 reason：受控业务原因代码。
// 字段 guideRound：当前导购轮次，受最大轮次约束。
// 字段 candidateCount：限定检索窗口内复验后的候选数。
// 字段 queryPerformed：本轮是否实际执行过查询。
public record GuidePlanSnapshot(String outcome,String reason,int guideRound,int candidateCount,boolean queryPerformed,
        // 候选数的统计口径，不能当作全库总数；窗口是否达到截断上限；索引结果复验时是否发现过期信息；服务端固定追问列表；本轮允许展示的商品卡片列表；降级后的业务动作；普通搜索降级执行结果；可复算的候选比较事实。
        String countScope,boolean windowFull,boolean indexStale,List<Question> questions,List<Product> products,String fallbackAction,OrdinarySearch ordinarySearch,GuideAssessmentSnapshot assessment) {
    // 限定历史方案允许的业务原因代码，禁止任意模型文本充当状态。
    private static final Set<String> REASONS=Set.of("MISSING_CATEGORY","MISSING_PREFERENCES","NEEDS_NARROWING",
            "NO_CANDIDATES_IN_WINDOW","SUFFICIENT_WINDOW","ROUND_LIMIT","UNSUPPORTED_QUERY_LENGTH","UNSUPPORTED_REQUEST_SCOPE",
            "PROMPT_UNAVAILABLE","MODEL_QUOTA_EXHAUSTED","MODEL_UNAVAILABLE","INCOMPLETE_OUTPUT","INVALID_OUTPUT");
    // 构造时验证方案结果、检索事实、展示数据与引用编号是否一致。
    public GuidePlanSnapshot {
        // 缺省列表变为空集合，非空时复制，固定历史方案内容。
        questions=questions==null?List.of():List.copyOf(questions);products=products==null?List.of():List.copyOf(products);
        // 只有候选商品方案能携带评估，且评估必须通过当前商品列表的复核。
        if(assessment!=null){if(!"CANDIDATES".equals(outcome))throw invalid();assessment.validateAgainst(products);}
        // 普通搜索结果只能出现在 SEARCH_FALLBACK 方案中。
        if(ordinarySearch!=null && !"SEARCH_FALLBACK".equals(outcome))throw invalid();
        // 进一步验证降级原因与普通搜索执行状态是否对应。
        if(ordinarySearch!=null){
            // 不支持的长度或请求范围不能真正执行普通搜索。
            if(Set.of("UNSUPPORTED_QUERY_LENGTH","UNSUPPORTED_REQUEST_SCOPE").contains(reason)){
                // 未支持请求必须保持未执行状态，并保留同一个拒绝原因。
                if(!"NOT_EXECUTED".equals(ordinarySearch.state()) || !reason.equals(ordinarySearch.reason()))throw invalid();
            // 其他降级原因不允许伪装为不支持而跳过执行状态校验。
            }else if("NOT_EXECUTED".equals(ordinarySearch.state()))throw invalid();
        }
        // 只允许澄清、候选或搜索降级三种结果；轮次一至五、窗口最多百条、追问最多两条及商品最多三条。
        if(outcome==null || reason==null || !Set.of("CLARIFY","CANDIDATES","SEARCH_FALLBACK").contains(outcome) || !REASONS.contains(reason)
                || guideRound<1 || guideRound>5 || candidateCount<0 || candidateCount>100
                || !"REVALIDATED_TOP_100_WINDOW".equals(countScope) || !queryPerformed && (candidateCount!=0 || windowFull || indexStale)
                || questions.size()>2 || products.size()>3) throw invalid();
        // 澄清方案需要进一步满足受控问题和轮次条件。
        if("CLARIFY".equals(outcome)) {
            // 澄清至少有一个问题，不含商品或降级动作，第五轮不再追问。
            if(questions.isEmpty() || !products.isEmpty() || fallbackAction!=null || guideRound==5
                    || !Set.of("MISSING_CATEGORY","MISSING_PREFERENCES","NEEDS_NARROWING","NO_CANDIDATES_IN_WINDOW").contains(reason)) throw invalid();
            // 依据缺少信息或候选窗口状态确定允许追问的主题。
            Set<String> allowed=switch(reason){
                // 分类缺失时可询问分类、预算或场景。
                case "MISSING_CATEGORY" -> Set.of("CATEGORY","BUDGET","SCENARIO");
                // 已有分类但偏好不足时仅询问预算或场景。
                case "MISSING_PREFERENCES" -> Set.of("BUDGET","SCENARIO");
                // 候选过多时询问预算或规格以收窄窗口。
                case "NEEDS_NARROWING" -> Set.of("BUDGET","SPECS");
                // 没有候选时只能询问是否明确调整约束。
                default -> Set.of("CONSTRAINTS");
            };
            // 追问主题必须属于对应原因允许集合，且检索次数和候选数要支持该原因。
            if(questions.stream().anyMatch(q->!allowed.contains(q.topic())) || "MISSING_CATEGORY".equals(reason) && queryPerformed
                    || "MISSING_PREFERENCES".equals(reason) && (!queryPerformed || candidateCount==0)
                    || "NEEDS_NARROWING".equals(reason) && (!queryPerformed || candidateCount<=20 && !windowFull)
                    || "NO_CANDIDATES_IN_WINDOW".equals(reason) && (!queryPerformed || candidateCount!=0)) throw invalid();
        // 候选商品结果必须有真实查询且窗口已经足够收敛。
        } else if("CANDIDATES".equals(outcome)) {
            // 候选窗口最多 20 条且未满窗；展示前三条，不得混入追问或降级动作。
            if(!"SUFFICIENT_WINDOW".equals(reason) || !queryPerformed || windowFull || !questions.isEmpty() || products.isEmpty()
                    || products.size()!=Math.min(3,candidateCount) || candidateCount>20 || fallbackAction!=null) throw invalid();
        // 搜索降级不能同时携带导购问题或候选，并且动作与原因必须符合降级语义。
        } else if(!questions.isEmpty() || !products.isEmpty() || !"ORDINARY_SEARCH".equals(fallbackAction)
                || Set.of("MISSING_CATEGORY","MISSING_PREFERENCES","NEEDS_NARROWING","NO_CANDIDATES_IN_WINDOW","SUFFICIENT_WINDOW").contains(reason)) throw invalid();
        // 追问主题、商品 ID 和默认 SKU ID 都必须去重，避免重复展示或跨卡片复用。
        if(questions.stream().map(Question::topic).distinct().count()!=questions.size()
                || products.stream().map(p->p.product().id()).distinct().count()!=products.size()
                || products.stream().map(p->p.product().defaultSkuId()).distinct().count()!=products.size()) throw invalid();
        // 来源引用编号从一开始按展示顺序递增。
        int ordinal=1;
        // 只为具有可用推荐来源的商品检查连续引用编号。
        for(var product:products)if(product.recommendation()!=null && "AVAILABLE".equals(product.recommendation().state())) {
            // 引用序号必须连续且顺序稳定，避免前端引用错位。
            if(product.recommendation().citationOrdinal()!=ordinal++)throw invalid();
        }
    }
    // 普通搜索降级保存执行状态、BM25 窗口统计、商品和耗时。
    // 字段 state：可用性或执行状态代码。
    // 字段 reason：受控业务原因代码。
    // 字段 candidateCount：限定检索窗口内复验后的候选数。
    // 字段 countScope：候选数的统计口径，不能当作全库总数。
    // 字段 filtered：普通搜索是否应用了过滤条件。
    // 字段 windowFull：窗口是否达到截断上限。
    // 字段 products：本轮允许展示的商品卡片列表。
    // 字段 durationMs：普通搜索执行耗时毫秒数。
    public record OrdinarySearch(String state,String reason,int candidateCount,String countScope,boolean filtered,boolean windowFull,List<Product> products,int durationMs){
        // 验证降级搜索统计、状态和商品展示数量。
        public OrdinarySearch{
            // 固定降级搜索商品列表，未提供则使用空列表。
            products=products==null?List.of():List.copyOf(products);
            // 仅接受复验后的 BM25 前百条窗口统计，最多展示十条且不附导购推荐引文。
            if(!"REVALIDATED_BM25_TOP_100_WINDOW".equals(countScope) || candidateCount<0 || candidateCount>100 || durationMs<0 || products.size()>10
                    || products.stream().anyMatch(p->p.recommendation()!=null)
                    || products.stream().map(p->p.product().id()).distinct().count()!=products.size()
                    || products.stream().map(p->p.product().defaultSkuId()).distinct().count()!=products.size())throw invalid();
            // 真正执行的搜索结果需由候选数决定原因和展示数量。
            if("EXECUTED".equals(state)){
                // 零候选对应无候选原因；其他为 RESULTS，商品数等于候选数与十的较小值。
                if(!(candidateCount==0?"NO_CANDIDATES_IN_WINDOW":"RESULTS").equals(reason) || products.size()!=Math.min(10,candidateCount))throw invalid();
            // 未执行或依赖不可用时必须没有结果、过滤痕迹、满窗标记和耗时，原因需对应状态。
            }else if(!Set.of("NOT_EXECUTED","UNAVAILABLE").contains(state) || candidateCount!=0 || !products.isEmpty() || filtered || windowFull || durationMs!=0
                    || !("UNAVAILABLE".equals(state)?"DEPENDENCY_UNAVAILABLE".equals(reason):Set.of("UNSUPPORTED_QUERY_LENGTH","UNSUPPORTED_REQUEST_SCOPE").contains(reason)))throw invalid();
        }
    }
    // 一条追问只保存受控主题代码及其固定中文问句。
    // 字段 text：与追问主题严格对应的服务端固定问句。
    public record Question(String topic,String text) {
        // 防止历史快照保存任意模型生成的问题文本。
        public Question {
            // 用枚举解析主题，随后核对问题原文。
            GuideQuestionTopic known;
            // 无法解析的主题统一拒绝，不能进入可展示历史方案。
            try{known=GuideQuestionTopic.valueOf(topic);}catch(RuntimeException ex){throw invalid();}
            // 问题文本必须与主题定义的服务端固定问句完全一致。
            if(!known.question().equals(text))throw invalid();
        }
    }
    // 方案商品由卡片、实际匹配 SKU 价格和可选来源引文组成。
    // 字段 product：历史商品公开卡片。
    // 字段 matchingPrice：实际满足当前条件的 SKU 价格。
    // 字段 recommendation：该商品来源引文或受控不可用原因。
    public record Product(Card product,BigDecimal matchingPrice,Recommendation recommendation) {
        // 不带推荐证据的构造方式，适用于普通搜索或无来源的卡片。
        public Product(Card product,BigDecimal matchingPrice){this(product,matchingPrice,null);}
        // 保证卡片存在且展示价格是范围内的非负精确金额。
        public Product {
            // 商品卡片与价格不可缺失，价格不允许超两位有效小数或业务上限。
            if(product==null || matchingPrice==null || matchingPrice.signum()<0 || matchingPrice.stripTrailingZeros().scale()>2
                    || matchingPrice.compareTo(new BigDecimal("9999999999.99"))>0) throw invalid();
            // 固定展示金额为两位小数，禁止舍入改变事实价格。
            matchingPrice=matchingPrice.setScale(2,java.math.RoundingMode.UNNECESSARY);
        }
    }
    /** This is a source excerpt, not a model claim about suitability or relative quality. */
    // 仅表示精确商品来源摘录及引用序号，不等同于适用性或相对质量结论。
    // 字段 state：可用性或执行状态代码。
    // 字段 reason：受控业务原因代码。
    // 字段 quote：支撑回答的来源原文摘录。
    // 字段 citationOrdinal：此商品引文对应的回答引用序号。
    public record Recommendation(String state,String reason,String quote,Integer citationOrdinal) {
        // 依据可用或不可用状态验证引文、原因与引用序号。
        public Recommendation {
            // 可用推荐必须来自精确商品引文。
            if("AVAILABLE".equals(state)) {
                // 引文非空、最多五百字符且无控制字符，引用序号限制为一至三。
                if(!"EXACT_PRODUCT_QUOTE".equals(reason) || quote==null || quote.isBlank() || quote.length()>500
                        || quote.chars().anyMatch(Character::isISOControl) || citationOrdinal==null || citationOrdinal<1 || citationOrdinal>3)throw invalid();
            // 不可用推荐必须使用受控失败原因，并清空引文及序号。
            } else if(!"UNAVAILABLE".equals(state) || !Set.of("NO_PRODUCT_EVIDENCE","RETRIEVAL_UNAVAILABLE","INVALID_EVIDENCE","CITATION_LIMIT_REACHED").contains(reason)
                    || quote!=null || citationOrdinal!=null)throw invalid();
        }
    }
    // 历史商品卡片保存公开标题、品牌、封面、分类及默认 SKU 标识。
    // 字段 id：商品公开字符串 ID。
    // 字段 title：商品展示标题。
    // 字段 brand：商品品牌展示文本。
    // 字段 cover：本服务文件内容路径或空封面。
    // 字段 categoryId：受控商品分类 ID。
    // 字段 categoryName：商品分类展示名。
    // 字段 subtitle：商品展示副标题。
    // 字段 defaultSkuId：此次卡片采用的默认 SKU 标识。
    public record Card(String id,String title,String brand,String cover,String categoryId,String categoryName,String subtitle,String defaultSkuId) {
        // 校验所有可展示字段，避免无效 ID 或任意资源地址进入历史输出。
        public Card {
            // 商品、分类和默认 SKU 都要有合法 ID；文本长度与封面格式也受限制。
            if(!GuidePlanSnapshot.id(id) || !GuidePlanSnapshot.id(categoryId) || !GuidePlanSnapshot.id(defaultSkuId) || !text(title,200,true) || !text(brand,128,false)
                    || !text(categoryName,128,true) || !text(subtitle,255,false) || !GuidePlanSnapshot.cover(cover)) throw invalid();
        }
    }
    // 封面只允许为空或本服务的文件内容路径，不接受任意外链。
    private static boolean cover(String value){
        // 没有封面也是合法卡片，可由前端显示占位图。
        if(value==null || value.isEmpty())return true;
        // 固定允许的文件接口路径前后缀，后续仅验证中间文件 ID。
        String prefix="/api/v1/files/",suffix="/content";
        // 必须同时满足路径边界和内部正整数文件 ID。
        return value.startsWith(prefix) && value.endsWith(suffix) && value.length()>prefix.length()+suffix.length()
                && id(value.substring(prefix.length(),value.length()-suffix.length()));
    }
    // 校验无前导零且可装入正 long 的公开 ID 文本。
    private static boolean id(String value) {
        // 先按正整数文本格式验证，再捕获数值溢出，非法 ID 返回 false。
        try{return value!=null && value.matches("[1-9][0-9]{0,18}") && Long.parseLong(value)>0;}catch(NumberFormatException ex){return false;}
    }
    // 可选文本允许 null，必填文本需非空白，所有文本都受长度上限控制。
    private static boolean text(String value,int limit,boolean required){return value==null?!required:value.length()<=limit && (!required || !value.isBlank());}
    // 使用统一异常说明拒绝无效历史方案。
    private static IllegalArgumentException invalid(){return new IllegalArgumentException("Invalid historical guide plan.");}
}
