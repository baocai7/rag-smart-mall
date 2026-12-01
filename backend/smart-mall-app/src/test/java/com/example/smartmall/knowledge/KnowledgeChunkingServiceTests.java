// 知识管理模块：模块边界。
package com.example.smartmall.knowledge;

// 引入 assertThat：AssertJ 结果与异常断言。
import static org.assertj.core.api.Assertions.assertThat;
// 引入 assertThatThrownBy：AssertJ 结果与异常断言。
import static org.assertj.core.api.Assertions.assertThatThrownBy;

// 引入 KnowledgeChunkingService：逐页规范化正文，以估算 800 token 为目标并保留约 120 token 重叠，生成带页码和摘要的稳定片段。
import com.example.smartmall.knowledge.application.KnowledgeChunkingService;
// 引入 KnowledgeChunk：含原始页码、正文和摘要的分块结果。
import com.example.smartmall.knowledge.domain.KnowledgeChunk;
// 引入 KnowledgeDocumentParseException：携带稳定解析错误码并保留异常原因的领域异常。
import com.example.smartmall.knowledge.domain.KnowledgeDocumentParseException;
// 引入 ParsedKnowledgeDocument：解析器输出的标题、页面正文、字符统计及人工复核标记。
import com.example.smartmall.knowledge.domain.ParsedKnowledgeDocument;
// 引入 ParsedPage：ParsedPage 提供的类型或方法支持。
import com.example.smartmall.knowledge.domain.ParsedKnowledgeDocument.ParsedPage;
// 引入 List：集合、可选值及数据校验。
import java.util.List;
// 引入 Test：JUnit 测试生命周期与场景标记。
import org.junit.jupiter.api.Test;

// 验证逐页规范化正文，以估算 800 token 为目标并保留约 120 token 重叠，生成带页码和摘要的稳定片段的正常路径、边界与失败保护。
class KnowledgeChunkingServiceTests {

    // 建立 service（当前接口依赖的业务服务）：KnowledgeChunkingService 数据。
    private final KnowledgeChunkingService service = new KnowledgeChunkingService();

    // 标记独立业务场景测试。
    @Test
    // 验证清理正文空字符和重复空白后仍保留片段的原始页码。
    void normalizesControlCharactersAndPreservesPage() {
        // 建立 document（解析后的文档）：解析器输出的标题、页面正文、字符统计及人工复核标记。
        ParsedKnowledgeDocument document = new ParsedKnowledgeDocument("", List.of(
                // 提供当前测试或业务映射需要的具体数据样本：ParsedPage 数据。
                new ParsedPage(3, "  first\n\t\u0000  page  ")) , 10);

        // 计算并保存 chunks（含原始页码、正文和摘要的分块结果查询结果集合）：当前接口依赖的业务服务中的当前知识片段。
        List<KnowledgeChunk> chunks = service.chunk(document);

        // 检查含原始页码、正文和摘要的分块结果查询结果集合，下方断言限定预期状态或数据。
        assertThat(chunks).singleElement().satisfies(chunk -> {
            // 检查当前知识片段的从 1 起的片段序号；要求精确等于 1。
            assertThat(chunk.chunkNo()).isEqualTo(1);
            // 检查当前知识片段的文档原始页码；要求精确等于 3。
            assertThat(chunk.pageNumber()).isEqualTo(3);
            // 检查当前知识片段的知识正文；要求精确等于 "first page"。
            assertThat(chunk.content()).isEqualTo("first page");
            // 检查当前知识片段的内容摘要；要求数量为 64。
            assertThat(chunk.contentHash()).hasSize(64);
        }
        );
    }

    // 标记独立业务场景测试。
    @Test
    // 测试 repeatedInputProducesStableChunkNumbersAndHashes：内容摘要必须与登记元数据一致。
    void repeatedInputProducesStableChunkNumbersAndHashes() {
        // 计算并保存 text（提取的正文）："product policy ".repeat(700)。
        String text = "product policy ".repeat(700);
        // 建立 document（解析后的文档）：解析器输出的标题、页面正文、字符统计及人工复核标记。
        ParsedKnowledgeDocument document = new ParsedKnowledgeDocument("", List.of(new ParsedPage(2, text)), text.length());

        // 计算并保存 first（含原始页码、正文和摘要的分块结果查询结果集合）：当前接口依赖的业务服务中的当前知识片段。
        List<KnowledgeChunk> first = service.chunk(document);
        // 计算并保存 second（含原始页码、正文和摘要的分块结果查询结果集合）：当前接口依赖的业务服务中的当前知识片段。
        List<KnowledgeChunk> second = service.chunk(document);

        // 检查含原始页码、正文和摘要的分块结果查询结果集合；要求精确等于 含原始页码、正文和摘要的分块结果查询结果集合。
        assertThat(first).hasSizeGreaterThan(1).isEqualTo(second);
        // 检查含原始页码、正文和摘要的分块结果查询结果集合，下方断言限定预期状态或数据。
        assertThat(first).extracting(KnowledgeChunk::chunkNo)
                // 断言集合按顺序只包含 1, 2, 3, 4。
                .containsExactly(1, 2, 3, 4);
    }

    // 标记独立业务场景测试。
    @Test
    // 验证空白页不会生成空知识片段。
    void emptyPagesDoNotCreateEmptyChunks() {
        // 建立 document（解析后的文档）：解析器输出的标题、页面正文、字符统计及人工复核标记。
        ParsedKnowledgeDocument document = new ParsedKnowledgeDocument("", List.of(
                // 提供当前测试或业务映射需要的具体数据样本：ParsedPage 数据。
                new ParsedPage(1, "\n\t"), new ParsedPage(2, "useful text")), 11);

        // 检查当前接口依赖的业务服务中的当前知识片段，下方断言限定预期状态或数据。
        assertThat(service.chunk(document)).extracting(KnowledgeChunk::content)
                // 断言集合按顺序只包含 "useful text"。
                .containsExactly("useful text");
    }

    // 标记独立业务场景测试。
    @Test
    // 验证需人工复核的文档不能进入自动分块。
    void reviewRequiredDocumentCannotBeChunked() {
        // 建立 document（解析后的文档）：解析器输出的标题、页面正文、字符统计及人工复核标记。
        ParsedKnowledgeDocument document = new ParsedKnowledgeDocument(
                // 使用 List 的 of 处理当前参数，结果用于本段业务约束校验。
                "Scan", List.of(new ParsedPage(1, "")), 0, true);

        // 执行应失败的业务动作，断言其异常类型和稳定错误分类。
        assertThatThrownBy(() -> service.chunk(document))
                // 断言异常或对象类型为 KnowledgeDocumentParseException.class。
                .isInstanceOf(KnowledgeDocumentParseException.class)
                // 对返回对象执行更细的业务断言 error -> assertThat(((KnowledgeDocumentParseException) error).code(（稳定失败分类、业务编码或错误码）。
                .satisfies(error -> assertThat(((KnowledgeDocumentParseException) error).code())
                        // 断言实际值精确等于 "DOCUMENT_NEEDS_REVIEW"。
                        .isEqualTo("DOCUMENT_NEEDS_REVIEW"));
    }
}
