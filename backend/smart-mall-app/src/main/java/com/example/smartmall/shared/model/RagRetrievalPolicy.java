// 声明 com.example.smartmall.shared.model 包，归属模型调用配置与额度管理。
package com.example.smartmall.shared.model;

// 引入 Objects，用于集合、空值包装或通用工具。
import java.util.Objects;

/** One coherent configuration observation, captured before an answer's knowledge retrieval stage. */
// 将回答引用上限与知识检索配置组合为同一份 RAG 策略。
public record RagRetrievalPolicy(AnswerCitationLimit citations, KnowledgeRetrievalSettings retrieval) {
    // 构造当前对象，保存传入依赖或字段；具体空值检查和默认值处理见方法体。
    public RagRetrievalPolicy { Objects.requireNonNull(citations); Objects.requireNonNull(retrieval); }
    // 创建当前类型约定的默认值；具体数值在返回表达式中定义。
    public static RagRetrievalPolicy defaults() { return new RagRetrievalPolicy(new AnswerCitationLimit(5),KnowledgeRetrievalSettings.defaults()); }
}
