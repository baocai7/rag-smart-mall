// 知识管理模块：领域数据、业务策略与持久化端口。
package com.example.smartmall.knowledge.domain;

// 携带稳定解析错误码并保留异常原因的领域异常。
public class KnowledgeDocumentParseException extends RuntimeException {

    // 异常序列化兼容标识。
    private static final long serialVersionUID = 1L;
    // 声明或接收 code：业务编码或错误码。
    private final String code;

    // 构造KnowledgeDocumentParseException，保存依赖或校验数据快照，供后续业务处理使用。
    public KnowledgeDocumentParseException(String code, String message) {
        // 为当前构造或调用提供错误说明。
        super(message);
        // 保存构造依赖：业务编码或错误码。
        this.code = code;
    }

    // 构造KnowledgeDocumentParseException，保存依赖或校验数据快照，供后续业务处理使用。
    public KnowledgeDocumentParseException(String code, String message, Throwable cause) {
        // 为当前构造或调用提供错误说明、异常原始原因。
        super(message, cause);
        // 保存构造依赖：业务编码或错误码。
        this.code = code;
    }

    // 提取或归一化稳定错误分类，避免暴露底层异常内容。
    public String code() {
        // 返回业务编码或错误码。
        return code;
    }
}
