// 声明 com.example.smartmall.bootstrap.config 包，归属部署与组件配置。
package com.example.smartmall.bootstrap.config;

// 引入 AnswerCitationDefaults，用于项目内模块类型。
import com.example.smartmall.rag.application.AnswerCitationDefaults;
// 引入 AnswerCitationLimit，用于项目内模块类型。
import com.example.smartmall.shared.model.AnswerCitationLimit;
// 引入 EnableConfigurationProperties，用于Spring 框架组件与集成接口。
import org.springframework.boot.context.properties.EnableConfigurationProperties;
// 引入 *，用于Spring 框架组件与集成接口。
import org.springframework.context.annotation.*;

// 标记 Spring 配置类，用于注册下方定义的组件。
@Configuration(proxyBeanMethods=false)
// 使用 EnableConfigurationProperties 元数据，按注解参数配置当前类型、方法或字段。
@EnableConfigurationProperties(AnswerCitationDefaults.class)
// 把部署配置中的引用上限注册为共享类型，供检索策略与回答生成读取。
public class AnswerCitationConfiguration {
    // 把方法返回的对象注册为 Spring 组件。
    @Bean AnswerCitationLimit answerCitationDefault(AnswerCitationDefaults defaults){return defaults.limit();}
}
