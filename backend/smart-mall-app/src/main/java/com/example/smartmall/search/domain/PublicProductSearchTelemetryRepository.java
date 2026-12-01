// 搜索领域模型、排序策略和存储端口所在包。
package com.example.smartmall.search.domain;

// 脱敏搜索遥测的追加存储端口。
public interface PublicProductSearchTelemetryRepository {
    // 追加脱敏搜索日志，保留实际模式、结果与最多20条展示快照。
    void append(PublicProductSearchTelemetry telemetry);
}
