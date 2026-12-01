// 声明FAQ 主记录摘要所在的 Java 包，限定该类型在模块中的分层位置。
package com.example.smartmall.faq.domain;

// 引入 LocalDateTime：处理业务时间、时区及有效期。
import java.time.LocalDateTime;

// 通过构造器接收FAQ 主记录摘要所需依赖，并保存供后续业务调用。
public record FaqSummary(
        // 接收记录 ID，供本方法或记录组件使用。
        long id,
        // 接收FAQ 业务编号，供本方法或记录组件使用。
        String faqCode,
        // 接收productId，供本方法或记录组件使用。
        Long productId,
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
}
