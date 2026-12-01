// 声明FAQ 分页结果所在的 Java 包，限定该类型在模块中的分层位置。
package com.example.smartmall.faq.api;

// 引入 FaqPage：FAQ 问答模块提供的类型或工具。
import com.example.smartmall.faq.domain.FaqPage;
// 引入 List：使用集合、可选值、编码及文本工具。
import java.util.List;

// 通过构造器接收FAQ 分页结果所需依赖，并保存供后续业务调用。
public record FaqPageResponse(List<FaqResponse> items, long total, int page, int size) {
    // 将业务层对象映射为接口响应。
    static FaqPageResponse from(FaqPage value) {
        // 构造并返回FAQ 分页结果对象，字段按下方实参组织。
        return new FaqPageResponse(value.items().stream().map(FaqResponse::from).toList(),
                // 传入当前待校验值中的匹配记录总数、当前待校验值中的页码、当前待校验值中的每页条数，按上方方法或记录构造器的参数顺序绑定。
                value.total(), value.page(), value.size());
    }
}
