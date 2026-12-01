// 将本组单元测试放入 RAG 包，便于访问同包测试夹具与业务类型。
package com.example.smartmall.rag;

// 引入 AssertJ 流式断言，比较业务字段、异常与集合顺序。
import static org.assertj.core.api.Assertions.*;
// 引入 *，供当前测试构造依赖、输入或读取结果。
import static com.example.smartmall.test.GuidePlanHistoryFixtures.*;
// 引入本测试使用的 RAG 领域快照、证据和导购数据结构。
import com.example.smartmall.rag.domain.*;
// 引入被测 RAG 协作者或数据模型 RagMessageResponse。
import com.example.smartmall.rag.api.RagMessageResponse;
// 引入被测 RAG 协作者或数据模型 GuidePlanSnapshotReader。
import com.example.smartmall.rag.infrastructure.GuidePlanSnapshotReader;
// 引入 JSON 类型 *，验证序列化和严格解析契约。
import com.fasterxml.jackson.databind.*;
// 引入 BigDecimal，供当前测试构造依赖、输入或读取结果。
import java.math.BigDecimal;
// 引入时间类型 LocalDateTime，固定测试时钟或计算超时边界。
import java.time.LocalDateTime;
// 引入集合、UUID 与可选值工具，构造测试数据和缺失状态。
import java.util.*;
// 引入 JUnit 的 Test，用于声明测试生命周期或参数化场景。
import org.junit.jupiter.api.Test;

