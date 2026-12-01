// 声明 com.example.smartmall.shared.model 包，归属模型调用配置与额度管理。
package com.example.smartmall.shared.model;

/** HTTP requests in a Redis UTC hour; guest peers and authenticated users have separate ledgers. */
// 保存游客与登录用户的小时请求额度，并校验范围及二者大小关系。
public record AssistantRequestRateLimits(int guestRequestsPerHour, int userRequestsPerHour) {
    // 构造当前对象时校验参数边界，并按实现保存或复制字段。
    public AssistantRequestRateLimits {
        // 根据 `guestRequestsPerHour < 1 || guestRequestsPerHour > 10000 || userRequestsPerHour <= guestRequestsPerHour || us…` 决定是否执行此分支。
        if (guestRequestsPerHour < 1 || guestRequestsPerHour > 10_000
                // 将当前条件作为另一种可接受情况：userRequestsPerHour <= guestRequestsPerHour || userRequestsPerHour > 100_000) {。
                || userRequestsPerHour <= guestRequestsPerHour || userRequestsPerHour > 100_000) {
            // 抛出指定异常并终止当前流程，由调用方或统一异常处理器处理。
            throw new IllegalArgumentException("Guest requests must be 1..10000 and user requests must be greater, up to 100000.");
        }
    }
}
