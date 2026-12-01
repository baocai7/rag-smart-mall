// 知识管理模块：领域数据、业务策略与持久化端口。
package com.example.smartmall.knowledge.domain;

// 引入 List：集合、可选值及数据校验。
import java.util.List;

// 解析器输出的标题、页面正文、字符统计及人工复核标记。
public record ParsedKnowledgeDocument(String title, List<ParsedPage> pages,
        // 声明或接收 charCount：文档字符数；requiresReview：requiresReview；parserVersion：文档解析器版本标识。
        int charCount, boolean requiresReview, String parserVersion) {

    // 构造ParsedKnowledgeDocument，保存依赖或校验数据快照，供后续业务处理使用。
    public ParsedKnowledgeDocument(String title, List<ParsedPage> pages, int charCount) {
        // 复用本类型主构造器，补上默认解析器版本或超时配置。
        this(title, pages, charCount, false, "tika-pdfbox-v1");
    }

    // 构造ParsedKnowledgeDocument，保存依赖或校验数据快照，供后续业务处理使用。
    public ParsedKnowledgeDocument(String title, List<ParsedPage> pages,
            // 声明或接收 charCount：文档字符数；requiresReview：requiresReview。
            int charCount, boolean requiresReview) {
        // 复用本类型主构造器，补上默认解析器版本或超时配置。
        this(title, pages, charCount, requiresReview, "tika-pdfbox-v1");
    }

    // 构造ParsedKnowledgeDocument，保存依赖或校验数据快照，供后续业务处理使用。
    public ParsedKnowledgeDocument {
        // 保存集合不可变副本，避免外部修改已经核验的业务快照。
        pages = List.copyOf(pages);
        // 更新 parserVersion（文档解析器版本标识）为parserVersion == null ? "" : parserVersion.strip()（文档解析器版本标识）。
        parserVersion = parserVersion == null ? "" : parserVersion.strip();
        // 根据文档解析器版本标识判断是否进入本分支（parserVersion.isEmpty() || parserVersion.length() > 64)）。
        if (parserVersion.isEmpty() || parserVersion.length() > 64) {
            // 拒绝违反调用约定的参数。
            throw new IllegalArgumentException("parserVersion must contain 1 to 64 characters");
        }
    }

    // 原始页码及本页正文，非分页格式保留空页码。
    public record ParsedPage(Integer pageNumber, String text) {
    }
}