// 从持久化 JSON 安全恢复导购计划及历史引用投影的测试。
class GuidePlanSnapshotReaderTests {
    // 创建导购历史解析器，恢复前严格校验形状、金额、引用和策略来源，注入当前测试的模拟协作者。 创建 JSON 编解码器，验证真实序列化结果而非手写替代结构。
    final GuidePlanSnapshotReader reader=new GuidePlanSnapshotReader();final ObjectMapper json=new ObjectMapper();
    // 把历史测试结构序列化为 JSON，编码异常转为测试失败。 参数：m 表示要编码为持久化 JSON 的测试数据结构。
    String encode(Object m){try{return json.writeValueAsString(m);}catch(Exception ex){throw new AssertionError(ex);}}
    // 解析或依赖失败时统一验证不可用状态；参数提供待测输入或执行动作。 参数：raw 表示待恢复的持久化原始 JSON；round 表示消息元数据记录的导购轮次。 检查结果可用性状态应等于 "UNAVAILABLE"。 检查p.snapshot()应为空。
    void unavailable(String raw,String round){var p=reader.read(raw,round);assertThat(p.state()).isEqualTo("UNAVAILABLE");assertThat(p.snapshot()).isNull();}
    // 验证没有历史计划与历史计划损坏是不同状态，非法轮次不能被恢复。
    @Test void absentPlanIsDistinctFromUnavailableAndInvalidRound(){
        // 检查结果可用性状态应等于 "NONE"。
        assertThat(reader.read(null,null).state()).isEqualTo("NONE");
        // 对列表中的每个样例重复本用例校验：没有历史计划与历史计划损坏是不同状态，非法轮次不能被恢复。
        for(String raw:List.of("!","null","[]","{broken","x".repeat(16001)))unavailable(raw,"1");
        // 对列表中的每个样例重复本用例校验：没有历史计划与历史计划损坏是不同状态，非法轮次不能被恢复。
        for(String round:List.of("0","6","1.0","\"1\""))unavailable(encode(candidates()),round);
        // 验证该损坏或不可信历史只能返回不可用投影，不向客户端展示部分数据。
        unavailable(encode(candidates()),null);
    }
    // 验证合法候选历史保留金额小数位、默认 SKU 及不可变商品列表。
    @Test void validCandidateSnapshotRetainsMoneyScaleAndImmutableLists(){
        // 准备历史计划的可用性及恢复结果。 检查结果可用性状态应等于 "AVAILABLE"。
        var projection=reader.read(encode(candidates()),"1");assertThat(projection.state()).isEqualTo("AVAILABLE");
        // 记录 plan 对应的实际业务结果，供后续检查状态、内容与副作用。 检查保持业务顺序的商品卡片应数量为 1。 检查保持业务顺序的商品卡片中的当前匹配 SKU 的精确金额应等于 精确十进制金额 "100.00"。
        var plan=projection.snapshot();assertThat(plan.products()).hasSize(1);assertThat(plan.products().getFirst().matchingPrice()).isEqualTo(new BigDecimal("100.00"));
        // 检查保持业务顺序的商品卡片中的商品默认 SKU 编号应等于 "9341012"。
        assertThat(plan.products().getFirst().product().defaultSkuId()).isEqualTo("9341012");
        // 验证当前代码中的非法输入或失败调用必须抛出异常，且异常类型为 UnsupportedOperationException.class。
        assertThatThrownBy(()->plan.products().clear()).isInstanceOf(UnsupportedOperationException.class);
    }
    // 验证澄清与回退历史只恢复自身形态，不能冒充候选推荐。
    @Test void validQuestionsAndFallbackAreBoundedAndDoNotPretendToBeCandidates(){
        // 准备恢复后的澄清问题历史，文本必须来自服务端主题。 检查服务端批准文本组成的追问列表应数量为 1。 检查保持业务顺序的商品卡片应为空集合。
        var questions=reader.read(encode(clarify()),"2").snapshot();assertThat(questions.questions()).hasSize(1);assertThat(questions.products()).isEmpty();
        // 检查历史中明确记录的回退动作应等于 "ORDINARY_SEARCH"。
        assertThat(reader.read(encode(fallback()),"3").snapshot().fallbackAction()).isEqualTo("ORDINARY_SEARCH");
    }
    // 验证未知字段、类型强转、重复字段、尾随 JSON 和不安全封面地址使历史整体不可用。
    @Test void unknownFieldsCoercionAndExtraJsonCannotLeakThroughProjection(){
        // 准备用于比较篡改或重放前后行为的原始数据。
        String original=encode(candidates());
        // 对列表中的每个样例重复本用例校验：未知字段、类型强转、重复字段、尾随 JSON 和不安全封面地址使历史整体不可用。
        for(String raw:List.of(original.substring(0,original.length()-1)+",\"authorization\":\"synthetic-hidden\"}",original+" {}",
                original.replace("\"queryPerformed\":true","\"queryPerformed\":\"true\""),original.replace("\"guideRound\":1","\"guideRound\":1.5"),
                original.replace("\"guideRound\":1","\"guideRound\":1,\"guideRound\":1"),
                // 验证该损坏或不可信历史只能返回不可用投影，不向客户端展示部分数据。
                original.replace("\"matchingPrice\":100.00","\"matchingPrice\":100.001"),original.replace("\"cover\":\"\"","\"cover\":\"https://synthetic.invalid/?credential=hidden\"")))unavailable(raw,"1");
    }
    // 验证嵌套额外字段和未经批准的问题文字不能进入历史响应。
    @Test void nestedUnknownFieldsAndArbitraryQuestionTextAreUnavailable(){
        // 验证该损坏或不可信历史只能返回不可用投影，不向客户端展示部分数据。
        unavailable(encode(candidates()).replace("\"defaultSkuId\":\"9341012\"","\"defaultSkuId\":\"9341012\",\"prompt\":\"synthetic-hidden\""),"1");
        // 准备带服务端批准问题文本的澄清历史结构。 在历史测试数据中写入本场景要校验的字段，构造合法事实或特定篡改。 验证该损坏或不可信历史只能返回不可用投影，不向客户端展示部分数据。
        var q=clarify();q.put("questions",List.of(Map.of("topic","CATEGORY","text","Unapproved synthetic text")));unavailable(encode(q),"2");
        // 重新建立独立历史结构，再注入当前要验证的缺失或不一致字段，避免前一篡改影响后例。 在历史测试数据中写入本场景要校验的字段，构造合法事实或特定篡改。 验证该损坏或不可信历史只能返回不可用投影，不向客户端展示部分数据。
        q=clarify();q.put("questions",List.of(Map.of("topic","SPECS","text",GuideQuestionTopic.SPECS.question())));unavailable(encode(q),"2");
    }
    // 验证计数、查询事实、商品数量和轮次不一致时不展示不可信计划。
    @Test void inconsistentCountsDuplicatesAndRoundMismatchFailClosed(){
        // 准备历史计划的可修改 JSON 结构，用于逐项构造篡改。 在历史测试数据中写入本场景要校验的字段，构造合法事实或特定篡改。 验证该损坏或不可信历史只能返回不可用投影，不向客户端展示部分数据。 重新建立独立历史结构，再注入当前要验证的缺失或不一致字段，避免前一篡改影响后例。
        var m=candidates();m.put("candidateCount",0);unavailable(encode(m),"1");m=candidates();m.put("candidateCount",2);unavailable(encode(m),"1");
        // 重新建立独立历史结构，再注入当前要验证的缺失或不一致字段，避免前一篡改影响后例。 在历史测试数据中写入本场景要校验的字段，构造合法事实或特定篡改。 验证该损坏或不可信历史只能返回不可用投影，不向客户端展示部分数据。
        m=candidates();m.put("products",Collections.nCopies(4,((List<?>)m.get("products")).getFirst()));unavailable(encode(m),"1");
        // 重新建立独立历史结构，再注入当前要验证的缺失或不一致字段，避免前一篡改影响后例。 在历史测试数据中写入本场景要校验的字段，构造合法事实或特定篡改。 验证该损坏或不可信历史只能返回不可用投影，不向客户端展示部分数据。
        m=candidates();m.put("queryPerformed",false);unavailable(encode(m),"1");unavailable(encode(candidates()),"2");
        // 重新建立独立历史结构，再注入当前要验证的缺失或不一致字段，避免前一篡改影响后例。 在历史测试数据中写入本场景要校验的字段，构造合法事实或特定篡改。 验证该损坏或不可信历史只能返回不可用投影，不向客户端展示部分数据。
        m=clarify();m.put("guideRound",5);unavailable(encode(m),"5");
    }
    // 验证历史解析先约束嵌套深度、数字位数和文本长度，超界返回安全的不可用状态。
    @Test void parserBoundsDepthNumbersAndTextBeforeReturningSafeUnavailable(){
        // 验证该损坏或不可信历史只能返回不可用投影，不向客户端展示部分数据。
        unavailable("{\"extra\":"+"[".repeat(20)+"0"+"]".repeat(20)+"}","1");
        // 验证该损坏或不可信历史只能返回不可用投影，不向客户端展示部分数据。
        unavailable(encode(candidates()).replace("100.00","9".repeat(65)),"1");
        // 验证该损坏或不可信历史只能返回不可用投影，不向客户端展示部分数据。
        unavailable(encode(candidates()).replace("Synthetic historical headphones","x".repeat(201)),"1");
    }
    // 构造独立普通搜索历史，计数范围限定为重新校验后的 BM25 前百窗口。
    Map<String,Object> ordinary(){
        // 返回本辅助方法构造或捕获的业务结果，供调用方断言使用。
        return new LinkedHashMap<>(Map.of("state","EXECUTED","reason","RESULTS","candidateCount",1,"countScope","REVALIDATED_BM25_TOP_100_WINDOW",
                "filtered",false,"windowFull",false,"products",candidates().get("products"),"durationMs",3));
    }
    // 验证普通搜索计数与导购计数分开保存，并兼容只记录回退动作的旧历史。
    @Test void newOrdinarySearchHistoryKeepsSeparateCountScopeAndSupportsLegacyActionOnly(){
        // 记录 plan 对应的实际业务结果，供后续检查状态、内容与副作用。 在历史测试数据中写入本场景要校验的字段，构造合法事实或特定篡改。 准备历史中已经通过结构和一致性检查的导购计划。
        var plan=fallback();plan.put("ordinarySearch",ordinary());var snapshot=reader.read(encode(plan),"3").snapshot();
        // 检查当前窗口内候选计数应为零。 检查当前窗口内候选计数应等于 1。
        assertThat(snapshot.candidateCount()).isZero();assertThat(snapshot.ordinarySearch().candidateCount()).isEqualTo(1);
        // 检查保持业务顺序的商品卡片中的当前匹配 SKU 的精确金额应等于 精确十进制金额 "100.00"。
        assertThat(snapshot.ordinarySearch().products().getFirst().matchingPrice()).isEqualTo(new BigDecimal("100.00"));
        // 检查严格解析并重新校验持久化导购计划后的结果应为空。
        assertThat(reader.read(encode(fallback()),"3").snapshot().ordinarySearch()).isNull();
    }
    // 验证普通搜索历史缺字段、未知字段、计数冲突或错误使用范围都会被拒绝。
    @Test void ordinarySearchRejectsUnknownMissingInconsistentAndOutOfScopePayloads(){
        // 对列表中的每个样例重复本用例校验：普通搜索历史缺字段、未知字段、计数冲突或错误使用范围都会被拒绝。
        for(String field:ordinary().keySet()){
            // 准备普通搜索的独立历史事实，计数不混入导购候选。 移除夹具中的指定内容，验证缺字段拒绝或防御性复制，不操作磁盘文件。 记录 plan 对应的实际业务结果，供后续检查状态、内容与副作用。 在历史测试数据中写入本场景要校验的字段，构造合法事实或特定篡改。 验证该损坏或不可信历史只能返回不可用投影，不向客户端展示部分数据。
            var ordinary=ordinary();ordinary.remove(field);var plan=fallback();plan.put("ordinarySearch",ordinary);unavailable(encode(plan),"3");
        }
        // 对列表中的每个样例重复本用例校验：普通搜索历史缺字段、未知字段、计数冲突或错误使用范围都会被拒绝。
        for(var edit:List.of(Map.of("state","UNAVAILABLE"),Map.of("candidateCount",0),Map.of("countScope","WHOLE_CATALOG"),Map.of("privatePrompt","synthetic"),Map.of("durationMs",-1))){
            // 准备普通搜索的独立历史事实，计数不混入导购候选。 在历史测试数据中写入本场景要校验的字段，构造合法事实或特定篡改。 记录 plan 对应的实际业务结果，供后续检查状态、内容与副作用。 验证该损坏或不可信历史只能返回不可用投影，不向客户端展示部分数据。
            var ordinary=ordinary();ordinary.putAll(edit);var plan=fallback();plan.put("ordinarySearch",ordinary);unavailable(encode(plan),"3");
        }
        // 记录 plan 对应的实际业务结果，供后续检查状态、内容与副作用。 在历史测试数据中写入本场景要校验的字段，构造合法事实或特定篡改。 验证该损坏或不可信历史只能返回不可用投影，不向客户端展示部分数据。
        var plan=candidates();plan.put("ordinarySearch",ordinary());unavailable(encode(plan),"1");
        // 重新建立独立历史结构，再注入当前要验证的缺失或不一致字段，避免前一篡改影响后例。 在历史测试数据中写入本场景要校验的字段，构造合法事实或特定篡改。 验证该损坏或不可信历史只能返回不可用投影，不向客户端展示部分数据。
        plan=fallback();plan.put("reason","UNSUPPORTED_QUERY_LENGTH");plan.put("ordinarySearch",ordinary());unavailable(encode(plan),"3");
    }
    // 验证历史推荐原文、商品和引用序号必须与已持久化引用逐项一致。
    @Test void evidenceProjectionRequiresMatchingPersistedProductQuoteAndOrdinal(){
        // 准备持久化计划或提案的原始序列化 JSON。
        var raw=encode(candidates()).replace("\"matchingPrice\":100.00","\"matchingPrice\":100.00,\"recommendation\":{\"state\":\"AVAILABLE\",\"reason\":\"EXACT_PRODUCT_QUOTE\",\"quote\":\"Synthetic excerpt\",\"citationOrdinal\":1}");
        // 准备历史计划的可用性及恢复结果。 检查结果可用性状态应等于 "AVAILABLE"。
        var projection=reader.read(raw,"1");assertThat(projection.state()).isEqualTo("AVAILABLE");
        // 准备与历史商品、摘录和引用序号全部一致的持久化引用。
        var correct=new RagMessageCitation(1,1,"Source",1,1,"Synthetic excerpt",934101L);
        // 对列表中的每个样例重复本用例校验：历史推荐原文、商品和引用序号必须与已持久化引用逐项一致。
        for(var citations:List.of(List.<RagMessageCitation>of(),List.of(new RagMessageCitation(1,1,"Source",1,1,"Different",934101L)),List.of(new RagMessageCitation(1,1,"Source",1,1,"Synthetic excerpt",9L)))){
            // 检查已校验的历史导购计划中的结果可用性状态应等于 "UNAVAILABLE"。
            assertThat(new RagMessageView("synthetic",1,ChatSenderType.ASSISTANT,"Synthetic",ChatMessageStatus.COMPLETED,null,citations,projection).guidePlan().state()).isEqualTo("UNAVAILABLE");
        }
        // 检查已校验的历史导购计划中的结果可用性状态应等于 "AVAILABLE"。
        assertThat(new RagMessageView("synthetic",1,ChatSenderType.ASSISTANT,"Synthetic",ChatMessageStatus.COMPLETED,null,List.of(correct),projection).guidePlan().state()).isEqualTo("AVAILABLE");
        // 验证该损坏或不可信历史只能返回不可用投影，不向客户端展示部分数据。
        unavailable(raw.replace("\"citationOrdinal\":1","\"citationOrdinal\":2"),"1");
        // 验证该损坏或不可信历史只能返回不可用投影，不向客户端展示部分数据。
        unavailable(raw.replace("EXACT_PRODUCT_QUOTE","INVENTED"),"1");
    }
    // 验证消息响应明确标注历史导购计划，同时保留普通引用且不为用户消息虚构计划。
    @Test void responseMarksHistoryAndRetainsOrdinaryCitationProjection(){
        // 准备与来源、版本、片段、商品和引用序号绑定的持久化引用。
        var citation=new RagMessageCitation(8,1,"Synthetic source",1,1,"Synthetic quote",9L);
        // 准备历史计划的可用性及恢复结果。
        var projection=reader.read(encode(candidates()),"1");
        // 准备带原始消息、引用和导购历史投影的消息视图。
        var view=new RagMessageView("01M5N000000000000000000000",1,ChatSenderType.ASSISTANT,"Synthetic",ChatMessageStatus.COMPLETED,LocalDateTime.of(2026,10,25,0,0),List.of(citation),projection);
        // 准备业务返回值或模拟 HTTP 响应，供状态与响应头断言。 检查该导购计划是否来自历史消息应为真。 检查已绑定消息的引用列表应数量为 1。
        var response=RagMessageResponse.from(view);assertThat(response.guidePlanHistorical()).isTrue();assertThat(response.citations()).hasSize(1);
        // 检查历史导购计划恢复状态应等于 "AVAILABLE"。
        assertThat(response.guidePlanState()).isEqualTo("AVAILABLE");
        // 准备普通搜索的独立历史事实，计数不混入导购候选。
        var ordinary=new RagMessageView(view.messageNo(),0,ChatSenderType.USER,"Synthetic",ChatMessageStatus.COMPLETED,view.createdAt(),List.of(),null);
        // 检查历史导购计划恢复状态应等于 "NONE"。 检查已校验的历史导购计划应为空。
        assertThat(RagMessageResponse.from(ordinary).guidePlanState()).isEqualTo("NONE");assertThat(RagMessageResponse.from(ordinary).guidePlan()).isNull();
    }
    // 构造与商品、预算和库存约束一致的历史评估，场景证据缺失时不宣称适用。
    Map<String,Object> assessment(){
        // 返回本辅助方法构造或捕获的业务结果，供调用方断言使用。
        return new LinkedHashMap<>(Map.of("basis","CURRENT_CATALOG_SAME_SKU","comparisonScope","DISPLAYED_MATCHING_SKUS",
                "constraints",Map.of("categoryId","934001","budgetMin",80,"budgetMax",120,"specificationCount",1,"excludedBrandCount",1,"onlyInStock",true),
                "scenario","commute","scenarioMatches",List.of(Map.of("productId","934101","state","UNAVAILABLE","reason","NO_PRODUCT_EVIDENCE")),"priceComparisons",List.of()));
    }
    // 验证旧历史允许没有比较评估，新增评估必须与实际商品事实相符。
    @Test void assessmentHistoryIsOptionalForLegacyAndRequiresConsistentProductFacts(){
        // 准备历史计划的可修改 JSON 结构，用于逐项构造篡改。 在历史测试数据中写入本场景要校验的字段，构造合法事实或特定篡改。 准备当前历史投影、商品或证据样例，后续字段断言确认其语义。 检查结果可用性状态应等于 "AVAILABLE"。
        var m=candidates();m.put("assessment",assessment());var p=reader.read(encode(m),"1");assertThat(p.state()).isEqualTo("AVAILABLE");
        // 检查本次硬约束快照中的已确认预算下限应等于 精确十进制金额 "80.00"。
        assertThat(p.snapshot().assessment().constraints().budgetMin()).isEqualTo(new BigDecimal("80.00"));
        // 检查严格解析并重新校验持久化导购计划后的结果应为空。
        assertThat(reader.read(encode(candidates()),"1").snapshot().assessment()).isNull();
        // 准备历史评估的可修改结构，用于校验主张与商品一致性。 在历史测试数据中写入本场景要校验的字段，构造合法事实或特定篡改。 验证该损坏或不可信历史只能返回不可用投影，不向客户端展示部分数据。
        var a=assessment();a.put("scenarioMatches",List.of(Map.of("productId","934101","state","AVAILABLE","reason","EXPLICIT_POSITIVE_SOURCE_STATEMENT","citationOrdinal",1)));m.put("assessment",a);unavailable(encode(m),"1");
        // 重新建立独立历史结构，再注入当前要验证的缺失或不一致字段，避免前一篡改影响后例。 在历史测试数据中写入本场景要校验的字段，构造合法事实或特定篡改。 验证该损坏或不可信历史只能返回不可用投影，不向客户端展示部分数据。
        m=clarify();m.put("assessment",assessment());unavailable(encode(m),"2");
    }
    // 验证评估缺必需字段、含未知主张或虚构价格比较时历史不可用。
    @Test void assessmentMissingPrimitiveFieldsUnknownClaimsAndInventedComparisonAreUnavailable(){
        // 对列表中的每个样例重复本用例校验：评估缺必需字段、含未知主张或虚构价格比较时历史不可用。
        for(String field:List.of("categoryId","specificationCount","excludedBrandCount","onlyInStock")){
            // 准备当前要校验的证据、商品或约束片段。 移除夹具中的指定内容，验证缺字段拒绝或防御性复制，不操作磁盘文件。 准备历史评估的可修改结构，用于校验主张与商品一致性。 在历史测试数据中写入本场景要校验的字段，构造合法事实或特定篡改。 准备历史计划的可修改 JSON 结构，用于逐项构造篡改。 验证该损坏或不可信历史只能返回不可用投影，不向客户端展示部分数据。
            var c=new LinkedHashMap<>((Map<?,?>)assessment().get("constraints"));c.remove(field);var a=assessment();a.put("constraints",c);var m=candidates();m.put("assessment",a);unavailable(encode(m),"1");
        }
        // 对列表中的每个样例重复本用例校验：评估缺必需字段、含未知主张或虚构价格比较时历史不可用。
        for(var edit:List.of(Map.of("modelClaim","Synthetic hidden text"),Map.of("comparisonScope","WHOLE_CATALOG"),Map.of("scenarioMatches",List.of()),Map.of("priceComparisons",List.of(Map.of("leftProductId","934101","rightProductId","99","relation","LESS","difference",1))))){
            // 准备历史评估的可修改结构，用于校验主张与商品一致性。 在历史测试数据中写入本场景要校验的字段，构造合法事实或特定篡改。 准备历史计划的可修改 JSON 结构，用于逐项构造篡改。 验证该损坏或不可信历史只能返回不可用投影，不向客户端展示部分数据。
            var a=assessment();a.putAll(edit);var m=candidates();m.put("assessment",a);unavailable(encode(m),"1");
        }
    }
    // 按 quote、策略 version 和 positive 标志构造带场景评估的历史商品，用于重新校验来源主张。 参数：quote 表示必须能核对到原文的摘录文本；version 表示历史场景证据策略版本；positive 表示历史是否主张原文明确支持场景适用。
    Map<String,Object> assessedCandidate(String quote,String version,boolean positive){
        // 准备历史计划的可修改 JSON 结构，用于逐项构造篡改。 准备当前历史投影、商品或证据样例，后续字段断言确认其语义。
        var m=candidates();var p=new LinkedHashMap<String,Object>((Map<String,Object>)((List<?>)m.get("products")).getFirst());
        // 在历史测试数据中写入本场景要校验的字段，构造合法事实或特定篡改。
        p.put("recommendation",Map.of("state","AVAILABLE","reason","EXACT_PRODUCT_QUOTE","quote",quote,"citationOrdinal",1));m.put("products",List.of(p));
        // 准备历史评估的可修改结构，用于校验主张与商品一致性。 只有历史明确记录策略版本时才写入该字段，保留缺省旧版本的兼容对照。
        var a=assessment();if(version!=null)a.put("scenarioPolicy",version);
        // 在历史测试数据中写入本场景要校验的字段，构造合法事实或特定篡改。
        a.put("scenarioMatches",List.of(positive?Map.of("productId","934101","state","AVAILABLE","reason","EXPLICIT_POSITIVE_SOURCE_STATEMENT","citationOrdinal",1)
                :Map.of("productId","934101","state","UNAVAILABLE","reason","AMBIGUOUS_SOURCE_STATEMENT")));
        // 在历史测试数据中写入本场景要校验的字段，构造合法事实或特定篡改。 准备历史计划的可修改 JSON 结构，用于逐项构造篡改。
        m.put("assessment",a);return m;
    }
    // 验证可识别的新旧场景证据策略版本被保留，缺省兼容旧版本，未知版本被拒绝。
    @Test void scenarioPolicyProvenanceKeepsSafeLegacyHistoryAndRejectsUnknownVersions(){
        // 准备测试要求逐字保留的原文摘录。
        String quote="本商品适合commute。";
        // 对列表中的每个样例重复本用例校验：可识别的新旧场景证据策略版本被保留，缺省兼容旧版本，未知版本被拒绝。
        for(String version:List.of(GuideScenarioEvidencePolicy.LEGACY_VERSION,GuideScenarioEvidencePolicy.VERSION)){
            // 准备当前历史投影、商品或证据样例，后续字段断言确认其语义。 检查结果可用性状态应等于 "AVAILABLE"。 检查历史记录采用的场景证据策略版本应等于 version。
            var p=reader.read(encode(assessedCandidate(quote,version,true)),"1");assertThat(p.state()).isEqualTo("AVAILABLE");assertThat(p.snapshot().assessment().scenarioPolicy()).isEqualTo(version);
        }
        // 准备按旧策略语义恢复出的安全历史计划。 检查结果可用性状态应等于 "AVAILABLE"。 检查历史记录采用的场景证据策略版本应等于 GuideScenarioEvidencePolicy.LEGACY_VERSION。
        var legacy=reader.read(encode(assessedCandidate(quote,null,true)),"1");assertThat(legacy.state()).isEqualTo("AVAILABLE");assertThat(legacy.snapshot().assessment().scenarioPolicy()).isEqualTo(GuideScenarioEvidencePolicy.LEGACY_VERSION);
        // 验证该损坏或不可信历史只能返回不可用投影，不向客户端展示部分数据。
        unavailable(encode(assessedCandidate(quote,"UNKNOWN_VERSION",true)),"1");
    }
    // 验证旧策略标记不能让“可能适合”等不确定原文绕过当前质量复核。
    @Test void legacyLabelCannotBypassCurrentQualityRevalidationOfUncertainClaims(){
        // 准备测试要求逐字保留的原文摘录。
        String quote="本商品可能适合commute。";
        // 验证该损坏或不可信历史只能返回不可用投影，不向客户端展示部分数据。
        unavailable(encode(assessedCandidate(quote,null,true)),"1");
        // 对列表中的每个样例重复本用例校验：旧策略标记不能让“可能适合”等不确定原文绕过当前质量复核。
        for(String version:List.of(GuideScenarioEvidencePolicy.LEGACY_VERSION,GuideScenarioEvidencePolicy.VERSION))unavailable(encode(assessedCandidate(quote,version,true)),"1");
        // 准备当前历史投影、商品或证据样例，后续字段断言确认其语义。 检查结果可用性状态应等于 "AVAILABLE"。
        var p=reader.read(encode(assessedCandidate(quote,GuideScenarioEvidencePolicy.VERSION,false)),"1");assertThat(p.state()).isEqualTo("AVAILABLE");
        // 准备与来源、版本、片段、商品和引用序号绑定的持久化引用。
        var citation=new RagMessageCitation(1,1,"Source",1,1,quote,934101L);
        // 准备用于比较发送者、状态或历史投影的合成消息。
        var message=new RagMessageView("synthetic",1,ChatSenderType.ASSISTANT,"Historical text",ChatMessageStatus.COMPLETED,null,List.of(citation),p);
        // 检查已校验的历史导购计划中的结果可用性状态应等于 "AVAILABLE"。
        assertThat(message.guidePlan().state()).isEqualTo("AVAILABLE");
    }
    // 验证历史封面只保留规范公开文件路径，拒绝外链、签名参数和非法文件编号。
    @Test void canonicalPublicMediaPathsSurviveHistoryButExternalSignedOrMalformedLinksDoNot(){
        // 准备持久化计划或提案的原始序列化 JSON。
        String raw=encode(candidates());
        // 对列表中的每个样例重复本用例校验：历史封面只保留规范公开文件路径，拒绝外链、签名参数和非法文件编号。
        for(String id:List.of("1","9223372036854775807")){
            // 准备规范公开文件内容路径，不包含外链或签名查询串。 准备历史计划的可用性及恢复结果。
            String cover="/api/v1/files/"+id+"/content";var projection=reader.read(raw.replace("\"cover\":\"\"","\"cover\":\""+cover+"\""),"1");
            // 检查结果可用性状态应等于 "AVAILABLE"。 检查保持业务顺序的商品卡片中的经过公开媒体路径校验的封面地址应等于 cover。
            assertThat(projection.state()).isEqualTo("AVAILABLE");assertThat(projection.snapshot().products().getFirst().product().cover()).isEqualTo(cover);
        }
        // 对列表中的每个样例重复本用例校验：历史封面只保留规范公开文件路径，拒绝外链、签名参数和非法文件编号。
        for(String cover:List.of("https://synthetic.invalid/a","//synthetic.invalid/a","/api/v1/files/1/content?signature=synthetic","/api/v1/files/0/content","/api/v1/files/-1/content","/api/v1/files/9223372036854775808/content","/api/v1/files/../content","/api/v1/files/1%2F2/content","/api/v1/files/1/content#fragment"))unavailable(raw.replace("\"cover\":\"\"","\"cover\":\""+cover+"\""),"1");
    }
}
