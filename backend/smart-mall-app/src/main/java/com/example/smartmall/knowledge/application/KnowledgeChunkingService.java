// 知识管理模块：用例编排与事务边界。
package com.example.smartmall.knowledge.application;

// 引入 KnowledgeChunk：含原始页码、正文和摘要的分块结果。
import com.example.smartmall.knowledge.domain.KnowledgeChunk;
// 引入 KnowledgeDocumentParseException：携带稳定解析错误码并保留异常原因的领域异常。
import com.example.smartmall.knowledge.domain.KnowledgeDocumentParseException;
// 引入 ParsedKnowledgeDocument：解析器输出的标题、页面正文、字符统计及人工复核标记。
import com.example.smartmall.knowledge.domain.ParsedKnowledgeDocument;
// 引入 ParsedPage：ParsedPage 提供的类型或方法支持。
import com.example.smartmall.knowledge.domain.ParsedKnowledgeDocument.ParsedPage;
// 引入 StandardCharsets：本地临时文件、字符编码及字节处理。
import java.nio.charset.StandardCharsets;
// 引入 MessageDigest：内容 SHA-256 摘要计算。
import java.security.MessageDigest;
// 引入 NoSuchAlgorithmException：内容 SHA-256 摘要计算。
import java.security.NoSuchAlgorithmException;
// 引入 ArrayList：集合、可选值及数据校验。
import java.util.ArrayList;
// 引入 HexFormat：集合、可选值及数据校验。
import java.util.HexFormat;
// 引入 List：集合、可选值及数据校验。
import java.util.List;
// 引入 Service：Spring 组件注册。
import org.springframework.stereotype.Service;

// 注册由 Spring 注入的业务服务。
@Service
// 逐页规范化正文，以估算 800 token 为目标并保留约 120 token 重叠，生成带页码和摘要的稳定片段。
public class KnowledgeChunkingService {

    // 分块的目标长度约为 800 token。
    static final int TARGET_TOKENS = 800;
    // 相邻片段目标重叠约 120 token，保留跨片段上下文。
    static final int OVERLAP_TOKENS = 120;
    // 使用每四字符约一个 token 的估算比例。
    private static final int CHARS_PER_TOKEN = 4;
    // 用目标 token 数和字符估算比例计算片段字符窗口。
    private static final int TARGET_CHARS = TARGET_TOKENS * CHARS_PER_TOKEN;
    // 用重叠 token 数和字符估算比例计算重叠窗口。
    private static final int OVERLAP_CHARS = OVERLAP_TOKENS * CHARS_PER_TOKEN;

