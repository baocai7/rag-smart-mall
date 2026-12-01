// 知识管理模块：用例编排与事务边界。
package com.example.smartmall.knowledge.application;

// 引入 FileObjectStorageService：统一使用配置桶调用对象存储，并把文件元数据状态委托给生命周期服务。
import com.example.smartmall.file.application.FileObjectStorageService;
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
// 引入 IOException：文件内容流式读写与 IO 异常。
import java.io.IOException;
// 引入 InputStream：文件内容流式读写与 IO 异常。
import java.io.InputStream;
// 引入 OutputStream：文件内容流式读写与 IO 异常。
import java.io.OutputStream;
// 引入 Files：本地临时文件、字符编码及字节处理。
import java.nio.file.Files;
// 引入 Path：本地临时文件、字符编码及字节处理。
import java.nio.file.Path;
// 引入 MessageDigest：内容 SHA-256 摘要计算。
import java.security.MessageDigest;
// 引入 NoSuchAlgorithmException：内容 SHA-256 摘要计算。
import java.security.NoSuchAlgorithmException;
// 引入 Arrays：集合、可选值及数据校验。
import java.util.Arrays;
// 引入 Locale：集合、可选值及数据校验。
import java.util.Locale;
// 引入 StandardCharsets：本地临时文件、字符编码及字节处理。
import java.nio.charset.StandardCharsets;
// 引入 Logger：业务日志记录。
import org.slf4j.Logger;
// 引入 LoggerFactory：业务日志记录。
import org.slf4j.LoggerFactory;
// 引入 Service：Spring 组件注册。
import org.springframework.stereotype.Service;

/** Reads one registered private object and verifies it before parsing. */
// 注册由 Spring 注入的业务服务。
@Service
// 优先读取内联原文，否则读取已登记私有文件，验证大小和 SHA-256 后交给解析器。
public class KnowledgeVersionDocumentService {

    // 允许上传或读取的最大文件字节数为 10 MiB，实际读流也必须检查该边界。
    private static final long MAX_SIZE_BYTES = 10L * 1024 * 1024;
    // 计算并保存 LOG（本类日志记录器）：LoggerFactory.getLogger(KnowledgeVersionDocumentService.class)。
    private static final Logger LOG = LoggerFactory.getLogger(KnowledgeVersionDocumentService.class);

    // 声明或接收 repository：知识版本有效私有文件查询仓储。
    private final KnowledgeVersionFileRepository repository;
    // 声明或接收 inlineDocuments：知识版本内联原文仓储。
    private final KnowledgeVersionInlineDocumentRepository inlineDocuments;
    // 声明或接收 storage：私有对象存储接口。
    private final FileObjectStorageService storage;
    // 声明或接收 parser：文档解析器。
    private final KnowledgeDocumentParser parser;

    // 构造KnowledgeVersionDocumentService，保存依赖或校验数据快照，供后续业务处理使用。
    public KnowledgeVersionDocumentService(KnowledgeVersionFileRepository repository,
            // 声明或接收 inlineDocuments：知识版本内联原文仓储。
            KnowledgeVersionInlineDocumentRepository inlineDocuments,
            // 声明或接收 storage：私有对象存储接口；parser：文档解析器。
            FileObjectStorageService storage, KnowledgeDocumentParser parser) {
        // 保存构造依赖：知识版本有效私有文件查询仓储。
        this.repository = repository;
        // 保存构造依赖：知识版本内联原文仓储。
        this.inlineDocuments = inlineDocuments;
        // 保存构造依赖：私有对象存储接口。
        this.storage = storage;
        // 保存构造依赖：文档解析器。
        this.parser = parser;
    }

