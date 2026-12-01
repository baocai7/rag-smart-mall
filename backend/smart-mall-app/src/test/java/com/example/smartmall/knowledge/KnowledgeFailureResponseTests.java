// 知识管理模块：模块边界。
package com.example.smartmall.knowledge;

// 引入 *：AssertJ 结果与异常断言。
import static org.assertj.core.api.Assertions.*;
// 引入 *：知识模块共享测试与业务类型。
import com.example.smartmall.knowledge.api.*;
// 引入 *：知识模块领域模型与持久化端口。
import com.example.smartmall.knowledge.domain.*;
// 引入 KnowledgeFailureFixtures：KnowledgeFailureFixtures 提供的类型或方法支持。
import com.example.smartmall.test.KnowledgeFailureFixtures;
// 引入 Failure：Failure 提供的类型或方法支持。
import com.example.smartmall.test.KnowledgeFailureFixtures.Failure;
// 引入 ObjectMapper：严格 JSON 解析与请求字段校验。
import com.fasterxml.jackson.databind.ObjectMapper;
// 引入 LocalDateTime：UTC 时间、时长和租约截止时间计算。
import java.time.LocalDateTime;
// 引入 Stream：集合、可选值及数据校验。
import java.util.stream.Stream;
// 引入 Test：JUnit 测试生命周期与场景标记。
import org.junit.jupiter.api.Test;
// 引入 ParameterizedTest：JUnit 测试生命周期与场景标记。
import org.junit.jupiter.params.ParameterizedTest;
// 引入 MethodSource：JUnit 测试生命周期与场景标记。
import org.junit.jupiter.params.provider.MethodSource;

