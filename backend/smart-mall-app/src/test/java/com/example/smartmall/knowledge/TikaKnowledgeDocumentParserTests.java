// 知识管理模块：模块边界。
package com.example.smartmall.knowledge;

// 引入 assertThat：AssertJ 结果与异常断言。
import static org.assertj.core.api.Assertions.assertThat;
// 引入 assertThatThrownBy：AssertJ 结果与异常断言。
import static org.assertj.core.api.Assertions.assertThatThrownBy;

// 引入 KnowledgeDocumentParseException：携带稳定解析错误码并保留异常原因的领域异常。
import com.example.smartmall.knowledge.domain.KnowledgeDocumentParseException;
// 引入 ParsedKnowledgeDocument：解析器输出的标题、页面正文、字符统计及人工复核标记。
import com.example.smartmall.knowledge.domain.ParsedKnowledgeDocument;
// 引入 TikaKnowledgeDocumentParser：按真实文件类型校验后解析文档；PDF 保留逐页位置，限制大小、页数和字符总量。
import com.example.smartmall.knowledge.infrastructure.TikaKnowledgeDocumentParser;
// 引入 IOException：文件内容流式读写与 IO 异常。
import java.io.IOException;
// 引入 StandardCharsets：本地临时文件、字符编码及字节处理。
import java.nio.charset.StandardCharsets;
// 引入 Files：本地临时文件、字符编码及字节处理。
import java.nio.file.Files;
// 引入 Path：本地临时文件、字符编码及字节处理。
import java.nio.file.Path;
// 引入 PDDocument：PDF 加载与逐页文字提取。
import org.apache.pdfbox.pdmodel.PDDocument;
// 引入 PDPage：PDF 加载与逐页文字提取。
import org.apache.pdfbox.pdmodel.PDPage;
// 引入 PDPageContentStream：PDF 加载与逐页文字提取。
import org.apache.pdfbox.pdmodel.PDPageContentStream;
// 引入 Standard14Fonts：PDF 加载与逐页文字提取。
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
// 引入 PDType1Font：PDF 加载与逐页文字提取。
import org.apache.pdfbox.pdmodel.font.PDType1Font;
// 引入 XWPFDocument：XWPFDocument 提供的类型或方法支持。
import org.apache.poi.xwpf.usermodel.XWPFDocument;
// 引入 Test：JUnit 测试生命周期与场景标记。
import org.junit.jupiter.api.Test;
// 引入 TempDir：JUnit 测试生命周期与场景标记。
import org.junit.jupiter.api.io.TempDir;

// 验证按真实文件类型校验后解析文档；PDF 保留逐页位置，限制大小、页数和字符总量的正常路径、边界与失败保护。
class TikaKnowledgeDocumentParserTests {

    // 由测试框架分配临时文件目录。
    @TempDir
    // 声明 temporaryDirectory，承载当前方法或结果结构的对应业务数据。
    Path temporaryDirectory;

    // 建立 parser（文档解析器）：TikaKnowledgeDocumentParser 数据。
    private final TikaKnowledgeDocumentParser parser = new TikaKnowledgeDocumentParser();

    // 标记独立业务场景测试。
    @Test
    // 验证真实 PDF 解析保留标题及每页原始页码。
    void pdfPreservesPageNumbersAndTitle() throws IOException {
        // 计算并保存 file（文件数据）：temporaryDirectory.resolve("guide.pdf")。
        Path file = temporaryDirectory.resolve("guide.pdf");
        // 使用 try-with-resources 管理本次输入输出流，结束时自动关闭。
        try (PDDocument document = new PDDocument()) {
            // 读取解析后的文档提供的 getDocumentInformation 值，供当前校验或结果映射使用。
            document.getDocumentInformation().setTitle("Product guide");
            // 向真实测试 PDF 添加指定页面正文，用于验证页码及逐页解析。
            addPdfPage(document, "First page");
            // 向真实测试 PDF 添加指定页面正文，用于验证页码及逐页解析。
            addPdfPage(document, "Second page");
            // 保存清理任务状态、租约、累计尝试次数和结果。
            document.save(file.toFile());
        }

        // 计算并保存 result（本次处理结果）：校验请求或文件内容并转换为业务可用的数据结构。
        ParsedKnowledgeDocument result = parser.parse(file, "pdf");

        // 检查本次处理结果的知识标题；要求精确等于 "Product guide"。
        assertThat(result.title()).isEqualTo("Product guide");
        // 检查本次处理结果的文档页面集合，下方断言限定预期状态或数据。
        assertThat(result.pages()).extracting(ParsedKnowledgeDocument.ParsedPage::pageNumber)
                // 断言集合按顺序只包含 1, 2。
                .containsExactly(1, 2);
        // 检查本次处理结果的文档页面集合，下方断言限定预期状态或数据。
        assertThat(result.pages()).extracting(ParsedKnowledgeDocument.ParsedPage::text)
                // 断言集合按顺序只包含 "First page", "Second page"（页码）。
                .containsExactly("First page", "Second page");
        // 检查本次处理结果的文档字符数；要求精确等于 "First pageSecond page".length()（页码）。
        assertThat(result.charCount()).isEqualTo("First pageSecond page".length());
        // 检查result.requiresReview()（本次处理结果），下方断言限定预期状态或数据。
        assertThat(result.requiresReview()).isFalse();
    }

