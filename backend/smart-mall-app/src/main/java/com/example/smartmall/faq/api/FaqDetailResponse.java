// 声明FAQ 详情及版本列表所在的 Java 包，限定该类型在模块中的分层位置。
package com.example.smartmall.faq.api;

// 引入 FaqDetail：FAQ 问答模块提供的类型或工具。
import com.example.smartmall.faq.domain.FaqDetail;
// 引入 List：使用集合、可选值、编码及文本工具。
import java.util.List;

// 通过构造器接收FAQ 详情及版本列表所需依赖，并保存供后续业务调用。
public record FaqDetailResponse(FaqResponse faq, List<FaqVersionResponse> versions) {
    // 将业务层对象映射为接口响应。
    static FaqDetailResponse from(FaqDetail value) {
        // 构造并返回FAQ 详情及版本列表对象，字段按下方实参组织。
        return new FaqDetailResponse(FaqResponse.from(value.faq()),
                // 传入按映射、过滤或排序规则处理后的集合，对应上方调用或结果构造中的参数。
                value.versions().stream().map(FaqVersionResponse::from).toList());
    }
}
