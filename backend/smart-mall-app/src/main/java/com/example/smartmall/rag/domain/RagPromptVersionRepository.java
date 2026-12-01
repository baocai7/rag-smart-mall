package com.example.smartmall.rag.domain;

// 引入 Optional，提供时间、集合、数值或传输等基础类型。
import java.util.Optional;

/** Read-only port for the currently approved prompt version. */
// 只读访问当前已经批准的提示词版本，生成链路不在此修改提示词。
public interface RagPromptVersionRepository {

    // 按模板代码寻找 ACTIVE 版本；无已批准版本时返回空。
    Optional<RagPromptVersion> findActiveByTemplateCode(String templateCode);
}
