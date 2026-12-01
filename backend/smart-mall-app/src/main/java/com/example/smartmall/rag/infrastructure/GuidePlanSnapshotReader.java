// 归入 RAG 基础设施包，承接领域接口到数据库、Redis 与外部聊天协议的适配。
package com.example.smartmall.rag.infrastructure;

// 引入会话、导购、引用和流事件等领域契约，保持适配层与业务模型一致。
import com.example.smartmall.rag.domain.*;
// 引入 Jackson JSON 编码、树读取或严格反序列化能力。
import com.fasterxml.jackson.core.*;
// 引入 Jackson JSON 编码、树读取或严格反序列化能力。
import com.fasterxml.jackson.databind.*;
// 引入 Jackson JSON 编码、树读取或严格反序列化能力。
import com.fasterxml.jackson.databind.json.JsonMapper;
// 引入 Jackson JSON 编码、树读取或严格反序列化能力。
import com.fasterxml.jackson.databind.cfg.JsonNodeFeature;
// 引入集合、可选值、UUID 或摘要格式工具，构造受限查询及业务结果。
import java.util.Set;
// 引入 Spring 组件标记，使适配器可被容器发现与注入。
import org.springframework.stereotype.Component;

/** Reads only SQL-selected guidePlan and round, never the metadata envelope or arbitrary future fields. */
// 注册为 Spring 组件，由容器管理并注入调用方。
@Component
// 只解析数据库筛选出的导购计划与轮次，严格校验结构后提供历史消息展示快照。
public class GuidePlanSnapshotReader {
    // 导购计划必须包含结果、原因、轮次、候选统计、查询边界、追问与商品等基础字段。
    private static final Set<String> REQUIRED=Set.of("outcome","reason","guideRound","candidateCount","queryPerformed","countScope",
            // 计划还必须包含窗口是否满、索引陈旧标志、追问数组和商品数组。
            "windowFull","indexStale","questions","products");
    // 用于严格解析或编码导购快照的 Jackson 映射器。
    private final ObjectMapper json;
    // 建立资源有界且拒绝重复字段、未知字段与类型强制转换的专用 JSON 读取器。
    public GuidePlanSnapshotReader(){
        // 限制嵌套深度、字符串及数字长度，防止历史快照耗尽解析资源。
        var factory=JsonFactory.builder().streamReadConstraints(StreamReadConstraints.builder().maxNestingDepth(16).maxStringLength(16000).maxNumberLength(64).build())
                // 拒绝重复 JSON 字段，避免不同读取者对同一快照理解不一致。
                .enable(StreamReadFeature.STRICT_DUPLICATE_DETECTION).build();
        // 禁止字符串与数值间的隐式类型转换。
        json=JsonMapper.builder(factory).disable(MapperFeature.ALLOW_COERCION_OF_SCALARS)
                // 用 BigDecimal 保留预算精度，并保留末尾零以交给业务规范化比较。
                .enable(DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS).disable(JsonNodeFeature.STRIP_TRAILING_BIGDECIMAL_ZEROES)
                // 禁止浮点数截断为整数，遇到未知字段直接拒绝快照。
                .disable(DeserializationFeature.ACCEPT_FLOAT_AS_INT).enable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
                // 只允许一个完整 JSON 文档，拒绝尾随额外内容。
                .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS).build();
    }
    // 读取并校验持久化或缓存中的快照，拒绝损坏结构和与上下文不一致的数据。
    public GuidePlanProjection read(String plan,String round){
        // 数据库没有导购计划时返回 NONE，表示该消息原本不带计划。
        if(plan==null)return GuidePlanProjection.none();
        // 拒绝超长/超限标记、缺失轮次及 1 到 5 之外的轮次，返回不可展示状态。
        if(plan.length()>16000 || "!".equals(plan) || round==null || !round.matches("[1-5]"))return GuidePlanProjection.unavailable();
        try {
            // 先解析为树检查结构，再转换成严格领域快照。
            var tree=json.readTree(plan);
            // 根必须为对象且基础必填字段都存在，追问和商品必须为数组。
            if(tree==null || !tree.isObject() || !REQUIRED.stream().allMatch(tree::hasNonNull)
                    // 进一步要求 questions 和 products 均为数组。
                    || !tree.path("questions").isArray() || !tree.path("products").isArray())return GuidePlanProjection.unavailable();
            // 可选的普通搜索回退结果存在时，对其做完整结构核验。
            if(tree.hasNonNull("ordinarySearch")){
                // 取得普通搜索结果节点，校验其状态、候选统计、商品与耗时。
                var ordinary=tree.path("ordinarySearch");
                // 普通搜索结果须为对象，且约定的统计与边界字段均非空。
                if(!ordinary.isObject() || !Set.of("state","reason","candidateCount","countScope","filtered","windowFull","products","durationMs").stream().allMatch(ordinary::hasNonNull)
                        // 普通搜索商品列表必须为数组，否则计划整体不可展示。
                        || !ordinary.path("products").isArray())return GuidePlanProjection.unavailable();
            }
            // 存在候选评估信息时，同时核验约束、场景匹配与价格比较。
            if(tree.hasNonNull("assessment")){
                // 读取评估节点及其约束节点，后续分别核验必填字段。
                var assessment=tree.path("assessment");var constraints=assessment.path("constraints");
                // 候选评估必须包含评估依据、比较范围、约束、场景及两组比较数组。
                if(!assessment.isObject() || !Set.of("basis","comparisonScope","constraints","scenario","scenarioMatches","priceComparisons").stream().allMatch(assessment::hasNonNull)
                        // 约束节点须列明分类、规格数量、排除品牌数与库存限制。
                        || !constraints.isObject() || !Set.of("categoryId","specificationCount","excludedBrandCount","onlyInStock").stream().allMatch(constraints::hasNonNull)
                        // 场景匹配和价格比较必须是数组，不接受其他类型。
                        || !assessment.path("scenarioMatches").isArray() || !assessment.path("priceComparisons").isArray())return GuidePlanProjection.unavailable();
                // 逐条要求场景匹配包含商品 ID、状态和原因，缺项则拒绝展示。
                for(var match:assessment.path("scenarioMatches"))if(!Set.of("productId","state","reason").stream().allMatch(match::hasNonNull))return GuidePlanProjection.unavailable();
                // 逐条要求价格对比包含左右商品、价格关系和差额。
                for(var pair:assessment.path("priceComparisons"))if(!Set.of("leftProductId","rightProductId","relation","difference").stream().allMatch(pair::hasNonNull))return GuidePlanProjection.unavailable();
            }
            // 结构检查完成后转换为领域快照，继续触发类型与未知字段校验。
            var snapshot=json.treeToValue(tree,GuidePlanSnapshot.class);
            // 计划自带轮次必须与数据库单独取出的轮次相同。
            if(snapshot.guideRound()!=Integer.parseInt(round))return GuidePlanProjection.unavailable();
            // 返回 AVAILABLE 与已核验的导购计划供历史消息展示。
            return new GuidePlanProjection("AVAILABLE",snapshot);
        // 任何解析或领域校验失败均退化为不可展示计划，避免污染历史消息。
        }catch(Exception ex){return GuidePlanProjection.unavailable();}
    }
}
