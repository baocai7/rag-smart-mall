// 声明 com.example.smartmall.test 包，归属测试辅助对象。
package com.example.smartmall.test;

// 引入 List，用于集合、空值包装或通用工具。
import java.util.List;

/** Synthetic historical values, independent of the production public vocabulary. */
// 提供知识处理失败的合成诊断值和对外错误文案，检查错误脱敏及错误码映射。
public final class KnowledgeFailureFixtures {
    // 限制直接构造；该类型仅通过静态常量或静态方法使用。
    private KnowledgeFailureFixtures(){}
    // 定义 DIAGNOSTIC 常量，供当前实现统一引用；具体取值见初始化表达式。
    public static final String DIAGNOSTIC="synthetic-private-diagnostic jdbc:mysql://synthetic.invalid/db object=synthetic-private-key authorization=synthetic-secret trace=synthetic-internal-trace";
    // 声明 Failure record 类型，字段与方法由下方结构定义。
    public record Failure(String storedCode,String publicCode,String publicMessage){}
    // 构造允许公开映射的已知知识处理错误样例。
    public static List<Failure> known(){return List.of(
        // 构造允许公开映射的已知知识处理错误样例。
        known("DOCUMENT_PARSE_FAILED","Knowledge document could not be parsed."),
        // 构造允许公开映射的已知知识处理错误样例。
        known("DOCUMENT_NEEDS_REVIEW","Knowledge document requires manual review."),
        // 构造允许公开映射的已知知识处理错误样例。
        known("UNSUPPORTED_DOCUMENT","Knowledge document format is unsupported."),
        // 构造允许公开映射的已知知识处理错误样例。
        known("DOCUMENT_SIZE_LIMIT","Knowledge document exceeds the size limit."),
        // 构造允许公开映射的已知知识处理错误样例。
        known("DOCUMENT_TYPE_MISMATCH","Knowledge document type could not be verified."),
        // 构造允许公开映射的已知知识处理错误样例。
        known("DOCUMENT_PAGE_LIMIT","Knowledge document exceeds the page limit."),
        // 构造允许公开映射的已知知识处理错误样例。
        known("DOCUMENT_CHARACTER_LIMIT","Knowledge document exceeds the character limit."),
        // 构造允许公开映射的已知知识处理错误样例。
        known("KNOWLEDGE_INDEX_TIMEOUT","Knowledge indexing timed out."),
        // 构造允许公开映射的已知知识处理错误样例。
        known("MODEL_DAILY_CALL_LIMIT","The daily model call limit has been reached."),
        // 构造允许公开映射的已知知识处理错误样例。
        known("MODEL_QUOTA_EXHAUSTED","The model quota has been exhausted."),
        // 构造允许公开映射的已知知识处理错误样例。
        known("EMBEDDING_DIMENSION_MISMATCH","Embedding dimensions do not match the index."),
        // 构造允许公开映射的已知知识处理错误样例。
        known("EMBEDDING_UNAVAILABLE","Embedding service is currently unavailable."),
        // 构造允许公开映射的已知知识处理错误样例。
        known("KNOWLEDGE_DEPENDENCY_UNAVAILABLE","Knowledge indexing dependencies are currently unavailable."),
        // 构造允许公开映射的已知知识处理错误样例。
        known("KNOWLEDGE_INDEX_FAILED","Knowledge indexing could not be completed."),
        // 构造允许公开映射的已知知识处理错误样例。
        known("KNOWLEDGE_LEASE_EXPIRED","Knowledge index worker lease expired and the retry budget is exhausted."),
        // 构造允许公开映射的已知知识处理错误样例。
        known("DOCUMENT_READ_FAILED","Knowledge document could not be read."),
        // 构造允许公开映射的已知知识处理错误样例。
        known("KNOWLEDGE_FILE_UNAVAILABLE","Knowledge file is currently unavailable."),
        // 构造允许公开映射的已知知识处理错误样例。
        known("KNOWLEDGE_FILE_INVALID","Knowledge file metadata is invalid."),
        // 构造允许公开映射的已知知识处理错误样例。
        known("KNOWLEDGE_FILE_MISMATCH","Knowledge file does not match its metadata."),
        // 构造允许公开映射的已知知识处理错误样例。
        known("KNOWLEDGE_INLINE_CONTENT_INVALID","Inline knowledge content could not be verified."),
        // 构造允许公开映射的已知知识处理错误样例。
        known("KNOWLEDGE_SOURCE_DISABLED","Knowledge source is disabled."));}
    // 构造允许公开映射的已知知识处理错误样例。
    private static Failure known(String code,String message){return new Failure(code,code,message);}
    // 列出不应直接公开映射的未知或格式异常错误码样例。
    public static List<Failure> unknown(){return List.of("SYNTHETIC_PROVIDER_FAILURE","document_parse_failed"," DOCUMENT_PARSE_FAILED","DOCUMENT_PARSE_FAILED ","DOCUMENT_PARSE_FAILED\nsynthetic",""," ","provider=https://synthetic.invalid/token").stream().map(code->new Failure(code,"KNOWLEDGE_INDEX_FAILED","Knowledge indexing could not be completed.")).toList();}
}
