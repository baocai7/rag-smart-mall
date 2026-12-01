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

// 引入 FileObjectStorageService：统一使用配置桶调用对象存储，并把文件元数据状态委托给生命周期服务。
import com.example.smartmall.file.application.FileObjectStorageService;
// 引入 KnowledgeVersionDocumentService：优先读取内联原文，否则读取已登记私有文件，验证大小和 SHA-256 后交给解析器。
import com.example.smartmall.knowledge.application.KnowledgeVersionDocumentService;
// 引入 KnowledgeDocumentParseException：携带稳定解析错误码并保留异常原因的领域异常。
import com.example.smartmall.knowledge.domain.KnowledgeDocumentParseException;
// 引入 KnowledgeDocumentParser：把受支持文件解析为带页码正文与复核标记的端口。
import com.example.smartmall.knowledge.domain.KnowledgeDocumentParser;
// 引入 KnowledgeVersionFile：知识版本绑定的私有文件位置、文件大小与内容摘要。
import com.example.smartmall.knowledge.domain.KnowledgeVersionFile;
// 引入 KnowledgeVersionFileRepository：定义知识版本绑定的私有文件位置、文件大小与内容摘要的持久化访问契约。
import com.example.smartmall.knowledge.domain.KnowledgeVersionFileRepository;
// 引入 KnowledgeVersionInlineDocument：数据库内联保存的版本原文、标题及内容摘要。
import com.example.smartmall.knowledge.domain.KnowledgeVersionInlineDocument;
// 引入 KnowledgeVersionInlineDocumentRepository：定义数据库内联保存的版本原文、标题及内容摘要的持久化访问契约。
import com.example.smartmall.knowledge.domain.KnowledgeVersionInlineDocumentRepository;
// 引入 ParsedKnowledgeDocument：解析器输出的标题、页面正文、字符统计及人工复核标记。
import com.example.smartmall.knowledge.domain.ParsedKnowledgeDocument;
// 引入 ByteArrayInputStream：文件内容流式读写与 IO 异常。
import java.io.ByteArrayInputStream;
// 引入 Files：本地临时文件、字符编码及字节处理。
import java.nio.file.Files;
// 引入 Path：本地临时文件、字符编码及字节处理。
import java.nio.file.Path;
// 引入 MessageDigest：内容 SHA-256 摘要计算。
import java.security.MessageDigest;
// 引入 List：集合、可选值及数据校验。
import java.util.List;
// 引入 Optional：集合、可选值及数据校验。
import java.util.Optional;
// 引入 AtomicReference：线程调度、心跳与并发控制。
import java.util.concurrent.atomic.AtomicReference;
// 引入 BeforeEach：JUnit 测试生命周期与场景标记。
import org.junit.jupiter.api.BeforeEach;
// 引入 Test：JUnit 测试生命周期与场景标记。
import org.junit.jupiter.api.Test;

// 验证优先读取内联原文，否则读取已登记私有文件，验证大小和 SHA-256 后交给解析器的正常路径、边界与失败保护。
class KnowledgeVersionDocumentServiceTests {

    // 创建 repository 的模拟依赖，用于限定外部交互和故障。
    private final KnowledgeVersionFileRepository repository = mock(KnowledgeVersionFileRepository.class);
    // 计算并保存 inlineDocuments（版本内联原文仓储）：本次数据。
    private final KnowledgeVersionInlineDocumentRepository inlineDocuments =
            // 补充当前映射的固定值或格式文本，保持接口及存储约定一致。
            mock(KnowledgeVersionInlineDocumentRepository.class);
    // 创建 storage 的模拟依赖，用于限定外部交互和故障。
    private final FileObjectStorageService storage = mock(FileObjectStorageService.class);
    // 创建 parser 的模拟依赖，用于限定外部交互和故障。
    private final KnowledgeDocumentParser parser = mock(KnowledgeDocumentParser.class);
    // 保存当前接口依赖的业务服务供当前对象复用。
    private final KnowledgeVersionDocumentService service =
            // 提供当前测试或业务映射需要的具体数据样本：KnowledgeVersionDocumentService 数据。
            new KnowledgeVersionDocumentService(repository, inlineDocuments, storage, parser);

