// 声明FAQ 问答与审核流程所在的 Java 包，限定该类型在模块中的分层位置。
package com.example.smartmall.faq.api;

// 引入 FaqSummary：FAQ 问答模块提供的类型或工具。
import com.example.smartmall.faq.domain.FaqSummary;
// 引入 LocalDateTime：处理业务时间、时区及有效期。
import java.time.LocalDateTime;

// 通过构造器接收FAQ 问答与审核流程所需依赖，并保存供后续业务调用。
public record FaqResponse(
        // 接收记录 ID，供本方法或记录组件使用。
        String id,
        // 接收FAQ 业务编号，供本方法或记录组件使用。
        String faqCode,
        // 接收productId，供本方法或记录组件使用。
        String productId,
        // 接收FAQ 标题，供本方法或记录组件使用。
        String title,
        // 接收状态编码，供本方法或记录组件使用。
        String status,
        // 接收版本号，供本方法或记录组件使用。
        int version,
        // 接收当前生效问答版本号，供本方法或记录组件使用。
        Integer activeVersionNo,
        // 接收最新问答版本号，供本方法或记录组件使用。
        Integer latestVersionNo,
        // 接收最新问答版本状态，供本方法或记录组件使用。
        String latestVersionStatus,
        // 接收记录更新时间，供本方法或记录组件使用。
        LocalDateTime updatedAt) {

    // 将业务层对象映射为接口响应。
    static FaqResponse from(FaqSummary value) {
        // 构造并返回FAQ 问答与审核流程对象，字段按下方实参组织。
        return new FaqResponse(Long.toUnsignedString(value.id()), value.faqCode(),
                // 传入根据当前数据与业务边界比较所得的判定选择空值或ID 的无符号十进制文本，避免前端数字精度丢失，对应上方调用或结果构造中的参数。
                value.productId() == null ? null : Long.toUnsignedString(value.productId()),
                // 传入当前待校验值中的FAQ 标题、当前待校验值中的状态编码、当前待校验值中的版本号、当前待校验值中的当前生效问答版本号，按上方方法或记录构造器的参数顺序绑定。
                value.title(), value.status(), value.version(), value.activeVersionNo(),
                // 传入当前待校验值中的最新问答版本号、当前待校验值中的最新问答版本状态、当前待校验值中的记录更新时间，按上方方法或记录构造器的参数顺序绑定。
                value.latestVersionNo(), value.latestVersionStatus(), value.updatedAt());
    }
}
