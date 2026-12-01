// 知识管理模块：模块边界。
package com.example.smartmall.knowledge;

// 引入 assertThat：AssertJ 结果与异常断言。
import static org.assertj.core.api.Assertions.assertThat;
// 引入 assertThatThrownBy：AssertJ 结果与异常断言。
import static org.assertj.core.api.Assertions.assertThatThrownBy;
// 引入 any：Mockito 依赖模拟与交互验证。
import static org.mockito.ArgumentMatchers.any;
// 引入 eq：Mockito 依赖模拟与交互验证。
import static org.mockito.ArgumentMatchers.eq;
// 引入 mock：Mockito 依赖模拟与交互验证。
import static org.mockito.Mockito.mock;
// 引入 never：Mockito 依赖模拟与交互验证。
import static org.mockito.Mockito.never;
// 引入 verify：Mockito 依赖模拟与交互验证。
import static org.mockito.Mockito.verify;
// 引入 when：Mockito 依赖模拟与交互验证。
import static org.mockito.Mockito.when;
// 引入 verifyNoMoreInteractions：Mockito 依赖模拟与交互验证。
import static org.mockito.Mockito.verifyNoMoreInteractions;

// 引入 KnowledgeParseWorkerService：仅处理持有租约任务的解析阶段，区分解析成功、不可读文档与需人工复核的结果。
import com.example.smartmall.knowledge.application.KnowledgeParseWorkerService;
// 引入 KnowledgeVersionDocumentService：优先读取内联原文，否则读取已登记私有文件，验证大小和 SHA-256 后交给解析器。
import com.example.smartmall.knowledge.application.KnowledgeVersionDocumentService;
// 引入 KnowledgeDocumentParseException：携带稳定解析错误码并保留异常原因的领域异常。
import com.example.smartmall.knowledge.domain.KnowledgeDocumentParseException;
// 引入 KnowledgeIndexJobClaim：一个 worker 领取索引任务后持有的阶段、重试次数和租约快照。
import com.example.smartmall.knowledge.domain.KnowledgeIndexJobClaim;
// 引入 KnowledgeIndexStage：定义知识索引从等待、解析、分块、向量化、写入、验证、切换别名到结束的顺序阶段。
import com.example.smartmall.knowledge.domain.KnowledgeIndexStage;
// 引入 KnowledgeParseResultRepository：定义KnowledgeParse的持久化访问契约。
import com.example.smartmall.knowledge.domain.KnowledgeParseResultRepository;
// 引入 ParsedKnowledgeDocument：解析器输出的标题、页面正文、字符统计及人工复核标记。
import com.example.smartmall.knowledge.domain.ParsedKnowledgeDocument;
// 引入 ApiException：统一业务错误与对外错误码。
import com.example.smartmall.shared.error.ApiException;
// 引入 ErrorCode：统一业务错误与对外错误码。
import com.example.smartmall.shared.error.ErrorCode;
// 引入 LocalDateTime：UTC 时间、时长和租约截止时间计算。
import java.time.LocalDateTime;
// 引入 List：集合、可选值及数据校验。
import java.util.List;
// 引入 Test：JUnit 测试生命周期与场景标记。
import org.junit.jupiter.api.Test;

// 验证仅处理持有租约任务的解析阶段，区分解析成功、不可读文档与需人工复核的结果的正常路径、边界与失败保护。
class KnowledgeParseWorkerServiceTests {

    // 创建 documents 的模拟依赖，用于限定外部交互和故障。
    private final KnowledgeVersionDocumentService documents = mock(KnowledgeVersionDocumentService.class);
    // 创建 repository 的模拟依赖，用于限定外部交互和故障。
    private final KnowledgeParseResultRepository repository = mock(KnowledgeParseResultRepository.class);
    // 建立 service（当前接口依赖的业务服务）：KnowledgeParseWorkerService 数据。
    private final KnowledgeParseWorkerService service = new KnowledgeParseWorkerService(documents, repository);