    // 每个测试前建立本场景独立初始状态。
    @BeforeEach
    // 为每个测试建立互相隔离的模拟依赖和有效默认样本。
    void setUp() {
        // 模拟 读取当前配置的私有存储桶；本场景返回 "private-files"。
        when(storage.bucket()).thenReturn("private-files");
    }

    // 标记独立业务场景测试。
    @Test
    // 验证内联原文摘要通过后直接构造解析结果，不访问对象存储或 Tika。
    void readsVerifiedInlineContentWithoutObjectStorageOrTika() throws Exception {
        // 计算并保存 content（知识正文）："Question\nCan I return it?\n\nAnswer\nWithin seven days."。
        String content = "Question\nCan I return it?\n\nAnswer\nWithin seven days.";
        // 计算并保存 hash（内容摘要）：SHA-256 摘要算法实例。
        byte[] hash = MessageDigest.getInstance("SHA-256")
                // 按输入字节完成 SHA-256 摘要计算。
                .digest(content.getBytes(java.nio.charset.StandardCharsets.UTF_8));
        // 模拟 读取指定版本内联原文及其摘要，用于免对象存储解析。
        when(inlineDocuments.findInlineDocument(7)).thenReturn(Optional.of(
                // 提供当前测试或业务映射需要的具体数据样本：数据库内联保存的版本原文、标题及内容摘要。
                new KnowledgeVersionInlineDocument(7, "Returns", content, hash)));

        // 计算并保存 result（本次处理结果）：优先解析内联原文，否则校验并解析已登记的私有文件。
        ParsedKnowledgeDocument result = service.parseVersion(7);

        // 检查本次处理结果的知识标题；要求精确等于 "Returns"。
        assertThat(result.title()).isEqualTo("Returns");
        // 检查本次处理结果的文档页面集合，下方断言限定预期状态或数据。
        assertThat(result.pages()).singleElement().satisfies(page -> {
            // 检查页码的文档原始页码，下方断言限定预期状态或数据。
            assertThat(page.pageNumber()).isNull();
            // 检查页码的提取的正文；要求精确等于 知识正文。
            assertThat(page.text()).isEqualTo(content);
        }
        );
        // 检查本次处理结果的文档解析器版本标识；要求精确等于 "inline-text-v1"。
        assertThat(result.parserVersion()).isEqualTo("inline-text-v1");
        // 确认绝不调用：读取知识版本关联的有效私有文件及校验元数据。
        verify(repository, never()).findActiveFile(7L);
        // 确认绝不调用：打开私有对象输入流，调用者负责关闭。
        verify(storage, never()).get(any());
        // 确认绝不调用：校验请求或文件内容并转换为业务可用的数据结构。
        verify(parser, never()).parse(any(), any());
    }

    // 标记独立业务场景测试。
    @Test
    // 测试 rejectsInlineContentWhoseHashDoesNotMatch：非法输入或不允许的状态不会进入后续写入。
    void rejectsInlineContentWhoseHashDoesNotMatch() {
        // 模拟 读取指定版本内联原文及其摘要，用于免对象存储解析。
        when(inlineDocuments.findInlineDocument(7)).thenReturn(Optional.of(
                // 提供当前测试或业务映射需要的具体数据样本：数据库内联保存的版本原文、标题及内容摘要。
                new KnowledgeVersionInlineDocument(7, "Returns", "changed", new byte[32])));

        // 执行应失败的业务动作，断言其异常类型和稳定错误分类。
        assertThatThrownBy(() -> service.parseVersion(7))
                // 断言异常或对象类型为 KnowledgeDocumentParseException.class。
                .isInstanceOf(KnowledgeDocumentParseException.class)
                // 对返回对象执行更细的业务断言 error -> assertThat(((KnowledgeDocumentParseException) error).code(（稳定失败分类、业务编码或错误码）。
                .satisfies(error -> assertThat(((KnowledgeDocumentParseException) error).code())
                        // 断言实际值精确等于 "KNOWLEDGE_INLINE_CONTENT_INVALID"。
                        .isEqualTo("KNOWLEDGE_INLINE_CONTENT_INVALID"));
        // 确认绝不调用：读取知识版本关联的有效私有文件及校验元数据。
        verify(repository, never()).findActiveFile(7L);
    }

