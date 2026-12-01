// 将本组单元测试放入 RAG 包，便于访问同包测试夹具与业务类型。
package com.example.smartmall.rag;

// 引入 AssertJ 流式断言，比较业务字段、异常与集合顺序。
import static org.assertj.core.api.Assertions.*;
// 引入 *，供当前测试构造依赖、输入或读取结果。
import static com.example.smartmall.test.GuideSlotProposalFixtures.*;
// 引入被测 RAG 协作者或数据模型 GuideSlotProposalParser。
import com.example.smartmall.rag.application.GuideSlotProposalParser;
// 引入 JSON 类型 ObjectMapper，验证序列化和严格解析契约。
import com.fasterxml.jackson.databind.ObjectMapper;
// 引入集合或工具类型 List，构造有界测试输入与结果。
import java.util.List;
// 引入 JUnit 的 Test，用于声明测试生命周期或参数化场景。
import org.junit.jupiter.api.Test;

// 模型槽位 JSON 的严格结构、金额精度与原文一致性测试。
class GuideSlotProposalParserTests {
    // 创建严格槽位 JSON 解析器，拒绝额外字段及无原文依据的数值，注入当前测试的模拟协作者。
    final GuideSlotProposalParser parser=new GuideSlotProposalParser(new ObjectMapper());
    // 验证参数 output 相对用户 message 不合法时，解析器抛出统一且不泄露模型正文的异常。 参数：output 表示模型生成的待校验 JSON 文本；message 表示本次用户消息原文。
    void rejected(String output,String message){assertThatThrownBy(()->parser.parse(output,message)).isInstanceOf(IllegalArgumentException.class).hasMessage("Guide slot proposal is invalid.");}
    // 验证解析器只提取原文字面标签和准确人民币金额，不让模型直接生成目录编号。
    @Test void acceptsLiteralLabelsAndExactRmbBoundsWithoutProducingCatalogIds(){
        // 准备绑定修订号、令牌和目录指纹的待确认提案。
        var proposal=parser.parse(VALID,MESSAGE);
        // 检查proposal.category().value()应等于 "耳机"。 检查proposal.budget().min()应按数值等于 "80"。
        assertThat(proposal.category().value()).isEqualTo("耳机");assertThat(proposal.budget().min()).isEqualByComparingTo("80");
        // 检查proposal.budget().max()应按数值等于 "120"。 检查已确认规格约束应等于 "颜色"。
        assertThat(proposal.budget().max()).isEqualByComparingTo("120");assertThat(proposal.specs().getFirst().name()).isEqualTo("颜色");
        // 检查已确认排除品牌应等于 "品牌A"。
        assertThat(proposal.excludeBrands().getFirst().value()).isEqualTo("品牌A");
        // 验证当前代码中的非法输入或失败调用必须抛出异常，且异常类型为 UnsupportedOperationException.class。
        assertThatThrownBy(()->proposal.specs().clear()).isInstanceOf(UnsupportedOperationException.class);
        // 检查严格解析模型槽位 JSON 并核对当前消息原文后的结果应按数值等于 "120"。
        assertThat(parser.parse(VALID.replace("80到120元","80-120元"),MESSAGE.replace("80到120元","80-120元")).budget().max()).isEqualByComparingTo("120");
    }
    // 验证额外字段、重复键、尾随内容、Markdown 包装和不完整结构均被严格拒绝。
    @Test void rejectsUnknownFieldsDuplicatesTrailingDataMarkdownAndIncompleteShape(){
        // 对列表中的每个样例重复本用例校验：额外字段、重复键、尾随内容、Markdown 包装和不完整结构均被严格拒绝。
        for(String output:List.of(VALID.replace("\"category\":","\"categoryId\":\"7\",\"category\":"),
                // 把这一非法模型输出与原始消息交给拒绝断言，禁止解析出可应用偏好。
                VALID.replace("\"min\":80","\"min\":1,\"min\":80"),VALID+" {}","```json\n"+VALID+"\n```","{}","[]")) rejected(output,MESSAGE);
    }
    // 验证槽位值、规格名及引用依据必须能在当前用户消息中找到。
    @Test void rejectsUnsupportedOrInventedSourceQuotesAndSpecLabels(){
        // 把这一非法模型输出与原始消息交给拒绝断言，禁止解析出可应用偏好。
        rejected(VALID.replace("\"value\":\"耳机\"","\"value\":\"手机\""),MESSAGE);
        // 把这一非法模型输出与原始消息交给拒绝断言，禁止解析出可应用偏好。
        rejected(VALID,MESSAGE.replace("通勤","旅行"));
        // 把这一非法模型输出与原始消息交给拒绝断言，禁止解析出可应用偏好。
        rejected(VALID.replace("\"name\":\"颜色\"","\"name\":\"尺寸\""),MESSAGE);
        // 把这一非法模型输出与原始消息交给拒绝断言，禁止解析出可应用偏好。
        rejected(VALID.replace("不要品牌A","历史说过品牌A"),MESSAGE);
    }
    // 验证不接受模型改写金额、字符串数值、精度超界、外币换算或负预算。
    @Test void rejectsInventedNumericBoundsCurrencyConversionCoercionAndNegativeAmounts(){
        // 把这一非法模型输出与原始消息交给拒绝断言，禁止解析出可应用偏好。
        rejected(VALID.replace("\"min\":80","\"min\":79"),MESSAGE);
        // 把这一非法模型输出与原始消息交给拒绝断言，禁止解析出可应用偏好。
        rejected(VALID.replace("\"min\":80","\"min\":\"80\""),MESSAGE);
        // 把这一非法模型输出与原始消息交给拒绝断言，禁止解析出可应用偏好。
        rejected(VALID.replace("\"max\":120","\"max\":120.001"),MESSAGE);
        // 把这一非法模型输出与原始消息交给拒绝断言，禁止解析出可应用偏好。
        rejected(VALID.replace("80到120元","80到120美元"),MESSAGE.replace("80到120元","80到120美元"));
        // 把这一非法模型输出与原始消息交给拒绝断言，禁止解析出可应用偏好。
        rejected(VALID.replace("\"min\":80","\"min\":12").replace("80到120元","1200元"),MESSAGE.replace("80到120元","1200元"));
        // 准备包含负预算原文的模型输出样例。
        String negative=EMPTY.replace("\"budget\":null","\"budget\":{\"min\":null,\"max\":120,\"quote\":\"预算-120元\"}");
        // 把这一非法模型输出与原始消息交给拒绝断言，禁止解析出可应用偏好。
        rejected(negative,"预算-120元");
        // 把这一非法模型输出与原始消息交给拒绝断言，禁止解析出可应用偏好。
        rejected(negative.replace("-120元","−120元"),"预算−120元");
    }
    // 验证输出长度、集合大小、重复标签及用户消息长度均有边界。
    @Test void boundsPayloadCollectionsAndRepeatedLabels(){
        // 把这一非法模型输出与原始消息交给拒绝断言，禁止解析出可应用偏好。
        rejected("x".repeat(12001),MESSAGE);
        // 准备包含重复规格标签的非法模型 JSON。
        String duplicate=VALID.replace("{\"name\":\"颜色\",\"value\":\"黑色\",\"quote\":\"颜色黑色\"}",
                "{\"name\":\"颜色\",\"value\":\"黑色\",\"quote\":\"颜色黑色\"},{\"name\":\"颜色\",\"value\":\"黑色\",\"quote\":\"颜色黑色\"}");
        // 把这一非法模型输出与原始消息交给拒绝断言，禁止解析出可应用偏好。
        rejected(duplicate,MESSAGE);
        // 准备用来构造超量排除品牌列表的单个合法品牌项。
        String brand="{\"value\":\"品牌A\",\"quote\":\"不要品牌A\"}";
        // 把这一非法模型输出与原始消息交给拒绝断言，禁止解析出可应用偏好。
        rejected(EMPTY.replace("\"excludeBrands\":[]","\"excludeBrands\":["+String.join(",",java.util.Collections.nCopies(11,brand))+"]"),MESSAGE);
        // 把这一非法模型输出与原始消息交给拒绝断言，禁止解析出可应用偏好。
        rejected(VALID,"x".repeat(2001));
    }
    // 验证用户没有明确偏好时返回空提案，不填入任何默认分类或预算。
    @Test void explicitEmptyProposalRemainsEmptyAndCannotInventDefaults(){
        // 保存 empty：严格解析模型槽位 JSON 并核对当前消息原文，供后续比较真实结果。 检查empty.empty()应为真。 检查empty.category()应为空。 检查empty.budget()应为空。
        var empty=parser.parse(EMPTY,"你好");assertThat(empty.empty()).isTrue();assertThat(empty.category()).isNull();assertThat(empty.budget()).isNull();
    }
}