// 验证KnowledgeFailureResponse的正常路径、边界与失败保护。
class KnowledgeFailureResponseTests {
    // 构造允许公开映射的已知历史错误码样本。
    static Stream<Failure> known(){
        // 返回KnowledgeFailureFixtures.known().stream()。
        return KnowledgeFailureFixtures.known().stream();
    }
    // 构造必须隐藏的未知历史诊断样本。
    static Stream<Failure> unknown(){
        // 返回KnowledgeFailureFixtures.unknown().stream()。
        return KnowledgeFailureFixtures.unknown().stream();
    }
    // 使用多组输入重复验证同一业务约束。
    @ParameterizedTest(name="documented-failure[{index}]") @MethodSource("known")
    // 测试 documentedVersionAndJobFailuresUseSameFixedVocabulary：故障保持明确错误与可恢复状态。
    void documentedVersionAndJobFailuresUseSameFixedVocabulary(Failure expected){
        // 核对版本与任务响应的公开诊断，只允许完整已知错误码映射出的固定词汇。
        assertFailure(expected);
    }
    // 使用多组输入重复验证同一业务约束。
    @ParameterizedTest(name="unknown-failure[{index}]") @MethodSource("unknown")
    // 验证未知历史错误码及消息都不能从版本或任务响应透出。
    void unknownHistoricalCodeCannotEscapeThroughEitherResponse(Failure expected){
        // 核对版本与任务响应的公开诊断，只允许完整已知错误码映射出的固定词汇。
        assertFailure(expected);
    }
    // 验证只有历史消息而无错误码时，两种响应均隐藏该诊断。
    @Test void orphanDiagnosticWithoutCodeIsSuppressedOnBothResponses(){
        // 核对版本与任务响应的公开诊断，只允许完整已知错误码映射出的固定词汇。
        assertFailure(new Failure(null,null,null));
    }
    // 验证过长存储错误码不能通过截断前缀伪装成已知错误码。
    @Test void oversizedStoredCodeIsNeverTruncatedIntoRecognizedPrefix(){
        // 核对版本与任务响应的公开诊断，只允许完整已知错误码映射出的固定词汇。
        assertFailure(new Failure("DOCUMENT_PARSE_FAILED"+"x".repeat(4000),"KNOWLEDGE_INDEX_FAILED","Knowledge indexing could not be completed."));
    }
    // 验证隐藏内部诊断只影响诊断字段，不改变合法元数据与分页结果。
    @Test void metadataAndPaginationRemainIntactWhenDiagnosticsAreRedacted()throws Exception {
        // 计算并保存 now（当前 UTC 时间）：LocalDateTime.of(2026,10,29,6,0)。
        var now=LocalDateTime.of(2026,10,29,6,0);
        // 计算并保存 summary（summary）：version("KNOWLEDGE_FILE_MISMATCH",now)（版本信息、当前 UTC 时间）。
        var summary=version("KNOWLEDGE_FILE_MISMATCH",now);
        // 建立 page（页码）：固定样本或只读集合。
        var page=KnowledgeVersionPageResponse.from(new KnowledgeVersionPage(java.util.List.of(summary),19,2,5));
        // 计算并保存 value（待校验值）：页码中的本页返回条目。
        var value=page.items().getFirst();
        // 检查页码的总量；要求精确等于 19。
        assertThat(page.total()).isEqualTo(19);
        // 检查页码的页码；要求精确等于 2。
        assertThat(page.page()).isEqualTo(2);
        // 检查页码的每页条数；要求精确等于 5。
        assertThat(page.size()).isEqualTo(5);
        // 检查待校验值的记录标识；要求精确等于 "11"。
        assertThat(value.id()).isEqualTo("11");
        // 检查待校验值的知识源标识；要求精确等于 "12"。
        assertThat(value.sourceId()).isEqualTo("12");
        // 检查待校验值的知识内容版本序号；要求精确等于 3。
        assertThat(value.versionNo()).isEqualTo(3);
        // 检查待校验值的内容摘要；要求精确等于 "ab".repeat(32)。
        assertThat(value.contentHash()).isEqualTo("ab".repeat(32));
        // 检查待校验值的业务状态；要求精确等于 "FAILED"。
        assertThat(value.status()).isEqualTo("FAILED");
        // 检查待校验值的文档解析器版本标识；要求精确等于 "tika-v1"。
        assertThat(value.parserVersion()).isEqualTo("tika-v1");
        // 检查待校验值的文档页数；要求精确等于 4。
        assertThat(value.pageCount()).isEqualTo(4);
        // 检查待校验值的文档字符数；要求精确等于 100。
        assertThat(value.charCount()).isEqualTo(100);
        // 检查待校验值的知识片段数量；要求精确等于 5。
        assertThat(value.chunkCount()).isEqualTo(5);
        // 检查待校验值的发布时间；要求精确等于 当前 UTC 时间。
        assertThat(value.publishedAt()).isEqualTo(now);
        // 检查待校验值的创建时间；要求精确等于 当前 UTC 时间。
        assertThat(value.createdAt()).isEqualTo(now);
        // 检查待校验值的最近更新时间；要求精确等于 当前 UTC 时间。
        assertThat(value.updatedAt()).isEqualTo(now);
        // 建立 json（json）：JSON 解析器。
        String json=new ObjectMapper().findAndRegisterModules().writeValueAsString(page);
        // 检查json，下方断言限定预期状态或数据。
        assertThat(json).contains("\"errorCode\":\"KNOWLEDGE_FILE_MISMATCH\"").doesNotContain(KnowledgeFailureFixtures.DIAGNOSTIC,"synthetic-private","synthetic-secret");
        // 检查summary的可对外展示的错误说明；要求精确等于 KnowledgeFailureFixtures.DIAGNOSTIC。
        assertThat(summary.errorMessage()).isEqualTo(KnowledgeFailureFixtures.DIAGNOSTIC);
    }
    // 测试 assertFailure：故障保持明确错误与可恢复状态。
    void assertFailure(Failure expected){
        // 计算并保存 version（版本信息）：KnowledgeVersionResponse中的分页切片起始下标。
        var version=KnowledgeVersionResponse.from(version(expected.storedCode(),null));
        // 建立 job（job）：KnowledgeIndexJobResponse中的分页切片起始下标。
        var job=KnowledgeIndexJobResponse.from(new KnowledgeIndexJobSummary(21,"KB-FAILURE",11,"PARSE","FAILED",25,1,3,expected.storedCode(),KnowledgeFailureFixtures.DIAGNOSTIC,null,null,null,null));
        // 检查版本信息的稳定业务错误码；要求精确等于 expected.publicCode()（预期校验值）。
        assertThat(version.errorCode()).isEqualTo(expected.publicCode());
        // 检查版本信息的可对外展示的错误说明；要求精确等于 expected.publicMessage()（预期校验值）。
        assertThat(version.errorMessage()).isEqualTo(expected.publicMessage());
        // 检查job的稳定业务错误码；要求精确等于 expected.publicCode()（预期校验值）。
        assertThat(job.errorCode()).isEqualTo(expected.publicCode());
        // 检查job的可对外展示的错误说明；要求精确等于 expected.publicMessage()（预期校验值）。
        assertThat(job.errorMessage()).isEqualTo(expected.publicMessage());
    }
    // 构造带状态、时间和诊断的版本响应样本。
    KnowledgeVersionSummary version(String code,LocalDateTime now){
        // 返回内容版本状态、解析分块统计、故障和发布时间。
        return new KnowledgeVersionSummary(11,12,3,"ab".repeat(32),"FAILED","tika-v1",4,100,5,code,KnowledgeFailureFixtures.DIAGNOSTIC,now,now,now);
    }
}