    // 标记独立业务场景测试。
    @Test
    // 验证私有原文先校验大小与摘要后解析，并在结束时清理临时副本。
    void verifiesAndParsesRegisteredPrivateFileThenDeletesTemporaryCopy() throws Exception {
        // 计算并保存 content（知识正文）："warranty details".getBytes(java.nio.charset.StandardCharsets.UTF_8)。
        byte[] content = "warranty details".getBytes(java.nio.charset.StandardCharsets.UTF_8);
        // 模拟 读取知识版本关联的有效私有文件及校验元数据；本场景返回 Optional.of(file(content, "private-files"))（文件数据、知识正文、知识上传文件状态服务）。
        when(repository.findActiveFile(7)).thenReturn(Optional.of(file(content, "private-files")));
        // 模拟 打开私有对象输入流，调用者负责关闭；本场景返回 ByteArrayInputStream 数据。
        when(storage.get("knowledge/guide.txt")).thenReturn(new ByteArrayInputStream(content));
        // 建立 parsedPath（parsedPath）：AtomicReference 数据。
        AtomicReference<Path> parsedPath = new AtomicReference<>();
        // 建立 parsed（解析结果）：解析器输出的标题、页面正文、字符统计及人工复核标记。
        ParsedKnowledgeDocument parsed = new ParsedKnowledgeDocument("Guide",
                // 使用 List 的 of 处理当前参数，结果用于本段业务约束校验。
                List.of(new ParsedKnowledgeDocument.ParsedPage(null, "warranty details")), 16);
        // 模拟 校验请求或文件内容并转换为业务可用的数据结构。
        when(parser.parse(any(Path.class), eq("txt"))).thenAnswer(invocation -> {
            // 计算并保存 path（本地文件路径）：invocation.getArgument(0)（模拟方法调用上下文）。
            Path path = invocation.getArgument(0);
            // 使用 parsedPath 的 set 处理当前参数，结果用于本段业务约束校验。
            parsedPath.set(path);
            // 检查Files.readAllBytes(path)（本地文件路径）；要求精确等于 知识正文。
            assertThat(Files.readAllBytes(path)).isEqualTo(content);
            // 返回解析结果。
            return parsed;
        }
        );

        // 检查优先解析内联原文，否则校验并解析已登记的私有文件；要求与原结果为同一对象 解析结果。
        assertThat(service.parseVersion(7)).isSameAs(parsed);
        // 检查探测对象是否存在，仅明确的不存在结果返回 false，下方断言限定预期状态或数据。
        assertThat(Files.exists(parsedPath.get())).isFalse();
    }

    // 标记独立业务场景测试。
    @Test
    // 测试 rejectsWrongBucketBeforeReadingObject：非法输入或不允许的状态不会进入后续写入。
    void rejectsWrongBucketBeforeReadingObject() throws Exception {
        // 计算并保存 content（知识正文）："abc".getBytes()。
        byte[] content = "abc".getBytes();
        // 模拟 读取知识版本关联的有效私有文件及校验元数据；本场景返回 Optional.of(file(content, "other-bucket"))（文件数据、知识正文、私有对象存储桶）。
        when(repository.findActiveFile(7)).thenReturn(Optional.of(file(content, "other-bucket")));

        // 执行应失败的业务动作，断言其异常类型和稳定错误分类。
        assertThatThrownBy(() -> service.parseVersion(7))
                // 断言异常或对象类型为 KnowledgeDocumentParseException.class。
                .isInstanceOf(KnowledgeDocumentParseException.class)
                // 对返回对象执行更细的业务断言 error -> assertThat(((KnowledgeDocumentParseException) error).code(（稳定失败分类、业务编码或错误码）。
                .satisfies(error -> assertThat(((KnowledgeDocumentParseException) error).code())
                        // 断言实际值精确等于 "KNOWLEDGE_FILE_INVALID"。
                        .isEqualTo("KNOWLEDGE_FILE_INVALID"));
        // 确认绝不调用：打开私有对象输入流，调用者负责关闭。
        verify(storage, never()).get(any());
    }

