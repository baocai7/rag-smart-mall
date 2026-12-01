// 知识管理模块：模块边界。
package com.example.smartmall.knowledge;

// 引入 assertThat：AssertJ 结果与异常断言。
import static org.assertj.core.api.Assertions.assertThat;
// 引入 assertThatThrownBy：AssertJ 结果与异常断言。
import static org.assertj.core.api.Assertions.assertThatThrownBy;
// 引入 mock：Mockito 依赖模拟与交互验证。
import static org.mockito.Mockito.mock;
// 引入 never：Mockito 依赖模拟与交互验证。
import static org.mockito.Mockito.never;
// 引入 verify：Mockito 依赖模拟与交互验证。
import static org.mockito.Mockito.verify;
// 引入 verifyNoInteractions：Mockito 依赖模拟与交互验证。
import static org.mockito.Mockito.verifyNoInteractions;
// 引入 when：Mockito 依赖模拟与交互验证。
import static org.mockito.Mockito.when;

// 引入 KnowledgeChunkPreviewService：读取并校验版本原文，按页返回有限分块预览；需人工复核的文档不暴露片段正文。
import com.example.smartmall.knowledge.application.KnowledgeChunkPreviewService;
// 引入 KnowledgeChunkingService：逐页规范化正文，以估算 800 token 为目标并保留约 120 token 重叠，生成带页码和摘要的稳定片段。
import com.example.smartmall.knowledge.application.KnowledgeChunkingService;
// 引入 KnowledgeVersionDocumentService：优先读取内联原文，否则读取已登记私有文件，验证大小和 SHA-256 后交给解析器。
import com.example.smartmall.knowledge.application.KnowledgeVersionDocumentService;
// 引入 KnowledgeChunk：含原始页码、正文和摘要的分块结果。
import com.example.smartmall.knowledge.domain.KnowledgeChunk;
// 引入 KnowledgeDocumentParseException：携带稳定解析错误码并保留异常原因的领域异常。
import com.example.smartmall.knowledge.domain.KnowledgeDocumentParseException;
// 引入 ParsedKnowledgeDocument：解析器输出的标题、页面正文、字符统计及人工复核标记。
import com.example.smartmall.knowledge.domain.ParsedKnowledgeDocument;
// 引入 ApiException：统一业务错误与对外错误码。
import com.example.smartmall.shared.error.ApiException;
// 引入 ErrorCode：统一业务错误与对外错误码。
import com.example.smartmall.shared.error.ErrorCode;
// 引入 List：集合、可选值及数据校验。
import java.util.List;
// 引入 Test：JUnit 测试生命周期与场景标记。
import org.junit.jupiter.api.Test;
// 引入 BeforeEach：JUnit 测试生命周期与场景标记。
import org.junit.jupiter.api.BeforeEach;
// 引入 ParameterizedTest：JUnit 测试生命周期与场景标记。
import org.junit.jupiter.params.ParameterizedTest;
// 引入 ValueSource：JUnit 测试生命周期与场景标记。
import org.junit.jupiter.params.provider.ValueSource;
// 引入 *：Mockito 依赖模拟与交互验证。
import static org.mockito.ArgumentMatchers.*;
// 引入 KnowledgeManagementAuthorization：以当前登录用户和数据库实时有效角色判定知识管理权限，并在操作完成前重新校验同一身份。
import com.example.smartmall.knowledge.application.KnowledgeManagementAuthorization;

// 验证读取并校验版本原文，按页返回有限分块预览；需人工复核的文档不暴露片段正文的正常路径、边界与失败保护。
class KnowledgeChunkPreviewServiceTests {

    // 创建 documents 的模拟依赖，用于限定外部交互和故障。
    private final KnowledgeVersionDocumentService documents = mock(KnowledgeVersionDocumentService.class);
    // 创建 chunking 的模拟依赖，用于限定外部交互和故障。
    private final KnowledgeChunkingService chunking = mock(KnowledgeChunkingService.class);
    // 创建 authorization 的模拟依赖，用于限定外部交互和故障。
    private final KnowledgeManagementAuthorization authorization=mock(KnowledgeManagementAuthorization.class);
    // 建立 actor（当前操作身份）：Manager 数据。
    private final KnowledgeManagementAuthorization.Manager actor=new KnowledgeManagementAuthorization.Manager(7,"PRODUCT_OPERATOR");
    // 保存当前接口依赖的业务服务供当前对象复用。
    private final KnowledgeChunkPreviewService service =
            // 提供当前测试或业务映射需要的具体数据样本：KnowledgeChunkPreviewService 数据。
            new KnowledgeChunkPreviewService(documents, chunking, authorization);

