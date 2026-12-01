// 声明FAQ 分页结果所在的 Java 包，限定该类型在模块中的分层位置。
package com.example.smartmall.faq.domain;

// 引入 List：使用集合、可选值、编码及文本工具。
import java.util.List;

// 通过构造器接收FAQ 分页结果所需依赖，并保存供后续业务调用。
public record FaqPage(List<FaqSummary> items, long total, int page, int size) {
    // 在紧凑构造器中检查或防御性复制记录组件，保护快照内部状态。
    public FaqPage {
        // 更新FAQ 主记录摘要列表为集合的不可变副本，防止外部修改快照。
        items = List.copyOf(items);
    }
}