    // 标记独立业务场景测试。
    @Test
    // 测试 rejectsChangedBytesWithoutCallingParser：非法输入或不允许的状态不会进入后续写入。
    void rejectsChangedBytesWithoutCallingParser() throws Exception {
        // 计算并保存 original（original）："abc".getBytes()。
        byte[] original = "abc".getBytes();
        // 模拟 读取知识版本关联的有效私有文件及校验元数据；本场景返回 Optional.of(file(original, "private-files"))（文件数据、知识上传文件状态服务）。
        when(repository.findActiveFile(7)).thenReturn(Optional.of(file(original, "private-files")));
        // 模拟 打开私有对象输入流，调用者负责关闭；本场景返回 ByteArrayInputStream 数据。
        when(storage.get("knowledge/guide.txt")).thenReturn(new ByteArrayInputStream("abd".getBytes()));

        // 执行应失败的业务动作，断言其异常类型和稳定错误分类。
        assertThatThrownBy(() -> service.parseVersion(7))
                // 断言异常或对象类型为 KnowledgeDocumentParseException.class。
                .isInstanceOf(KnowledgeDocumentParseException.class)
                // 对返回对象执行更细的业务断言 error -> assertThat(((KnowledgeDocumentParseException) error).code(（稳定失败分类、业务编码或错误码）。
                .satisfies(error -> assertThat(((KnowledgeDocumentParseException) error).code())
                        // 断言实际值精确等于 "KNOWLEDGE_FILE_MISMATCH"。
                        .isEqualTo("KNOWLEDGE_FILE_MISMATCH"));
        // 确认绝不调用：校验请求或文件内容并转换为业务可用的数据结构。
        verify(parser, never()).parse(any(), any());
    }

    // 标记独立业务场景测试。
    @Test
    // 测试 rejectsOversizedStreamWithoutCallingParser：非法输入或不允许的状态不会进入后续写入。
    void rejectsOversizedStreamWithoutCallingParser() throws Exception {
        // 计算并保存 original（original）："abc".getBytes()。
        byte[] original = "abc".getBytes();
        // 模拟 读取知识版本关联的有效私有文件及校验元数据；本场景返回 Optional.of(file(original, "private-files"))（文件数据、知识上传文件状态服务）。
        when(repository.findActiveFile(7)).thenReturn(Optional.of(file(original, "private-files")));
        // 模拟 打开私有对象输入流，调用者负责关闭；本场景返回 ByteArrayInputStream 数据。
        when(storage.get("knowledge/guide.txt")).thenReturn(new ByteArrayInputStream("abcd".getBytes()));

        // 执行应失败的业务动作，断言其异常类型和稳定错误分类。
        assertThatThrownBy(() -> service.parseVersion(7))
                // 断言异常或对象类型为 KnowledgeDocumentParseException.class。
                .isInstanceOf(KnowledgeDocumentParseException.class)
                // 对返回对象执行更细的业务断言 error -> assertThat(((KnowledgeDocumentParseException) error).code(（稳定失败分类、业务编码或错误码）。
                .satisfies(error -> assertThat(((KnowledgeDocumentParseException) error).code())
                        // 断言实际值精确等于 "KNOWLEDGE_FILE_MISMATCH"。
                        .isEqualTo("KNOWLEDGE_FILE_MISMATCH"));
        // 确认绝不调用：校验请求或文件内容并转换为业务可用的数据结构。
        verify(parser, never()).parse(any(), any());
    }

    // 提供上传测试文件或映射数据库文件元数据。
    private KnowledgeVersionFile file(byte[] content, String bucket) throws Exception {
        // 返回知识版本绑定的私有文件位置、文件大小与内容摘要。
        return new KnowledgeVersionFile(7, bucket, "knowledge/guide.txt", "guide.txt",
                // 读取MessageDigest提供的 getInstance 值，供当前校验或结果映射使用。
                content.length, MessageDigest.getInstance("SHA-256").digest(content));
    }
}
