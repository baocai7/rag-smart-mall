// 将本组单元测试放入 RAG 包，便于访问同包测试夹具与业务类型。
package com.example.smartmall.rag;

// 引入 AssertJ 流式断言，比较业务字段、异常与集合顺序。
import static org.assertj.core.api.Assertions.*;
// 引入本测试使用的 RAG 领域快照、证据和导购数据结构。
import com.example.smartmall.rag.domain.*;
// 引入 JSON 类型 ObjectMapper，验证序列化和严格解析契约。
import com.fasterxml.jackson.databind.ObjectMapper;
// 引入集合、UUID 与可选值工具，构造测试数据和缺失状态。
import java.util.*;
// 引入 JUnit 的 Test，用于声明测试生命周期或参数化场景。
import org.junit.jupiter.api.Test;

// 提案来源标识与旧版序列化字节兼容性测试。
class GuideProposalProvenanceTests {
    // 固定待确认提案令牌，只能用于其绑定版本。
    static final String TOKEN="00000000-0000-0000-0000-000000000001",REV="00000000-0000-0000-0000-000000000002",STAMP="a".repeat(64);
    // 保留旧提案的数据形状，作为序列化字节兼容性比较基准。
    record Legacy(String token,String expectedRevision,GuideSlots slots,String catalogFingerprint,long promptVersionId,int promptVersion,GuideStateSnapshot appliedState) { }
    // 验证旧模型提案的序列化字节保持一致，避免破坏 Lua 脚本按原值比较的 CAS。
    @Test void legacyModelProposalKeepsTheExactSerializedBytesRequiredByLuaCas()throws Exception{
        // 创建 JSON 编解码器，验证真实序列化结果而非手写替代结构。 准备旧版不含来源字段的提案，作为字节级兼容基准。
        var json=new ObjectMapper();var old=new Legacy(TOKEN,REV,GuideSlots.empty(),STAMP,8,1,null);
        // 准备当前已确认状态，用于与下一版本比较。
        var current=new GuideProposal(TOKEN,REV,GuideSlots.empty(),STAMP,8,1,null);
        // 准备持久化计划或提案的原始序列化 JSON。 检查json.writeValueAsString(current)应等于 raw，并且不包含 "proposalSource"。
        String raw=json.writeValueAsString(old);assertThat(json.writeValueAsString(current)).isEqualTo(raw).doesNotContain("proposalSource");
        // 准备从旧版原始 JSON 解码出的当前提案对象。 检查decoded.source()应等于 "MODEL_SLOT_EXTRACTION"。 检查json.writeValueAsString(decoded)应等于 raw。
        var decoded=json.readValue(raw,GuideProposal.class);assertThat(decoded.source()).isEqualTo("MODEL_SLOT_EXTRACTION");assertThat(json.writeValueAsString(decoded)).isEqualTo(raw);
    }
    // 验证显式编辑必须记录来源，且不能伪造模型提示词版本元数据。
    @Test void explicitProvenanceMustBePresentAndCannotBorrowModelMetadata()throws Exception{
        // 创建 JSON 编解码器，验证真实序列化结果而非手写替代结构。 准备来源明确为本地显式编辑且没有模型版本的提案。
        var json=new ObjectMapper();var explicit=new GuideProposal(TOKEN,REV,GuideSlots.empty(),STAMP,null,null,null,"EXPLICIT_SLOT_EDIT");
        // 检查json.readValue(json.writeValueAsString(explicit),GuideProposal.class)应等于 explicit。 检查explicit.source()应等于 "EXPLICIT_SLOT_EDIT"。
        assertThat(json.readValue(json.writeValueAsString(explicit),GuideProposal.class)).isEqualTo(explicit);assertThat(explicit.source()).isEqualTo("EXPLICIT_SLOT_EDIT");
        // 验证非法参数不能构造绑定确认令牌、修订号、目录指纹与已应用状态的提案，且异常类型为 IllegalArgumentException.class。
        assertThatThrownBy(()->new GuideProposal(TOKEN,REV,GuideSlots.empty(),STAMP,null,null,null,null)).isInstanceOf(IllegalArgumentException.class);
        // 验证非法参数不能构造绑定确认令牌、修订号、目录指纹与已应用状态的提案，且异常类型为 IllegalArgumentException.class。
        assertThatThrownBy(()->new GuideProposal(TOKEN,REV,GuideSlots.empty(),STAMP,8L,1,null,"EXPLICIT_SLOT_EDIT")).isInstanceOf(IllegalArgumentException.class);
        // 验证非法参数不能构造绑定确认令牌、修订号、目录指纹与已应用状态的提案，且异常类型为 IllegalArgumentException.class。
        assertThatThrownBy(()->new GuideProposal(TOKEN,REV,GuideSlots.empty(),STAMP,null,null,null,"UNKNOWN")).isInstanceOf(IllegalArgumentException.class);
    }
}
