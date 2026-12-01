// 知识管理模块：数据库和外部依赖适配。
package com.example.smartmall.knowledge.infrastructure;

// 引入 KnowledgeDocumentParseException：携带稳定解析错误码并保留异常原因的领域异常。
import com.example.smartmall.knowledge.domain.KnowledgeDocumentParseException;
// 引入 KnowledgeDocumentParser：把受支持文件解析为带页码正文与复核标记的端口。
import com.example.smartmall.knowledge.domain.KnowledgeDocumentParser;
// 引入 ParsedKnowledgeDocument：解析器输出的标题、页面正文、字符统计及人工复核标记。
import com.example.smartmall.knowledge.domain.ParsedKnowledgeDocument;
// 引入 ParsedPage：ParsedPage 提供的类型或方法支持。
import com.example.smartmall.knowledge.domain.ParsedKnowledgeDocument.ParsedPage;
// 引入 IOException：文件内容流式读写与 IO 异常。
import java.io.IOException;
// 引入 InputStream：文件内容流式读写与 IO 异常。
import java.io.InputStream;
// 引入 Files：本地临时文件、字符编码及字节处理。
import java.nio.file.Files;
// 引入 Path：本地临时文件、字符编码及字节处理。
import java.nio.file.Path;
// 引入 ArrayList：集合、可选值及数据校验。
import java.util.ArrayList;
// 引入 List：集合、可选值及数据校验。
import java.util.List;
// 引入 Locale：集合、可选值及数据校验。
import java.util.Locale;
// 引入 Set：集合、可选值及数据校验。
import java.util.Set;
// 引入 Loader：PDF 加载与逐页文字提取。
import org.apache.pdfbox.Loader;
// 引入 PDDocument：PDF 加载与逐页文字提取。
import org.apache.pdfbox.pdmodel.PDDocument;
// 引入 PDFTextStripper：PDF 加载与逐页文字提取。
import org.apache.pdfbox.text.PDFTextStripper;
// 引入 Metadata：文档正文与真实格式探测。
import org.apache.tika.metadata.Metadata;
// 引入 TikaCoreProperties：文档正文与真实格式探测。
import org.apache.tika.metadata.TikaCoreProperties;
// 引入 TikaInputStream：文档正文与真实格式探测。
import org.apache.tika.io.TikaInputStream;
// 引入 MediaType：文档正文与真实格式探测。
import org.apache.tika.mime.MediaType;
// 引入 AutoDetectParser：文档正文与真实格式探测。
import org.apache.tika.parser.AutoDetectParser;
// 引入 ParseContext：文档正文与真实格式探测。
import org.apache.tika.parser.ParseContext;
// 引入 BodyContentHandler：文档正文与真实格式探测。
import org.apache.tika.sax.BodyContentHandler;
// 引入 Component：Spring 组件注册。
import org.springframework.stereotype.Component;
// 引入 SAXException：SAXException 提供的类型或方法支持。
import org.xml.sax.SAXException;

// 注册当前模块组件。
@Component
// 按真实文件类型校验后解析文档；PDF 保留逐页位置，限制大小、页数和字符总量。
public class TikaKnowledgeDocumentParser implements KnowledgeDocumentParser {

    // 文档解析最大输入为 10 MiB。
    private static final long MAX_FILE_BYTES = 10L * 1024 * 1024;
    // PDF 最多允许 200 页。
    private static final int MAX_PAGES = 200;
    // 文档正文最多允许 200 万字符。
    private static final int MAX_CHARACTERS = 2_000_000;
    // 允许的文档扩展名或知识源类型白名单。
    private static final Set<String> TYPES = Set.of("pdf", "docx", "html", "htm", "txt");