    // 标记独立业务场景测试。
    @Test
    // 验证无可提取文字 PDF 保留页码并设置人工复核标记。
    void textlessPdfRequiresReviewAndRetainsPageNumber() throws IOException {
        // 计算并保存 file（文件数据）：temporaryDirectory.resolve("scanned.pdf")。
        Path file = temporaryDirectory.resolve("scanned.pdf");
        // 使用 try-with-resources 管理本次输入输出流，结束时自动关闭。
        try (PDDocument document = new PDDocument()) {
            // 使用 解析后的文档 的 addPage 处理当前参数，结果用于本段业务约束校验。
            document.addPage(new PDPage());
            // 保存清理任务状态、租约、累计尝试次数和结果。
            document.save(file.toFile());
        }

        // 计算并保存 result（本次处理结果）：校验请求或文件内容并转换为业务可用的数据结构。
        ParsedKnowledgeDocument result = parser.parse(file, "pdf");

        // 检查result.requiresReview()（本次处理结果），下方断言限定预期状态或数据。
        assertThat(result.requiresReview()).isTrue();
        // 检查本次处理结果的文档字符数，下方断言限定预期状态或数据。
        assertThat(result.charCount()).isZero();
        // 检查本次处理结果的文档页面集合，下方断言限定预期状态或数据。
        assertThat(result.pages()).extracting(ParsedKnowledgeDocument.ParsedPage::pageNumber)
                // 断言集合按顺序只包含 1。
                .containsExactly(1);
    }

    // 标记独立业务场景测试。
    @Test
    // 验证DOCX 的正文通过 Tika 提取成功。
    void docxExtractsText() throws IOException {
        // 计算并保存 file（文件数据）：temporaryDirectory.resolve("guide.docx")。
        Path file = temporaryDirectory.resolve("guide.docx");
        // 使用 try-with-resources 管理本次输入输出流，结束时自动关闭。
        try (XWPFDocument document = new XWPFDocument()) {
            // 使用 解析后的文档 的 createParagraph 处理当前参数，结果用于本段业务约束校验。
            document.createParagraph().createRun().setText("Warranty details");
            // 使用 try-with-resources 管理本次输入输出流，结束时自动关闭。
            try (var output = Files.newOutputStream(file)) {
                // 传入解析后的文档的搜索索引写入与校验结果，供当前对象映射或边界校验使用。
                document.write(output);
            }
        }

        // 计算并保存 result（本次处理结果）：校验请求或文件内容并转换为业务可用的数据结构。
        ParsedKnowledgeDocument result = parser.parse(file, "docx");

        // 检查本次处理结果的文档页面集合；要求数量为 1。
        assertThat(result.pages()).hasSize(1);
        // 检查本次处理结果中的文档页面集合，下方断言限定预期状态或数据。
        assertThat(result.pages().getFirst().pageNumber()).isNull();
        // 检查本次处理结果中的文档页面集合，下方断言限定预期状态或数据。
        assertThat(result.pages().getFirst().text()).contains("Warranty details");
    }

    // 标记独立业务场景测试。
    @Test
    // 验证HTML 解析返回标题与正文。
    void htmlExtractsTitleAndBody() throws IOException {
        // 计算并保存 file（文件数据）：Files.writeString(temporaryDirectory.resolve("guide.html")。
        Path file = Files.writeString(temporaryDirectory.resolve("guide.html"),
                "<html><head><title>Returns</title></head><body><h1>Return policy</h1></body></html>",
                // 补充当前映射的固定值或格式文本，保持接口及存储约定一致。
                StandardCharsets.UTF_8);

        // 计算并保存 result（本次处理结果）：校验请求或文件内容并转换为业务可用的数据结构。
        ParsedKnowledgeDocument result = parser.parse(file, "html");

        // 检查本次处理结果的知识标题；要求精确等于 "Returns"。
        assertThat(result.title()).isEqualTo("Returns");
        // 检查本次处理结果中的文档页面集合，下方断言限定预期状态或数据。
        assertThat(result.pages().getFirst().text()).contains("Return policy");
    }

    // 标记独立业务场景测试。
    @Test
    // 验证TXT 解析返回正文且不虚构原始页码。
    void txtExtractsTextWithoutInventingPageNumber() throws IOException {
        // 计算并保存 file（文件数据）：Files.writeString(temporaryDirectory.resolve("guide.txt")。
        Path file = Files.writeString(temporaryDirectory.resolve("guide.txt"),
                // 补充当前映射的固定值或格式文本，保持接口及存储约定一致。
                "Customer support information", StandardCharsets.UTF_8);

        // 计算并保存 result（本次处理结果）：校验请求或文件内容并转换为业务可用的数据结构。
        ParsedKnowledgeDocument result = parser.parse(file, "txt");

        // 检查本次处理结果中的文档页面集合，下方断言限定预期状态或数据。
        assertThat(result.pages().getFirst().pageNumber()).isNull();
        // 检查本次处理结果中的文档页面集合；要求精确等于 "Customer support information"。
        assertThat(result.pages().getFirst().text()).isEqualTo("Customer support information");
    }

