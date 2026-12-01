// RAG 应用服务所在的包；应用层在此组织业务流程与端口调用。
package com.example.smartmall.rag.application;

// 引入领域契约和快照类型，用于表达业务事实及其校验规则。
import com.example.smartmall.rag.domain.RagPromptVersion;

// 约束为单一抽象方法，允许通过 lambda 注入实现。
@FunctionalInterface
// 抽象当前购物 RAG 提示词版本的获取方式。
public interface RagPromptVersionProvider {

    // 获取当前已启用的购物知识问答提示词版本。
    RagPromptVersion activeShoppingRag();
}