    // 标记独立业务场景测试。
    @Test
    // 验证解析成功只推进到 SPLIT 阶段，不直接发布或索引完成。
    void successfulParseAdvancesOnlyToSplit() {
        // 模拟 只有任务仍被当前 worker 租约持有时才同步标记任务和版本进入解析；本场景返回 成立。
        when(repository.markParsing(eq(11L), eq(22L), eq("worker-a"), any())).thenReturn(true);
        // 模拟 优先解析内联原文，否则校验并解析已登记的私有文件。
        when(documents.parseVersion(22L)).thenReturn(new ParsedKnowledgeDocument("Guide",
                // 使用 List 的 of 处理当前参数，结果用于本段业务约束校验。
                List.of(new ParsedKnowledgeDocument.ParsedPage(1, "Guide text")), 10));
        // 模拟 保存解析器版本及页数字符数，任务推进到分块阶段。
        when(repository.recordSuccess(eq(11L), eq(22L), eq("worker-a"),
                // 使用精确值或类型匹配器限定模拟依赖的文件身份、内容与调用参数。
                eq("tika-pdfbox-v1"), eq(1), eq(10), any())).thenReturn(true);

        // 检查在有效领取凭据下处理当前 worker 对应的知识索引阶段，下方断言限定预期状态或数据。
        assertThat(service.process(claim(KnowledgeIndexStage.PENDING), "worker-a").versionStatus())
                // 断言实际值精确等于 "INDEXING"。
                .isEqualTo("INDEXING");
        // 确认绝不调用：在有效 worker 租约保护下保存固定解析失败码和说明。
        verify(repository, never()).recordFailure(any(Long.class), any(Long.class), any(), any(), any(), any());
    }

    // 标记独立业务场景测试。
    @Test
    // 验证没有可提取文字的 PDF 被记为待人工复核。
    void textlessPdfEndsInReview() {
        // 模拟 只有任务仍被当前 worker 租约持有时才同步标记任务和版本进入解析；本场景返回 成立。
        when(repository.markParsing(eq(11L), eq(22L), eq("worker-a"), any())).thenReturn(true);
        // 模拟 优先解析内联原文，否则校验并解析已登记的私有文件。
        when(documents.parseVersion(22L)).thenReturn(new ParsedKnowledgeDocument("",
                // 使用 List 的 of 处理当前参数，结果用于本段业务约束校验。
                List.of(new ParsedKnowledgeDocument.ParsedPage(1, "")), 0, true));
        // 模拟 保存解析统计并把无法自动提取正文的文档标记为需人工复核。
        when(repository.recordNeedsReview(eq(11L), eq(22L), eq("worker-a"),
                // 使用精确值或类型匹配器限定模拟依赖的文件身份、内容与调用参数。
                eq("DOCUMENT_NEEDS_REVIEW"), any(), eq("tika-pdfbox-v1"),
                // 使用精确值或类型匹配器限定模拟依赖的文件身份、内容与调用参数。
                eq(1), eq(0), any())).thenReturn(true);

        // 检查在有效领取凭据下处理当前 worker 对应的知识索引阶段，下方断言限定预期状态或数据。
        assertThat(service.process(claim(KnowledgeIndexStage.PARSE), "worker-a").versionStatus())
                // 断言实际值精确等于 "NEEDS_REVIEW"。
                .isEqualTo("NEEDS_REVIEW");
        // 确认绝不调用：保存解析器版本及页数字符数，任务推进到分块阶段。
        verify(repository, never()).recordSuccess(any(Long.class), any(Long.class), any(), any(),
                // 使用精确值或类型匹配器限定模拟依赖的文件身份、内容与调用参数。
                any(Integer.class), any(Integer.class), any());
    }

    // 标记独立业务场景测试。
    @Test
    // 测试 parseFailureRecordsStableError：故障保持明确错误与可恢复状态。
    void parseFailureRecordsStableError() {
        // 模拟 只有任务仍被当前 worker 租约持有时才同步标记任务和版本进入解析；本场景返回 成立。
        when(repository.markParsing(eq(11L), eq(22L), eq("worker-a"), any())).thenReturn(true);
        // 模拟 优先解析内联原文，否则校验并解析已登记的私有文件。
        when(documents.parseVersion(22L)).thenThrow(new KnowledgeDocumentParseException(
                // 为当前构造或调用提供解析后的文档、知识正文、文件数据、规范化后的类型。
                "DOCUMENT_TYPE_MISMATCH", "Knowledge document content does not match its file type."));
        // 模拟 在有效 worker 租约保护下保存固定解析失败码和说明。
        when(repository.recordFailure(eq(11L), eq(22L), eq("worker-a"),
                // 使用精确值或类型匹配器限定模拟依赖的文件身份、内容与调用参数。
                eq("DOCUMENT_TYPE_MISMATCH"), any(), any())).thenReturn(true);

        // 检查在有效领取凭据下处理当前 worker 对应的知识索引阶段，下方断言限定预期状态或数据。
        assertThat(service.process(claim(KnowledgeIndexStage.PARSE), "worker-a").versionStatus())
                // 断言实际值精确等于 "FAILED"。
                .isEqualTo("FAILED");
    }

