// 知识管理模块：用例编排与事务边界。
package com.example.smartmall.knowledge.application;

// 引入 Duration：UTC 时间、时长和租约截止时间计算。
import java.time.Duration;
// 引入 ConfigurationProperties：ConfigurationProperties 提供的类型或方法支持。
import org.springframework.boot.context.properties.ConfigurationProperties;
// 引入 DefaultValue：DefaultValue 提供的类型或方法支持。
import org.springframework.boot.context.properties.bind.DefaultValue;
// 引入 ConstructorBinding：ConstructorBinding 提供的类型或方法支持。
import org.springframework.boot.context.properties.bind.ConstructorBinding;

// 绑定模块配置前缀下的参数。
@ConfigurationProperties(prefix = "smart-mall.knowledge.index-worker")
// 绑定知识索引后台工作参数并限制轮询数量、心跳间隔及最长执行时间。
public record KnowledgeIndexWorkerProperties(@DefaultValue("false") boolean enabled,
        // 声明 @DefaultValue 注解所约定的框架绑定或校验行为。
        @DefaultValue("1") int jobsPerPoll, @DefaultValue("5000") long scanIntervalMs,
        // 声明 @DefaultValue 注解所约定的框架绑定或校验行为。
        @DefaultValue("10000") long initialDelayMs, @DefaultValue("20000") long heartbeatIntervalMs,
        // 声明 @DefaultValue 注解所约定的框架绑定或校验行为。
        @DefaultValue("10m") Duration maxRunTime) {
    // 通过构造器绑定配置并设置有限默认值。
    @ConstructorBinding
    // 构造KnowledgeIndexWorkerProperties，保存依赖或校验数据快照，供后续业务处理使用。
    public KnowledgeIndexWorkerProperties {
        // 更新 maxRunTime（maxRunTime）为maxRunTime == null ? Duration.ofMinutes(10) : maxRunTime。
        maxRunTime = maxRunTime == null ? Duration.ofMinutes(10) : maxRunTime;
        // 条件 jobsPerPoll < 1 || jobsPerPoll > 10 || scanIntervalMs < 1000 || initialDelayMs < 0 决定当前分支。
        if (jobsPerPoll < 1 || jobsPerPoll > 10 || scanIntervalMs < 1000 || initialDelayMs < 0
                // 条件 heartbeatIntervalMs < 1000 || heartbeatIntervalMs > 20_000 决定当前分支；此项与上方条件共同决定是否允许继续。
                || heartbeatIntervalMs < 1000 || heartbeatIntervalMs > 20_000
                // 条件 maxRunTime.compareTo(Duration.ofSeconds(5)) < 0 决定当前分支；此项与上方条件共同决定是否允许继续。
                || maxRunTime.compareTo(Duration.ofSeconds(5)) < 0
                // 条件 maxRunTime.compareTo(Duration.ofMinutes(30)) > 0) 决定当前分支；此项与上方条件共同决定是否允许继续。
                || maxRunTime.compareTo(Duration.ofMinutes(30)) > 0) {
            // 拒绝违反调用约定的参数。
            throw new IllegalArgumentException("Knowledge index worker settings are outside supported bounds.");
        }
    }

    // 构造KnowledgeIndexWorkerProperties，保存依赖或校验数据快照，供后续业务处理使用。
    public KnowledgeIndexWorkerProperties() {
        // 复用本类型主构造器，补上默认解析器版本或超时配置。
        this(false, 1, 5000, 10000, 20000, Duration.ofMinutes(10));
    }
}
