// 将本组单元测试放入 RAG 包，便于访问同包测试夹具与业务类型。
package com.example.smartmall.rag;

// 引入 AssertJ 流式断言，比较业务字段、异常与集合顺序。
import static org.assertj.core.api.Assertions.*;
// 引入被测 RAG 协作者或数据模型 *。
import com.example.smartmall.rag.application.*;
// 引入本测试使用的 RAG 领域快照、证据和导购数据结构。
import com.example.smartmall.rag.domain.*;
// 引入集合、UUID 与可选值工具，构造测试数据和缺失状态。
import java.util.*;
// 引入集合或工具类型 IntStream，构造有界测试输入与结果。
import java.util.stream.IntStream;
// 引入 JUnit 的 Test，用于声明测试生命周期或参数化场景。
import org.junit.jupiter.api.Test;

// 知识证据条数、排序窗口与提示词总预算的边界测试。
class AnswerCitationPolicyTests {
    // 生成十二条按 RRF 排名连续递增且语义分数达标的合成证据，用于测试窗口和引用上限。
    List<KnowledgeEvidenceService.Candidate> candidates(){return IntStream.rangeClosed(1,12).mapToObj(n->new KnowledgeEvidenceService.Candidate("1","2","2:"+n,1,1,"a".repeat(64),"Synthetic "+n,.99-n*.005,true,n)).toList();}
    // 验证证据与提示词都允许十条引用，超过十条必须拒绝。
    @Test void tenEvidenceAndPromptEntriesAreSupportedButElevenIsRejected(){
        // 记录 result 对应的实际业务结果，供后续检查状态、内容与副作用。 检查通过证据策略的片段应数量为 10。
        var result=new KnowledgeEvidenceService().evaluate(candidates(),1,.72,10,500);assertThat(result.selected()).hasSize(10);
        // 准备通过证据门槛后供提示词注入的候选片段。
        var promptCandidates=result.selected().stream().map(c->new EvidencePolicy.Candidate(c.sourceId(),c.versionId(),c.chunkId(),c.pageFrom(),c.pageTo(),c.contentHash(),c.quote(),c.score(),c.activeAndVerified())).toList();
        // 检查注入提示词的证据数量应等于 10。
        assertThat(new RagPromptAssembler().assemble("Synthetic question",promptCandidates,List.of(),null).evidenceCount()).isEqualTo(10);
        // 验证非法参数不能构造领域类型 KnowledgeEvidenceService，且异常类型为 IllegalArgumentException.class。
        assertThatThrownBy(()->new KnowledgeEvidenceService().evaluate(candidates(),1,.72,11,500)).isInstanceOf(IllegalArgumentException.class);
        // 准备故意超过十条引用上限的候选集合。 验证非法参数不能构造领域类型 RagPromptAssembler，且异常类型为 IllegalArgumentException.class。
        var eleven=new ArrayList<>(promptCandidates);eleven.add(promptCandidates.getFirst());assertThatThrownBy(()->new RagPromptAssembler().assemble("Synthetic",eleven,List.of(),null)).isInstanceOf(IllegalArgumentException.class);
    }
    // 验证先截取排序窗口再判断得分，窗口外高分证据不能顶替窗口内弱证据。
    @Test void windowIsCappedBeforeThresholdAndStrongLowerRankCannotDisplaceIt(){
        // 准备用于比较篡改或重放前后行为的原始数据。 准备固定排序窗口的可修改副本，用于降低首条证据得分。 准备第一次结果或首次注册的取消回调计数。 更新本测试共享状态，用于驱动或观察回调执行后的结果。
        var original=candidates();var window=new ArrayList<>(original);var first=original.getFirst();window.set(0,new KnowledgeEvidenceService.Candidate(first.sourceId(),first.versionId(),first.chunkId(),1,1,first.contentHash(),first.quote(),.71,true,1));
        // 记录 result 对应的实际业务结果，供后续检查状态、内容与副作用。 检查事件或证据决策类型应等于 KnowledgeEvidenceService.DecisionType.CLARIFY。 检查通过证据策略的片段应为空集合。
        var result=new KnowledgeEvidenceService().evaluate(window,1,.72,1,500);assertThat(result.type()).isEqualTo(KnowledgeEvidenceService.DecisionType.CLARIFY);assertThat(result.selected()).isEmpty();
    }
    // 验证增加引用条数后仍受提示词总长度预算约束。
    @Test void aLargerEvidenceCeilingDoesNotRelaxTheTotalPromptBudget(){
        // 准备达到单条摘录长度上限的证据集合。
        var quotes=candidates().subList(0,10).stream().map(c->new EvidencePolicy.Candidate(c.sourceId(),c.versionId(),c.chunkId(),1,1,c.contentHash(),"x".repeat(500),.9,true)).toList();
        // 准备接近总上下文预算的已批准提示词版本。
        var large=new RagPromptVersion(1L,RagPromptVersion.SHOPPING_RAG_TEMPLATE,1,"x".repeat(12000));
        // 验证非法参数不能构造领域类型 RagPromptAssembler，且异常类型为 IllegalArgumentException.class，并且错误文本包含 "budget"。
        assertThatThrownBy(()->new RagPromptAssembler().assemble("x".repeat(4000),quotes,List.of(),"x".repeat(2000),large)).isInstanceOf(IllegalArgumentException.class).hasMessageContaining("budget");
    }
}
