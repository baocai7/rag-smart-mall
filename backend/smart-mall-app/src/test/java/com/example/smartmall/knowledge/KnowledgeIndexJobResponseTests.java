// 知识管理模块：模块边界。
package com.example.smartmall.knowledge;

// 引入 assertThat：AssertJ 结果与异常断言。
import static org.assertj.core.api.Assertions.assertThat;
// 引入 KnowledgeIndexJobResponse：对外响应结构：KnowledgeIndexJob；标识以接口约定格式输出。
import com.example.smartmall.knowledge.api.KnowledgeIndexJobResponse;
// 引入 KnowledgeIndexJobSummary：索引任务阶段、进度、重试预算、故障和时间信息。
import com.example.smartmall.knowledge.domain.KnowledgeIndexJobSummary;
// 引入 Test：JUnit 测试生命周期与场景标记。
import org.junit.jupiter.api.Test;

// 验证KnowledgeIndexJobResponse的正常路径、边界与失败保护。
class KnowledgeIndexJobResponseTests {
    // 测试 knownFailureUsesFixedPublicMessage：故障保持明确错误与可恢复状态。
    @Test void knownFailureUsesFixedPublicMessage() {
        // 计算并保存 value（待校验值）：response("DOCUMENT_PARSE_FAILED")。
        var value = response("DOCUMENT_PARSE_FAILED");
        // 检查待校验值的稳定业务错误码；要求精确等于 "DOCUMENT_PARSE_FAILED"。
        assertThat(value.errorCode()).isEqualTo("DOCUMENT_PARSE_FAILED");
        // 检查待校验值的可对外展示的错误说明；要求精确等于 "Knowledge document could not be parsed."。
        assertThat(value.errorMessage()).isEqualTo("Knowledge document could not be parsed.");
    }
    // 验证不识别的历史错误码及消息不出现在公开响应中。
    @Test void unknownStoredCodeAndMessageAreNotExposed() {
        // 计算并保存 value（待校验值）：response("INTERNAL_PROVIDER_DETAIL")。
        var value = response("INTERNAL_PROVIDER_DETAIL");
        // 检查待校验值的稳定业务错误码；要求精确等于 "KNOWLEDGE_INDEX_FAILED"。
        assertThat(value.errorCode()).isEqualTo("KNOWLEDGE_INDEX_FAILED");
        // 检查待校验值的可对外展示的错误说明；要求精确等于 "Knowledge indexing could not be completed."。
        assertThat(value.errorMessage()).isEqualTo("Knowledge indexing could not be completed.");
    }
    // 验证没有错误码的孤立历史错误消息应隐藏。
    @Test void orphanMessageWithoutCodeIsSuppressed() {
        // 计算并保存 value（待校验值）：response(null)。
        var value = response(null);
        // 检查待校验值的稳定业务错误码，下方断言限定预期状态或数据。
        assertThat(value.errorCode()).isNull();
        // 检查待校验值的可对外展示的错误说明，下方断言限定预期状态或数据。
        assertThat(value.errorMessage()).isNull();
    }
    // 把测试版本或任务样本映射为公开响应。
    private KnowledgeIndexJobResponse response(String code) {
        // 返回KnowledgeIndexJobResponse中的分页切片起始下标。
        return KnowledgeIndexJobResponse.from(new KnowledgeIndexJobSummary(1,"KB-TEST",2,"PARSE","FAILED",
                // 构造含页数、预算及内部故障消息的样本，验证公开响应会隐藏诊断。
                10,1,3,code,"private SQL and upstream credential detail",null,null,null,null));
    }
}