    // 标记独立业务场景测试。
    @Test
    // 测试 storageOutageIsPropagatedForBoundedDependencyRetry：外部依赖故障不会变成空结果或成功。
    void storageOutageIsPropagatedForBoundedDependencyRetry() {
        // 模拟 只有任务仍被当前 worker 租约持有时才同步标记任务和版本进入解析；本场景返回 成立。
        when(repository.markParsing(eq(11L), eq(22L), eq("worker-a"), any())).thenReturn(true);
        // 建立 failure（捕获的失败）：统一业务异常。
        var failure = new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE, "private-provider-diagnostic");
        // 模拟 优先解析内联原文，否则校验并解析已登记的私有文件；本场景注入依赖失败。
        when(documents.parseVersion(22L)).thenThrow(failure);

        // 执行应失败的业务动作，断言其异常类型和稳定错误分类。
        assertThatThrownBy(() -> service.process(claim(KnowledgeIndexStage.PARSE), "worker-a"))
                // 断言返回原始对象，避免替换已经核实的结果 捕获的失败。
                .isSameAs(failure);
        // 确认发生预期调用：只有任务仍被当前 worker 租约持有时才同步标记任务和版本进入解析。
        verify(repository).markParsing(eq(11L), eq(22L), eq("worker-a"), any());
        // 确认被保护的依赖没有额外调用，失败路径不得产生后续副作用。
        verifyNoMoreInteractions(repository);
    }

    // 标记独立业务场景测试。
    @Test
    // 测试 lostLeaseCannotWriteParseResult：租约失效时不得继续写入任务结果。
    void lostLeaseCannotWriteParseResult() {
        // 模拟 只有任务仍被当前 worker 租约持有时才同步标记任务和版本进入解析；本场景返回 成立。
        when(repository.markParsing(eq(11L), eq(22L), eq("worker-a"), any())).thenReturn(true);
        // 模拟 优先解析内联原文，否则校验并解析已登记的私有文件。
        when(documents.parseVersion(22L)).thenReturn(new ParsedKnowledgeDocument("Guide",
                // 使用 List 的 of 处理当前参数，结果用于本段业务约束校验。
                List.of(new ParsedKnowledgeDocument.ParsedPage(null, "text")), 4));

        // 执行应失败的业务动作，断言其异常类型和稳定错误分类。
        assertThatThrownBy(() -> service.process(claim(KnowledgeIndexStage.PARSE), "worker-a"))
                // 断言异常或对象类型为 ApiException.class。
                .isInstanceOf(ApiException.class)
                // 对返回对象执行更细的业务断言 error -> assertThat(((ApiException) error).errorCode(（稳定失败分类、稳定业务错误码）。
                .satisfies(error -> assertThat(((ApiException) error).errorCode())
                        // 断言实际值精确等于 ErrorCode.STATE_CONFLICT。
                        .isEqualTo(ErrorCode.STATE_CONFLICT));
        // 确认绝不调用：在有效 worker 租约保护下保存固定解析失败码和说明。
        verify(repository, never()).recordFailure(any(Long.class), any(Long.class), any(), any(), any(), any());
    }

    // 标记独立业务场景测试。
    @Test
    // 测试 claimWithoutLeaseCannotReadObject：租约领取、失效与旧持有者隔离符合约定。
    void claimWithoutLeaseCannotReadObject() {
        // 执行应失败的业务动作，断言其异常类型和稳定错误分类。
        assertThatThrownBy(() -> service.process(claim(KnowledgeIndexStage.PENDING), "worker-a"))
                // 断言异常或对象类型为 ApiException.class。
                .isInstanceOf(ApiException.class)
                // 对返回对象执行更细的业务断言 error -> assertThat(((ApiException) error).errorCode(（稳定失败分类、稳定业务错误码）。
                .satisfies(error -> assertThat(((ApiException) error).errorCode())
                        // 断言实际值精确等于 ErrorCode.STATE_CONFLICT。
                        .isEqualTo(ErrorCode.STATE_CONFLICT));
        // 确认绝不调用：优先解析内联原文，否则校验并解析已登记的私有文件。
        verify(documents, never()).parseVersion(22L);
    }

    // 校验领取条件后取得唯一、有限有效期的处理租约。
    private KnowledgeIndexJobClaim claim(KnowledgeIndexStage stage) {
        // 返回一个 worker 领取索引任务后持有的阶段、重试次数和租约快照。
        return new KnowledgeIndexJobClaim(11L, "KB-11", 22L, stage, 0,
                // 传入LocalDateTime的当前 UTC 时间，供当前对象映射或边界校验使用。
                LocalDateTime.now().plusSeconds(60));
    }
}