    // 实现或覆盖接口约定，保持调用方契约一致。
    @Override
    // 校验请求或文件内容并转换为业务可用的数据结构。
    public ParsedKnowledgeDocument parse(Path path, String extension) {
        // 计算并保存 type（规范化后的类型）：extension == null ? "" : extension.toLowerCase(Locale.ROOT)（规范化后的文件扩展名）。
        String type = extension == null ? "" : extension.toLowerCase(Locale.ROOT);
        // 根据规范化后的类型判断是否进入本分支（!TYPES.contains(type))）。
        if (!TYPES.contains(type)) {
            // 保留稳定文档解析错误分类。
            throw new KnowledgeDocumentParseException("UNSUPPORTED_DOCUMENT", "Unsupported knowledge document type.");
        }
        // 进入本阶段可失败的业务操作，异常由下面的分类处理或收尾逻辑接管。
        try {
            // 解析输入大小必须落在允许范围内。
            if (Files.size(path) == 0 || Files.size(path) > MAX_FILE_BYTES) {
                // 保留稳定文档解析错误分类。
                throw new KnowledgeDocumentParseException("DOCUMENT_SIZE_LIMIT", "Knowledge document size is invalid.");
            }
            // 探测真实文件类型，拒绝与扩展名约定 MIME 不符的伪装文件。
            verifyDetectedType(path, type);
            // 返回"pdf".equals(type) ? parsePdf(path) : parseWithTika(path)（规范化后的类型、本地文件路径）。
            return "pdf".equals(type) ? parsePdf(path) : parseWithTika(path);
        }
        // 捕获当前阶段失败，按下面的状态恢复、回查或错误映射规则处理。
        catch (KnowledgeDocumentParseException exception) {
            // 向上层传播本次失败，避免报告业务成功。
            throw exception;
        }
        // 捕获当前阶段失败，按下面的状态恢复、回查或错误映射规则处理。
        catch (Exception exception) {
            // 保留稳定文档解析错误分类。
            throw new KnowledgeDocumentParseException("DOCUMENT_PARSE_FAILED",
                    // 为当前构造或调用提供解析后的文档、解析结果、本次捕获的异常。
                    "Knowledge document could not be parsed.", exception);
        }
    }

    // 探测真实文件类型，拒绝与扩展名约定 MIME 不符的伪装文件。
    private void verifyDetectedType(Path path, String extension) throws IOException {
        // 建立 metadata（文档元数据）：Metadata 数据。
        Metadata metadata = new Metadata();
        // 使用 文档元数据 的 set 处理当前参数，结果用于本段探测真实文件类型，拒绝与扩展名约定 MIME 不符的伪装文件。
        metadata.set(TikaCoreProperties.RESOURCE_NAME_KEY, path.getFileName().toString());
        // 建立 detector（文件实际内容类型探测器）：AutoDetectParser 数据。
        AutoDetectParser detector = new AutoDetectParser();
        // 使用 try-with-resources 管理本次输入输出流，结束时自动关闭。
        try (TikaInputStream input = TikaInputStream.get(path)) {
            // 计算并保存 detected（从内容探测出的文件类型）：detector.getDetector().detect(input, metadata)（文件实际内容类型探测器、输入数据或输入流、文档元数据）。
            MediaType detected = detector.getDetector().detect(input, metadata);
            // 计算并保存 expected（预期校验值）：switch (extension) {（规范化后的文件扩展名）。
            String expected = switch (extension) {
                // 将该枚举、文档格式或错误分类映射到本分支约定的处理值。
                case "pdf" -> "application/pdf";
                // 将该枚举、文档格式或错误分类映射到本分支约定的处理值。
                case "docx" -> "application/vnd.openxmlformats-officedocument.wordprocessingml.document";
                // 将该枚举、文档格式或错误分类映射到本分支约定的处理值。
                case "html", "htm" -> "text/html";
                // 将该枚举、文档格式或错误分类映射到本分支约定的处理值。
                default -> "text/plain";
            }
            ;
            // 根据预期校验值判断是否进入本分支（!expected.equals(detected.toString()))）。
            if (!expected.equals(detected.toString())) {
                // 保留稳定文档解析错误分类。
                throw new KnowledgeDocumentParseException("DOCUMENT_TYPE_MISMATCH",
                        "Knowledge document content does not match its file type.");
            }
        }
    }