    // 优先解析内联原文，否则校验并解析已登记的私有文件。
    public ParsedKnowledgeDocument parseVersion(long versionId) {
        // 计算并保存 inline（版本内联原文查询结果）：读取指定版本内联原文及其摘要，用于免对象存储解析。
        var inline = inlineDocuments.findInlineDocument(versionId);
        // 根据版本内联原文查询结果判断是否进入本分支（inline.isPresent())）。
        if (inline.isPresent()) {
            // 返回打开私有对象输入流，调用者负责关闭。
            return parseInline(inline.get());
        }
        // 计算并保存 file（文件数据）：读取知识版本关联的有效私有文件及校验元数据。
        KnowledgeVersionFile file = repository.findActiveFile(versionId)
                // 目标或有效身份缺失时立即报告对应错误，禁止继续后续处理。
                .orElseThrow(() -> failure("KNOWLEDGE_FILE_UNAVAILABLE",
                        "The knowledge version has no active file."));
        // 根据私有对象存储接口判断是否进入本分支（!storage.bucket().equals(file.bucket())）。
        if (!storage.bucket().equals(file.bucket())
                // 实际文件大小必须落在允许范围内；此项与上方条件共同决定是否允许继续。
                || file.sizeBytes() < 1 || file.sizeBytes() > MAX_SIZE_BYTES
                // 根据文件内容 SHA-256 摘要判断是否进入本分支（file.sha256() == null || file.sha256().length != 32)）；此项与上方条件共同决定是否允许继续。
                || file.sha256() == null || file.sha256().length != 32) {
            // 向上层传播本次失败，避免报告业务成功。
            throw failure("KNOWLEDGE_FILE_INVALID", "Knowledge file metadata is invalid.");
        }
        // 计算并保存 extension（规范化后的文件扩展名）：文件数据中的原始文件名。
        String extension = extension(file.originalName());
        // 声明或接收 temporary：上传内容的临时文件。
        Path temporary;
        // 进入本阶段可失败的业务操作，异常由下面的分类处理或收尾逻辑接管。
        try {
            // 更新 temporary（上传内容的临时文件）为本次操作专用临时文件。
            temporary = Files.createTempFile("smart-mall-knowledge-read-", ".tmp");
        }
        // 捕获流读取或临时文件 IO 失败，转换业务错误或记录清理日志。
        catch (IOException exception) {
            // 保留稳定文档解析错误分类。
            throw new KnowledgeDocumentParseException("DOCUMENT_READ_FAILED",
                    // 为当前构造或调用提供私有对象存储接口、本次捕获的异常。
                    "Temporary knowledge storage is unavailable.", exception);
        }
        // 进入本阶段可失败的业务操作，异常由下面的分类处理或收尾逻辑接管。
        try {
            // 流式读取私有对象并校验实际大小与 SHA-256 是否匹配登记元数据。
            copyAndVerify(file, temporary);
            // 返回校验请求或文件内容并转换为业务可用的数据结构。
            return parser.parse(temporary, extension);
        }
        // 无论业务成功或失败，都执行本次临时资源或心跳任务的收尾。
        finally {
            // 进入本阶段可失败的业务操作，异常由下面的分类处理或收尾逻辑接管。
            try {
                // 只清理本次临时副本，文件不存在时不影响结果。
                Files.deleteIfExists(temporary);
            }
            // 捕获流读取或临时文件 IO 失败，转换业务错误或记录清理日志。
            catch (IOException exception) {
                // 记录任务或文件标识及安全错误分类，便于排查且不输出私有文件正文。
                LOG.warn("knowledge_temporary_read_cleanup_failed versionId={} exceptionType={}",
                        // 读取本次捕获的异常提供的 getClass 值，供当前校验或结果映射使用。
                        versionId, exception.getClass().getSimpleName());
            }
        }
    }

    // 校验内联正文长度和 SHA-256 后构造不含虚构页码的解析结果。
    private ParsedKnowledgeDocument parseInline(KnowledgeVersionInlineDocument document) {
        // 计算并保存 content（知识正文）：解析后的文档中的知识正文。
        String content = document.content() == null ? "" : document.content().strip();
        // 计算并保存 bytes（待比对字节数据）：content.getBytes(StandardCharsets.UTF_8)（知识正文）。
        byte[] bytes = content.getBytes(StandardCharsets.UTF_8);
        // 根据知识正文判断是否进入本分支（content.isEmpty() || content.length() > 2_000_000）。
        if (content.isEmpty() || content.length() > 2_000_000
                // 根据内容摘要判断是否进入本分支（document.contentHash() == null || document.contentHash().length != 32）；此项与上方条件共同决定是否允许继续。
                || document.contentHash() == null || document.contentHash().length != 32
                // 根据内容摘要判断是否进入本分支（!Arrays.equals(sha256().digest(bytes), document.contentHash()))）；此项与上方条件共同决定是否允许继续。
                || !Arrays.equals(sha256().digest(bytes), document.contentHash())) {
            // 向上层传播本次失败，避免报告业务成功。
            throw failure("KNOWLEDGE_INLINE_CONTENT_INVALID",
                    "Inline knowledge content is invalid or does not match its hash.");
        }
        // 返回解析器输出的标题、页面正文、字符统计及人工复核标记。
        return new ParsedKnowledgeDocument(document.title(),
                // 使用 List 的 of 处理当前参数，结果用于本段校验内联正文长度和 SHA-256 后构造不含虚构页码的解析结果。
                java.util.List.of(new ParsedKnowledgeDocument.ParsedPage(null, content)),
                // 使用 知识正文 的 length 处理当前参数，结果用于本段校验内联正文长度和 SHA-256 后构造不含虚构页码的解析结果。
                content.length(), false, "inline-text-v1");
    }

