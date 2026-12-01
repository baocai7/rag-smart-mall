// 声明FAQ 详情及版本列表所在的 Java 包，限定该类型在模块中的分层位置。
package com.example.smartmall.faq.domain;

// 引入 List：使用集合、可选值、编码及文本工具。
import java.util.List;

// 通过构造器接收FAQ 详情及版本列表所需依赖，并保存供后续业务调用。
public record FaqDetail(FaqSummary faq, List<FaqVersionSummary> versions) {
    // 在紧凑构造器中检查或防御性复制记录组件，保护快照内部状态。
    public FaqDetail {
        // 更新FAQ 历史版本为集合的不可变副本，防止外部修改快照。
        versions = List.copyOf(versions);
    }
}
