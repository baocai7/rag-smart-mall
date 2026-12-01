// 将本组单元测试放入 RAG 包，便于访问同包测试夹具与业务类型。
package com.example.smartmall.rag;

// 引入 AssertJ 流式断言，比较业务字段、异常与集合顺序。
import static org.assertj.core.api.Assertions.*;
// 引入本测试使用的 RAG 领域快照、证据和导购数据结构。
import com.example.smartmall.rag.domain.*;
// 引入 JSON 类型 *，验证序列化和严格解析契约。
import com.fasterxml.jackson.databind.*;
// 引入 BigDecimal，供当前测试构造依赖、输入或读取结果。
import java.math.BigDecimal;
// 引入 *，供当前测试构造依赖、输入或读取结果。
import java.nio.file.*;
// 引入 MessageDigest，供当前测试构造依赖、输入或读取结果。
import java.security.MessageDigest;
// 引入集合、UUID 与可选值工具，构造测试数据和缺失状态。
import java.util.*;
// 引入 JUnit 的 Test，用于声明测试生命周期或参数化场景。
import org.junit.jupiter.api.Test;

/** Synthetic policy reference corpus, never an independent natural-language quality benchmark. */
// 场景证据规则在参考语料上的质量回归测试。
class GuideScenarioQualityTests {
    // 使用参考语料验证不确定或描述其他主体的句子不能提升为商品场景证据。
    @Test void referenceCorpusMustNotPromoteUncertainOrForeignStatementsToScenarioEvidence()throws Exception{
        // 创建 JSON 编解码器，验证真实序列化结果而非手写替代结构。 准备持久化计划或提案的原始序列化 JSON。
        var json=new ObjectMapper();byte[] raw;
        // 读取打包的合成参考语料，确认资源存在并保存原始字节以计算报告摘要；关闭资源由 try-with-resources 自动完成。 重新安排当前测试变量，构造下一组输入或比对基准。
        try(var input=getClass().getResourceAsStream("/rag/guide-scenario-quality-v1.json")){assertThat(input).isNotNull();raw=input.readAllBytes();}
        // 准备场景证据质量参考语料，而非实时供应商返回。 准备参考语料经过场景规则判定后的统计或结果。 准备参考语料要求覆盖的句式类别集合。 准备已出现的参考语料编号集合，用于拒绝重复测试样例。
        var dataset=json.readTree(raw);var results=new ArrayList<Map<String,Object>>();var families=new TreeMap<String,Integer>();var ids=new HashSet<String>();
        // 准备参考语料被正确识别为肯定场景证据的数量；tn、fp、fn 分别累计正确拒绝、错误放行与错误拒绝。
        int tp=0,tn=0,fp=0,fn=0;
        // 对列表中的每个样例重复本用例校验：使用参考语料验证不确定或描述其他主体的句子不能提升为商品场景证据。
        for(var c:dataset.path("cases")){
            // 取出参考语料的唯一案例编号，并断言该编号此前未出现。 检查ids.add(id)应为真。
            String id=c.path("id").asText();assertThat(ids.add(id)).as(id).isTrue();
            // 读取语料标注的句式类别、场景和预期可用性，并累计该类别样例数。
            String family=c.path("family").asText(),scenario=c.path("scenario").asText(),expected=c.path("expectedState").asText();families.merge(family,1,Integer::sum);
            // 检查本用例要求返回的完整业务基准；接下来的断言核对精确值、顺序或可用性。 检查实际传输 JSON 中的指定业务字段；接下来的断言核对精确值、顺序或可用性。
            assertThat(expected).isIn("AVAILABLE","UNAVAILABLE");assertThat(c.path("rationale").asText()).isNotBlank();
            // 语料没有摘录时标记无证据；有摘录时建立可引用原文，交给场景规则重新判断。
            var evidence=c.path("quote").isNull()?new GuidePlanSnapshot.Recommendation("UNAVAILABLE","NO_PRODUCT_EVIDENCE",null,null)
                    :new GuidePlanSnapshot.Recommendation("AVAILABLE","EXACT_PRODUCT_QUOTE",c.path("quote").asText(),1);
            // 准备带默认 SKU 及匹配金额的商品卡片。
            var product=new GuidePlanSnapshot.Product(new GuidePlanSnapshot.Card("9","Synthetic headphones","Allowed","","7","Synthetic","","91"),new BigDecimal("100"),evidence);
            // 准备当前原文实际被规则判为是否可用。
            var actual=GuideAssessmentSnapshot.ScenarioMatch.evaluate(product,scenario);
            // 分别记录语料预期是否可用和规则实际是否接受，用于计算混淆矩阵。
            boolean positive="AVAILABLE".equals(expected),accepted="AVAILABLE".equals(actual.state());
            // 按标注与实际判断分别累计真阳性、假阴性、假阳性和真阴性。 按当前输入或状态选择本场景需要的分支，构造对应的成功或拒绝条件。
            if(positive){if(accepted)tp++;else fn++;}else{if(accepted)fp++;else tn++;}
            // 记录本案例编号、句式、预期、实际原因及是否一致，供质量门禁报告追溯。
            results.add(Map.of("id",id,"family",family,"expectedState",expected,"actualState",actual.state(),"actualReason",actual.reason(),"matches",expected.equals(actual.state())));
        }
        // 按门禁输出配置选择报告路径，并创建报告所需父目录；本次仅加注释，不运行此写文件测试。
        Path output=Path.of(System.getProperty("smartmall.gate.guide-scenario-quality-output","target/gates/guide-scenario-quality.json"));Files.createDirectories(output.toAbsolutePath().getParent());
        // 将规则版本、语料摘要、逐例结果及混淆矩阵写成格式化质量报告；这是测试本身已有的输出行为。
        json.writerWithDefaultPrettyPrinter().writeValue(output.toFile(),Map.of("policyVersion",GuideScenarioEvidencePolicy.VERSION,"datasetVersion",dataset.path("datasetVersion").asText(),"datasetSha256",HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(raw)),
                "scope",dataset.path("annotationScope").asText(),"cases",results,"families",families,"metrics",Map.of("total",results.size(),"truePositive",tp,"trueNegative",tn,"falsePositive",fp,"falseNegative",fn)));
        // 要求错误放行数为零，失败时列出与标注不一致的案例编号。
        assertThat(fp).as("Unsupported positive claims: %s",results.stream().filter(c->!Boolean.TRUE.equals(c.get("matches"))).map(c->c.get("id")).toList()).isZero();
        // 要求错误拒绝数为零，确保明确肯定的参考样例仍能被接受。
        assertThat(fn).as("Explicit positive reference statements must remain available").isZero();
    }
}
