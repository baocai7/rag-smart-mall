// RAG 应用服务所在的包；应用层在此组织业务流程与端口调用。
package com.example.smartmall.rag.application;

// 引入领域契约和快照类型，用于表达业务事实及其校验规则。
import com.example.smartmall.rag.domain.RagPromptVersion;
// 引入领域契约和快照类型，用于表达业务事实及其校验规则。
import com.example.smartmall.rag.domain.RagPromptVersionRepository;
// 将业务服务注册到 Spring 容器。
import org.springframework.stereotype.Service;

/** Resolves an approved prompt without exposing database details to orchestration. */
// 由 Spring 管理此服务或组件，供其他应用流程注入使用。
@Service
// 按购物 RAG 模板编码读取已启用提示词；不存在时明确失败。
public class RagPromptVersionService implements RagPromptVersionProvider {

    // 保存当前模块持久化端口。
    private final RagPromptVersionRepository repository;

    // 通过构造器装配此流程所需依赖，具体责任见各字段说明。
    public RagPromptVersionService(RagPromptVersionRepository repository) {
        // 装配当前模块持久化端口。
        this.repository = repository;
    }

    @Override
    // 读取当前已启用的购物 RAG 模板版本，不使用静默兜底。
    public RagPromptVersion activeShoppingRag() {
        // 按固定模板编码查询已启用版本，不存在时由后续异常明确拒绝。
        return repository.findActiveByTemplateCode(RagPromptVersion.SHOPPING_RAG_TEMPLATE)
                .orElseThrow(() -> new IllegalStateException("Active shopping prompt is unavailable."));
    }
}