    // 标记独立业务场景测试。
    @Test
    // 测试 brokenPdfReportsParseFailure：故障保持明确错误与可恢复状态。
    void brokenPdfReportsParseFailure() throws IOException {
        // 计算并保存 file（文件数据）：Files.writeString(temporaryDirectory.resolve("broken.pdf")。
        Path file = Files.writeString(temporaryDirectory.resolve("broken.pdf"),
                // 为当前构造或调用提供模拟调用参数。
                "%PDF-1.7\nnot a PDF", StandardCharsets.US_ASCII);

        // 执行应失败的业务动作，断言其异常类型和稳定错误分类。
        assertThatThrownBy(() -> parser.parse(file, "pdf"))
                // 断言异常或对象类型为 KnowledgeDocumentParseException.class。
                .isInstanceOf(KnowledgeDocumentParseException.class)
                // 对返回对象执行更细的业务断言 error -> assertThat(((KnowledgeDocumentParseException) error).code(（稳定失败分类、业务编码或错误码）。
                .satisfies(error -> assertThat(((KnowledgeDocumentParseException) error).code())
                        // 断言实际值精确等于 "DOCUMENT_PARSE_FAILED"。
                        .isEqualTo("DOCUMENT_PARSE_FAILED"));
    }

    // 标记独立业务场景测试。
    @Test
    // 测试 unsupportedTypeIsRejected：不满足约束的输入或状态被拒绝。
    void unsupportedTypeIsRejected() throws IOException {
        // 计算并保存 file（文件数据）：Files.writeString(temporaryDirectory.resolve("guide.exe"), "not allowed")。
        Path file = Files.writeString(temporaryDirectory.resolve("guide.exe"), "not allowed");

        // 执行应失败的业务动作，断言其异常类型和稳定错误分类。
        assertThatThrownBy(() -> parser.parse(file, "exe"))
                // 断言异常或对象类型为 KnowledgeDocumentParseException.class。
                .isInstanceOf(KnowledgeDocumentParseException.class)
                // 对返回对象执行更细的业务断言 error -> assertThat(((KnowledgeDocumentParseException) error).code(（稳定失败分类、业务编码或错误码）。
                .satisfies(error -> assertThat(((KnowledgeDocumentParseException) error).code())
                        // 断言实际值精确等于 "UNSUPPORTED_DOCUMENT"。
                        .isEqualTo("UNSUPPORTED_DOCUMENT"));
    }

    // 标记独立业务场景测试。
    @Test
    // 测试 disguisedDocxIsRejected：不满足约束的输入或状态被拒绝。
    void disguisedDocxIsRejected() throws IOException {
        // 计算并保存 file（文件数据）：Files.writeString(temporaryDirectory.resolve("fake.docx"), "ordinary text")（提取的正文）。
        Path file = Files.writeString(temporaryDirectory.resolve("fake.docx"), "ordinary text");

        // 执行应失败的业务动作，断言其异常类型和稳定错误分类。
        assertThatThrownBy(() -> parser.parse(file, "docx"))
                // 断言异常或对象类型为 KnowledgeDocumentParseException.class。
                .isInstanceOf(KnowledgeDocumentParseException.class)
                // 对返回对象执行更细的业务断言 error -> assertThat(((KnowledgeDocumentParseException) error).code(（稳定失败分类、业务编码或错误码）。
                .satisfies(error -> assertThat(((KnowledgeDocumentParseException) error).code())
                        // 断言实际值精确等于 "DOCUMENT_TYPE_MISMATCH"。
                        .isEqualTo("DOCUMENT_TYPE_MISMATCH"));
    }

    // 给测试 PDF 写入一页正文，验证真实解析器的页码与内容。
    private void addPdfPage(PDDocument document, String text) throws IOException {
        // 建立 page（页码）：PDPage 数据。
        PDPage page = new PDPage();
        // 使用 解析后的文档 的 addPage 处理当前参数，结果用于本段业务约束校验。
        document.addPage(page);
        // 使用 try-with-resources 管理本次输入输出流，结束时自动关闭。
        try (PDPageContentStream stream = new PDPageContentStream(document, page)) {
            // 使用 stream 的 beginText 处理当前参数，结果用于本段业务约束校验。
            stream.beginText();
            // 使用 stream 的 setFont 处理当前参数，结果用于本段业务约束校验。
            stream.setFont(new PDType1Font(Standard14Fonts.FontName.HELVETICA), 12);
            // 使用 stream 的 newLineAtOffset 处理当前参数，结果用于本段业务约束校验。
            stream.newLineAtOffset(50, 700);
            // 使用 stream 的 showText 处理当前参数，结果用于本段业务约束校验。
            stream.showText(text);
            // 使用 stream 的 endText 处理当前参数，结果用于本段业务约束校验。
            stream.endText();
        }
    }
}