    // 测试 authority：当前有效授权必须优先于旧身份快照。
    @BeforeEach void authority(){
        // 模拟 读取当前登录用户的数据库知识管理角色，拒绝缓存权限冒充有效授权；本场景返回 当前操作身份。
        when(authorization.requireManager()).thenReturn(actor);
        // 模拟 重新确认操作身份与当前有效权限，阻止撤权后返回数据或提交成功；本场景返回 当前操作身份。
        when(authorization.recheck(actor)).thenReturn(actor);
    }

    // 标记独立业务场景测试。
    @Test
    // 测试 returnsBoundedPagedChunkPreview：查询或后台处理数量始终有界。
    void returnsBoundedPagedChunkPreview() {
        // 建立 document（解析后的文档）：解析器输出的标题、页面正文、字符统计及人工复核标记。
        ParsedKnowledgeDocument document = new ParsedKnowledgeDocument("Guide",
                // 使用 List 的 of 处理当前参数，结果用于本段业务约束校验。
                List.of(new ParsedKnowledgeDocument.ParsedPage(1, "text")), 4);
        // 计算并保存 chunks（含原始页码、正文和摘要的分块结果查询结果集合）：固定样本或只读集合。
        List<KnowledgeChunk> chunks = List.of(
                // 提供当前测试或业务映射需要的具体数据样本：含原始页码、正文和摘要的分块结果。
                new KnowledgeChunk(1, 1, "one", "a".repeat(64)),
                // 提供当前测试或业务映射需要的具体数据样本：含原始页码、正文和摘要的分块结果。
                new KnowledgeChunk(2, 1, "two", "b".repeat(64)),
                // 提供当前测试或业务映射需要的具体数据样本：含原始页码、正文和摘要的分块结果。
                new KnowledgeChunk(3, 1, "three", "c".repeat(64)));
        // 模拟 优先解析内联原文，否则校验并解析已登记的私有文件；本场景返回 解析后的文档。
        when(documents.parseVersion(22L)).thenReturn(document);
        // 模拟 逐页按目标长度及重叠窗口生成可追溯知识片段；本场景返回 含原始页码、正文和摘要的分块结果查询结果集合。
        when(chunking.chunk(document)).thenReturn(chunks);

        // 计算并保存 result（本次处理结果）：校验版本与分页并读取受保护原文，返回有限分块预览。
        var result = service.preview("22", "2", "2");

        // 检查本次处理结果的知识标题；要求精确等于 "Guide"。
        assertThat(result.title()).isEqualTo("Guide");
        // 检查result.requiresReview()（本次处理结果），下方断言限定预期状态或数据。
        assertThat(result.requiresReview()).isFalse();
        // 检查本次处理结果的总量；要求精确等于 3。
        assertThat(result.total()).isEqualTo(3);
        // 检查本次处理结果的本页返回条目；要求按顺序只包含 3。
        assertThat(result.items()).extracting(item -> item.chunkNo()).containsExactly(3);
        // 检查本次处理结果的页码；要求精确等于 2。
        assertThat(result.page()).isEqualTo(2);
        // 检查本次处理结果的每页条数；要求精确等于 2。
        assertThat(result.size()).isEqualTo(2);
    }

    // 标记独立业务场景测试。
    @Test
    // 验证需人工复核的原文返回无正文预览，并且不调用分块服务。
    void reviewRequiredDocumentReturnsNoContentAndDoesNotChunk() {
        // 建立 document（解析后的文档）：解析器输出的标题、页面正文、字符统计及人工复核标记。
        ParsedKnowledgeDocument document = new ParsedKnowledgeDocument("Scan",
                // 使用 List 的 of 处理当前参数，结果用于本段业务约束校验。
                List.of(new ParsedKnowledgeDocument.ParsedPage(1, "")), 0, true);
        // 模拟 优先解析内联原文，否则校验并解析已登记的私有文件；本场景返回 解析后的文档。
        when(documents.parseVersion(22L)).thenReturn(document);

        // 计算并保存 result（本次处理结果）：校验版本与分页并读取受保护原文，返回有限分块预览。
        var result = service.preview("22", null, null);

        // 检查result.requiresReview()（本次处理结果），下方断言限定预期状态或数据。
        assertThat(result.requiresReview()).isTrue();
        // 检查本次处理结果的总量，下方断言限定预期状态或数据。
        assertThat(result.total()).isZero();
        // 检查本次处理结果的本页返回条目，下方断言限定预期状态或数据。
        assertThat(result.items()).isEmpty();
        // 确认绝不调用：逐页按目标长度及重叠窗口生成可追溯知识片段。
        verify(chunking, never()).chunk(document);
    }

