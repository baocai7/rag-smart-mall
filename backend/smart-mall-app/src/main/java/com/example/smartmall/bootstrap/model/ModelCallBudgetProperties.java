// 声明 com.example.smartmall.bootstrap.model 包，归属模型调用配置与额度管理。
package com.example.smartmall.bootstrap.model;

// 引入 ConfigurationProperties，用于Spring 框架组件与集成接口。
import org.springframework.boot.context.properties.ConfigurationProperties;
// 引入 DefaultValue，用于Spring 框架组件与集成接口。
import org.springframework.boot.context.properties.bind.DefaultValue;
// 引入 ConstructorBinding，用于Spring 框架组件与集成接口。
import org.springframework.boot.context.properties.bind.ConstructorBinding;

// 将指定前缀下的配置绑定到当前类型。
@ConfigurationProperties(prefix = "smart-mall.model.daily-budget")
// 绑定模型日调用额度并校验范围；零额度表示该类模型调用没有可用预算。
public record ModelCallBudgetProperties(@DefaultValue("200") int chatCalls,
        // 在未显式配置该字段时使用声明的默认值。
        @DefaultValue("1000") int embeddingCalls) {
    // 使用 ConstructorBinding 元数据，按注解参数配置当前类型、方法或字段。
    @ConstructorBinding
    // 构造当前对象时校验参数边界，并按实现保存或复制字段。
    public ModelCallBudgetProperties {
        // 检查 `chatCalls < 0 || chatCalls > 1000000 || embeddingCalls < 0 || embeddingCalls > 1000000`；条件满足时拒绝当前输入或状态。
        if (chatCalls < 0 || chatCalls > 1_000_000 || embeddingCalls < 0 || embeddingCalls > 1_000_000) {
            // 抛出指定异常并终止当前流程，由调用方或统一异常处理器处理。
            throw new IllegalArgumentException("Daily model call limits must be between 0 and 1000000.");
        }
    }

    // 构造当前对象，保存传入依赖或字段；具体空值检查和默认值处理见方法体。
    public ModelCallBudgetProperties() { this(200, 1000); }
}