    // 逐页提取 PDF 正文和页码，扫描图片型无文字文档进入人工复核。
    private ParsedKnowledgeDocument parsePdf(Path path) throws IOException {
        // 使用 try-with-resources 管理本次输入输出流，结束时自动关闭。
        try (PDDocument document = Loader.loadPDF(path.toFile())) {
            // 计算并保存 pageCount（文档页数）：document.getNumberOfPages()（解析后的文档）。
            int pageCount = document.getNumberOfPages();
            // 根据文档页数判断是否进入本分支（pageCount > MAX_PAGES)）。
            if (pageCount > MAX_PAGES) {
                // 保留稳定文档解析错误分类。
                throw new KnowledgeDocumentParseException("DOCUMENT_PAGE_LIMIT", "Knowledge PDF exceeds 200 pages.");
            }
            // 建立 pages（文档页面集合）：可变结果列表。
            List<ParsedPage> pages = new ArrayList<>(pageCount);
            // 计算并保存 characters（累计提取字符数）：0。
            int characters = 0;
            // 建立 stripper（PDF 逐页正文提取器）：PDFTextStripper 数据。
            PDFTextStripper stripper = new PDFTextStripper();
            // 按明确的起止边界逐项遍历，检查当前页、字符、片段或向量下标。
            for (int page = 1; page <= pageCount; page++) {
                // 限定 PDF 提取起始页，逐页保留原始页码。
                stripper.setStartPage(page);
                // 限定 PDF 提取结束页，避免一次读取其他页面。
                stripper.setEndPage(page);
                // 计算并保存 text（提取的正文）：stripper.getText(document).strip()（PDF 逐页正文提取器、解析后的文档）。
                String text = stripper.getText(document).strip();
                // 更新 characters（累计提取字符数）为addCharacters(characters, text.length())（累计提取字符数、提取的正文）。
                characters = addCharacters(characters, text.length());
                // 将当前数据追加到结果集合或按顺序排列的 SQL 绑定参数。
                pages.add(new ParsedPage(page, text));
            }
            // 计算并保存 title（知识标题）：document.getDocumentInformation().getTitle()（解析后的文档）。
            String title = document.getDocumentInformation().getTitle();
            // 返回解析器输出的标题、页面正文、字符统计及人工复核标记。
            return new ParsedKnowledgeDocument(title == null ? "" : title.strip(),
                    // 计算并保存 characters（累计提取字符数）：= 0)。
                    pages, characters, pageCount > 0 && characters == 0);
        }
    }

    // 用 Tika 提取非 PDF 文档正文及标题，并限制最大字符数。
    private ParsedKnowledgeDocument parseWithTika(Path path) throws IOException, SAXException,
            // 声明底层 SQL 或文档解析异常，由当前调用边界统一转换。
            org.apache.tika.exception.TikaException {
        // 建立 metadata（文档元数据）：Metadata 数据。
        Metadata metadata = new Metadata();
        // 建立 handler（限制最大正文长度的 Tika 处理器）：BodyContentHandler 数据。
        BodyContentHandler handler = new BodyContentHandler(MAX_CHARACTERS);
        // 使用 try-with-resources 管理本次输入输出流，结束时自动关闭。
        try (InputStream input = Files.newInputStream(path)) {
            // 提供当前测试或业务映射需要的具体数据样本：AutoDetectParser 数据。
            new AutoDetectParser().parse(input, handler, metadata, new ParseContext());
        }
        // 捕获当前阶段失败，按下面的状态恢复、回查或错误映射规则处理。
        catch (SAXException exception) {
            // 保留稳定文档解析错误分类。
            throw new KnowledgeDocumentParseException("DOCUMENT_CHARACTER_LIMIT",
                    // 为当前构造或调用提供解析后的文档、提取的正文、本轮最多返回或领取的条数、本次捕获的异常。
                    "Knowledge document text exceeds the character limit.", exception);
        }
        // 计算并保存 text（提取的正文）：handler.toString().strip()（限制最大正文长度的 Tika 处理器）。
        String text = handler.toString().strip();
        // 计算并保存 title（知识标题）：打开私有对象输入流，调用者负责关闭。
        String title = metadata.get(TikaCoreProperties.TITLE);
        // 返回解析器输出的标题、页面正文、字符统计及人工复核标记。
        return new ParsedKnowledgeDocument(title == null ? "" : title.strip(),
                // 使用 List 的 of 处理当前参数，结果用于本段用 Tika 提取非 PDF 文档正文及标题，并限制最大字符数。
                List.of(new ParsedPage(null, text)), addCharacters(0, text.length()));
    }

    // 在累加前检查最大字符限制，防止超大正文进入后续索引。
    private int addCharacters(int current, int additional) {
        // 累计正文字符数必须受最大长度约束。
        if ((long) current + additional > MAX_CHARACTERS) {
            // 保留稳定文档解析错误分类。
            throw new KnowledgeDocumentParseException("DOCUMENT_CHARACTER_LIMIT",
                    "Knowledge document text exceeds the character limit.");
        }
        // 返回current + additional（本次读取的当前状态、待累加字符数）。
        return current + additional;
    }
}