    // 流式读取私有对象并校验实际大小与 SHA-256 是否匹配登记元数据。
    private void copyAndVerify(KnowledgeVersionFile file, Path target) {
        // 计算并保存 digest（SHA-256 摘要累积器）：sha256()（文件内容 SHA-256 摘要）。
        MessageDigest digest = sha256();
        // 计算并保存 total（总量）：0。
        long total = 0;
        // 使用 try-with-resources 管理本次输入输出流，结束时自动关闭。
        try (InputStream input = storage.get(file.objectKey());
                // 计算并保存 output（目标输出流）：临时文件输出流。
                OutputStream output = Files.newOutputStream(target)) {
            // 建立 buffer（分段读写缓冲区）：字节缓冲区。
            byte[] buffer = new byte[8192];
            // 声明或接收 read：本次实际读取的字节数。
            int read;
            // 根据分段读写缓冲区判断是否进入本分支（(read = input.read(buffer)) != -1)）。
            while ((read = input.read(buffer)) != -1) {
                // 累计实际读取字节数，后续据此校验真实流大小和上传上限。
                total += read;
                // 实际文件大小必须落在允许范围内。
                if (total > file.sizeBytes() || total > MAX_SIZE_BYTES) {
                    // 向上层传播本次失败，避免报告业务成功。
                    throw failure("KNOWLEDGE_FILE_MISMATCH", "Knowledge file size does not match its metadata.");
                }
                // 把本次字节加入 SHA-256 累积摘要。
                digest.update(buffer, 0, read);
                // 传入目标输出流的搜索索引写入与校验结果，供当前对象映射或边界校验使用。
                output.write(buffer, 0, read);
            }
        }
        // 捕获流读取或临时文件 IO 失败，转换业务错误或记录清理日志。
        catch (IOException exception) {
            // 保留稳定文档解析错误分类。
            throw new KnowledgeDocumentParseException("DOCUMENT_READ_FAILED",
                    // 为当前构造或调用提供文件数据、本次实际读取的字节数、本次捕获的异常。
                    "Knowledge file could not be read.", exception);
        }
        // 根据文件字节数判断是否进入本分支（total != file.sizeBytes() || !Arrays.equals(digest.digest(), file.sha256()))）。
        if (total != file.sizeBytes() || !Arrays.equals(digest.digest(), file.sha256())) {
            // 向上层传播本次失败，避免报告业务成功。
            throw failure("KNOWLEDGE_FILE_MISMATCH", "Knowledge file does not match its metadata.");
        }
    }

    // 从原文件名提取并转小写扩展名。
    private String extension(String name) {
        // 计算并保存 dot（文件扩展名分隔位置）：name == null ? -1 : name.lastIndexOf('.')（待校验名称）。
        int dot = name == null ? -1 : name.lastIndexOf('.');
        // 返回dot < 0 ? "" : name.substring(dot + 1).toLowerCase(Locale.ROOT)（文件扩展名分隔位置、待校验名称）。
        return dot < 0 ? "" : name.substring(dot + 1).toLowerCase(Locale.ROOT);
    }

    // 创建 SHA-256 摘要计算器，算法缺失时作为运行环境错误处理。
    private MessageDigest sha256() {
        // 进入本阶段可失败的业务操作，异常由下面的分类处理或收尾逻辑接管。
        try {
            // 返回SHA-256 摘要算法实例。
            return MessageDigest.getInstance("SHA-256");
        }
        // 运行环境不支持 SHA-256 时显式失败，禁止使用不可信摘要继续。
        catch (NoSuchAlgorithmException exception) {
            // 中止无法保证状态一致的处理。
            throw new IllegalStateException("SHA-256 is unavailable", exception);
        }
    }

    // 把稳定文档错误码、说明和原因包装为解析业务异常。
    private KnowledgeDocumentParseException failure(String code, String message) {
        // 返回携带稳定解析错误码并保留异常原因的领域异常。
        return new KnowledgeDocumentParseException(code, message);
    }
}
