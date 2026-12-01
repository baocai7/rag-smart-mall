// 声明 com.example.smartmall.bootstrap.model 包，归属模型调用配置与额度管理。
package com.example.smartmall.bootstrap.model;

// 引入 ModelCallBudgetLimits，用于项目内模块类型。
import com.example.smartmall.shared.model.ModelCallBudgetLimits;
// 引入 *，用于Spring 框架组件与集成接口。
import org.springframework.context.annotation.*;

// 标记 Spring 配置类，用于注册下方定义的组件。
@Configuration(proxyBeanMethods=false)
// 把聊天和向量模型日调用次数配置转换为共享额度对象。
public class ModelBudgetSettingsConfiguration {
    // 把方法返回的对象注册为 Spring 组件。
    @Bean
    // 将两类模型部署调用额度包装为共享预算上限。
    ModelCallBudgetLimits deploymentModelCallBudgetLimits(ModelCallBudgetProperties properties) {
        // 创建并返回 ModelCallBudgetLimits 结果，字段值由当前表达式给出。
        return new ModelCallBudgetLimits(properties.chatCalls(),properties.embeddingCalls());
    }
}