    // 逐页按目标长度及重叠窗口生成可追溯知识片段。
    public List<KnowledgeChunk> chunk(ParsedKnowledgeDocument document) {
        // 需人工复核的文档不进入自动分块或索引。
        if (document.requiresReview()) {
            // 保留稳定文档解析错误分类。
            throw new KnowledgeDocumentParseException("DOCUMENT_NEEDS_REVIEW",
                    "Knowledge document requires manual review before chunking.");
        }
        // 建立 chunks（含原始页码、正文和摘要的分块结果查询结果集合）：可变结果列表。
        List<KnowledgeChunk> chunks = new ArrayList<>();
        // 计算并保存 chunkNo（从 1 起的片段序号）：1。
        int chunkNo = 1;
        // 逐项处理解析后的文档的文档页面集合，当前项为 page（页码）。
        for (ParsedPage page : document.pages()) {
            // 计算并保存 normalized（规范化后的值）：页码中的提取的正文。
            String normalized = normalize(page.text());
            // 根据规范化后的值判断是否进入本分支（normalized.isEmpty())）。
            if (normalized.isEmpty()) {
                // 跳过当前不需要处理的条目，继续检查后续候选。
                continue;
            }
            // 计算并保存 start（当前分块起点）：0。
            int start = 0;
            // 根据规范化后的值判断是否进入本分支（start < normalized.length())）。
            while (start < normalized.length()) {
                // 计算并保存 end（当前分块终点）：Math.min(start + TARGET_CHARS, normalized.length())（当前分块起点、规范化后的值）。
                int end = Math.min(start + TARGET_CHARS, normalized.length());
                // 根据规范化后的值判断是否进入本分支（end < normalized.length())）。
                if (end < normalized.length()) {
                    // 计算并保存 boundary（可用的单词边界）：normalized.lastIndexOf(' ', end)（规范化后的值、当前分块终点）。
                    int boundary = normalized.lastIndexOf(' ', end);
                    // 根据可用的单词边界判断是否进入本分支（boundary > start + TARGET_CHARS / 2)）。
                    if (boundary > start + TARGET_CHARS / 2) {
                        // 更新 end（当前分块终点）为可用的单词边界。
                        end = boundary;
                    }
                }
                // 计算并保存 content（知识正文）：normalized.substring(start, end).strip()（规范化后的值、当前分块起点、当前分块终点）。
                String content = normalized.substring(start, end).strip();
                // 根据知识正文判断是否进入本分支（!content.isEmpty())）。
                if (!content.isEmpty()) {
                    // 将当前数据追加到结果集合或按顺序排列的 SQL 绑定参数。
                    chunks.add(new KnowledgeChunk(chunkNo++, page.pageNumber(), content, sha256(content)));
                }
                // 根据规范化后的值判断是否进入本分支（end >= normalized.length())）。
                if (end >= normalized.length()) {
                    // 当前窗口或校验已经完成，退出本层循环。
                    break;
                }
                // 计算并保存 overlapStart（保留重叠文本后的候选起点）：Math.max(start + 1, end - OVERLAP_CHARS)（当前分块起点、当前分块终点）。
                int overlapStart = Math.max(start + 1, end - OVERLAP_CHARS);
                // 更新 start（当前分块起点）为nextWordBoundary(normalized, overlapStart)（规范化后的值、保留重叠文本后的候选起点）。
                start = nextWordBoundary(normalized, overlapStart);
            }
        }
        // 返回集合的不可变副本。
        return List.copyOf(chunks);
    }

    // 去除正文空字符并合并重复空白，稳定分块结果。
    static String normalize(String value) {
        // 根据待校验值判断是否进入本分支（value == null || value.isBlank())）。
        if (value == null || value.isBlank()) {
            // 返回""。
            return "";
        }
        // 返回value.replace('U+0000', ' ')（待校验值）。
        return value.replace('\u0000', ' ')
                // 规范化正文中的控制字符、换行或重复空白，保证稳定分块与摘要。
                .replaceAll("[\\t\\r\\n\\f]+", " ")
                // 规范化正文中的控制字符、换行或重复空白，保证稳定分块与摘要。
                .replaceAll(" {2,}", " ")
                // 去除文本边缘空白，保留正文内部的有效内容。
                .strip();
    }

    // 在重叠窗口起点之后寻找下一个空格边界，避免从单词中间开始。
    private int nextWordBoundary(String value, int index) {
        // 计算并保存 boundary（可用的单词边界）：value.indexOf(' ', index)（待校验值、当前数组或字符下标）。
        int boundary = value.indexOf(' ', index);
        // 返回boundary < 0 ? index : boundary + 1（可用的单词边界、当前数组或字符下标）。
        return boundary < 0 ? index : boundary + 1;
    }

    // 创建 SHA-256 摘要计算器，算法缺失时作为运行环境错误处理。
    private String sha256(String value) {
        // 进入本阶段可失败的业务操作，异常由下面的分类处理或收尾逻辑接管。
        try {
            // 返回将摘要字节转成十六进制文本。
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    // 按输入字节完成 SHA-256 摘要计算。
                    .digest(value.getBytes(StandardCharsets.UTF_8)));
        }
        // 运行环境不支持 SHA-256 时显式失败，禁止使用不可信摘要继续。
        catch (NoSuchAlgorithmException exception) {
            // 中止无法保证状态一致的处理。
            throw new IllegalStateException("SHA-256 is unavailable", exception);
        }
    }
}
