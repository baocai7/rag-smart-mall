// 声明平台告警事件所在的 Java 包，限定该类型在模块中的分层位置。
package com.example.smartmall.admin.domain;

// 引入 BigDecimal，用于本文件的类型声明与实现依赖。
import java.math.BigDecimal;
// 引入 LocalDateTime：处理业务时间、时区及有效期。
import java.time.LocalDateTime;

// 通过构造器接收平台告警事件所需依赖，并保存供后续业务调用。
public record AlertEvent(long id, String alertCode, String severity, String component,
        // 接收状态编码、告警指标实际值、告警阈值、请求链路标识，供本方法或记录组件使用。
        String status, BigDecimal metricValue, BigDecimal thresholdValue, String traceId,
        // 接收告警摘要、告警确认人 ID、告警确认时间，供本方法或记录组件使用。
        String summary, Long acknowledgedBy, LocalDateTime acknowledgedAt,
        // 接收告警关闭时间、记录创建时间，供本方法或记录组件使用。
        LocalDateTime closedAt, LocalDateTime createdAt) {}
