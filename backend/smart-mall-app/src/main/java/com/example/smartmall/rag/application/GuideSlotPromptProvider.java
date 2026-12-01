// RAG 应用服务所在的包；应用层在此组织业务流程与端口调用。
package com.example.smartmall.rag.application;

// 显式表达不存在的模板或归属信息。
import java.util.Optional;

// 提供偏好提取模板及其版本号，使提案能记录实际使用的提示词来源。
public interface GuideSlotPromptProvider {
    // 用于读取已启用导购模板的固定编码。
    String TEMPLATE_CODE="GUIDE_SLOT_EXTRACTION";
    // 读取当前已启用的偏好提取模板及版本，缺少模板时返回空。
    Optional<Prompt> active();
    // 保存已校验提示词正文及其证据或工具数量。
    record Prompt(long id,int version,String content) {
        // 构造不可变快照时执行必要校验，拒绝不完整或越界事实。
        public Prompt {
            // 要求模板有正数身份与版本，正文非空且不超过一万二千字符。
            if (id<=0 || version<=0 || content==null || content.isBlank() || content.length()>12000) {
                // 拒绝不符合该业务对象或参数契约的输入。
                throw new IllegalArgumentException("Invalid guide extraction prompt.");
            }
        }
    }
}