    // 标记独立业务场景测试。
    @Test
    // 测试 rejectsInvalidVersionAndPageSize：非法输入在触及后续业务副作用前被拒绝。
    void rejectsInvalidVersionAndPageSize() {
        // 执行应失败的业务动作，断言其异常类型和稳定错误分类。
        assertThatThrownBy(() -> service.preview("bad", null, null))
                // 断言异常或对象类型为 ApiException.class。
                .isInstanceOf(ApiException.class)
                // 对返回对象执行更细的业务断言 error -> assertThat(((ApiException) error).errorCode(（稳定失败分类、稳定业务错误码）。
                .satisfies(error -> assertThat(((ApiException) error).errorCode())
                        // 断言实际值精确等于 ErrorCode.VALIDATION_FAILED。
                        .isEqualTo(ErrorCode.VALIDATION_FAILED));
        // 执行应失败的业务动作，断言其异常类型和稳定错误分类。
        assertThatThrownBy(() -> service.preview("22", "0", null))
                // 断言异常或对象类型为 ApiException.class。
                .isInstanceOf(ApiException.class);
        // 执行应失败的业务动作，断言其异常类型和稳定错误分类。
        assertThatThrownBy(() -> service.preview("22", null, "51"))
                // 断言异常或对象类型为 ApiException.class。
                .isInstanceOf(ApiException.class);
    }
    // 使用多组输入重复验证同一业务约束。
    @ParameterizedTest @ValueSource(strings={"0","-1","9223372036854775808","18446744073709551615"})
    // 测试 rejectsUnsupportedIdsBeforeParsing：非法输入或不允许的状态不会进入后续写入。
    void rejectsUnsupportedIdsBeforeParsing(String id) {
        // 执行应失败的业务动作，断言其异常类型和稳定错误分类。
        assertThatThrownBy(() -> service.preview(id,null,null)).isInstanceOf(ApiException.class);
        // 确认绝不调用：优先解析内联原文，否则校验并解析已登记的私有文件。
        verify(documents,never()).parseVersion(anyLong());
    }
    // 测试 revokedCurrentAuthorityStopsBeforePrivateDocumentRead：当前有效授权必须优先于旧身份快照。
    @Test void revokedCurrentAuthorityStopsBeforePrivateDocumentRead() {
        // 模拟 读取当前登录用户的数据库知识管理角色，拒绝缓存权限冒充有效授权；本场景注入依赖失败。
        when(authorization.requireManager()).thenThrow(new ApiException(ErrorCode.ACCESS_DENIED,"Denied"));
        // 执行应失败的业务动作，断言其异常类型和稳定错误分类。
        assertThatThrownBy(() -> service.preview("22",null,null)).isInstanceOf(ApiException.class);
        // 确认绝不调用：优先解析内联原文，否则校验并解析已登记的私有文件。
        verify(documents,never()).parseVersion(anyLong());
    }
    // 测试 revocationAfterDocumentReadSuppressesPreviewContent：当前权限在处理中撤销时必须阻止成功结果。
    @Test void revocationAfterDocumentReadSuppressesPreviewContent() {
        // 建立 document（解析后的文档）：解析器输出的标题、页面正文、字符统计及人工复核标记。
        var document=new ParsedKnowledgeDocument("Guide",List.of(new ParsedKnowledgeDocument.ParsedPage(1,"private preview")),15,true);
        // 模拟 优先解析内联原文，否则校验并解析已登记的私有文件；本场景返回 解析后的文档。
        when(documents.parseVersion(22)).thenReturn(document);
        // 模拟 重新确认操作身份与当前有效权限，阻止撤权后返回数据或提交成功；本场景注入依赖失败。
        when(authorization.recheck(actor)).thenThrow(new ApiException(ErrorCode.ACCESS_DENIED,"Denied"));
        // 执行应失败的业务动作，断言其异常类型和稳定错误分类。
        assertThatThrownBy(() -> service.preview("22",null,null)).isInstanceOf(ApiException.class).hasMessageNotContaining("private preview");
    }
    // 测试 invalidPageIsRejectedBeforeAuthorization：非法输入在触及后续业务副作用前被拒绝。
    @Test void invalidPageIsRejectedBeforeAuthorization() {
        // 构造输入字段或业务规则校验失败的错误。
        invalid("22", "0", null);
    }
    // 测试 invalidSizeIsRejectedBeforeAuthorization：非法输入在触及后续业务副作用前被拒绝。
    @Test void invalidSizeIsRejectedBeforeAuthorization() {
        // 构造输入字段或业务规则校验失败的错误。
        invalid("22", null, "51");
    }
    // 测试 missingVersionIdIsRejectedBeforeAuthorization：不满足约束的输入或状态被拒绝。
    @Test void missingVersionIdIsRejectedBeforeAuthorization() {
        // 构造输入字段或业务规则校验失败的错误。
        invalid(null, null, null);
    }
    // 测试 blankVersionIdIsRejectedBeforeAuthorization：不满足约束的输入或状态被拒绝。
    @Test void blankVersionIdIsRejectedBeforeAuthorization() {
        // 构造输入字段或业务规则校验失败的错误。
        invalid(" ", null, null);
    }
    // 测试 invalidVersionIdIsRejectedBeforeAuthorization：非法输入在触及后续业务副作用前被拒绝。
    @Test void invalidVersionIdIsRejectedBeforeAuthorization() {
        // 构造输入字段或业务规则校验失败的错误。
        invalid("bad", null, null);
    }
    // 测试 previewThenCurrentGrantRevocationWithholdsContent：当前权限在处理中撤销时必须阻止结果泄露或成功提交。
    @Test void previewThenCurrentGrantRevocationWithholdsContent() {
        // 建立 document（解析后的文档）：解析器输出的标题、页面正文、字符统计及人工复核标记。
        var document=new ParsedKnowledgeDocument("Guide",List.of(new ParsedKnowledgeDocument.ParsedPage(1,"private preview")),15);
        // 模拟 优先解析内联原文，否则校验并解析已登记的私有文件。
        when(documents.parseVersion(22L)).thenAnswer(i->{
            // 模拟 重新确认操作身份与当前有效权限，阻止撤权后返回数据或提交成功；本场景注入依赖失败。
            when(authorization.recheck(actor)).thenThrow(new ApiException(ErrorCode.ACCESS_DENIED,"Denied"));
            // 返回解析后的文档。
            return document;
        }
        );
        // 模拟 逐页按目标长度及重叠窗口生成可追溯知识片段；本场景返回 固定样本或只读集合。
        when(chunking.chunk(document)).thenReturn(List.of(new KnowledgeChunk(1,1,"private preview","a".repeat(64))));
        // 执行应失败的业务动作，断言其异常类型和稳定错误分类。
        assertThatThrownBy(() -> service.preview("22",null,null)).isInstanceOfSatisfying(ApiException.class,
                // 传入e的稳定业务错误码，供当前对象映射或边界校验使用。
                e->assertThat(e.errorCode()).isEqualTo(ErrorCode.ACCESS_DENIED))
                // 断言对外错误消息不包含本场景注入的内部敏感诊断。
                .hasMessageNotContaining("private preview");
    }
    // 测试 missingDocumentThenCurrentGrantRevocationIsDeniedNotParseFailure：当前权限在处理中撤销时必须阻止结果泄露或成功提交。
    @Test void missingDocumentThenCurrentGrantRevocationIsDeniedNotParseFailure() {
        // 模拟 优先解析内联原文，否则校验并解析已登记的私有文件。
        when(documents.parseVersion(22L)).thenAnswer(i->{
            // 模拟 重新确认操作身份与当前有效权限，阻止撤权后返回数据或提交成功；本场景注入依赖失败。
            when(authorization.recheck(actor)).thenThrow(new ApiException(ErrorCode.ACCESS_DENIED,"Denied"));
            // 保留稳定文档解析错误分类。
            throw new KnowledgeDocumentParseException("KNOWLEDGE_FILE_UNAVAILABLE","The knowledge version has no active file.");
        }
        );
        // 执行应失败的业务动作，断言其异常类型和稳定错误分类。
        assertThatThrownBy(() -> service.preview("22",null,null)).isInstanceOfSatisfying(ApiException.class,
                // 传入e的稳定业务错误码，供当前对象映射或边界校验使用。
                e->assertThat(e.errorCode()).isEqualTo(ErrorCode.ACCESS_DENIED));
    }
    // 构造输入字段或业务规则校验失败的错误。
    private void invalid(String versionId, String page, String size) {
        // 执行应失败的业务动作，断言其异常类型和稳定错误分类。
        assertThatThrownBy(() -> service.preview(versionId, page, size)).isInstanceOfSatisfying(ApiException.class,
                // 传入e的稳定业务错误码，供当前对象映射或边界校验使用。
                e->assertThat(e.errorCode()).isEqualTo(ErrorCode.VALIDATION_FAILED));
        // 确认被保护的依赖没有额外调用，失败路径不得产生后续副作用。
        verifyNoInteractions(documents, chunking, authorization);
    }
}
