// 声明 com.example.smartmall.bootstrap.config 包，归属部署与组件配置。
package com.example.smartmall.bootstrap.config;

// 引入 TraceIdGenerator，用于项目内模块类型。
import com.example.smartmall.shared.trace.TraceIdGenerator;
// 引入 SecureRandom，用于密码学随机数及密钥处理。
import java.security.SecureRandom;
// 引入 Clock，用于时间表示与可替换时钟。
import java.time.Clock;
// 引入 Bean，用于Spring 框架组件与集成接口。
import org.springframework.context.annotation.Bean;
// 引入 Configuration，用于Spring 框架组件与集成接口。
import org.springframework.context.annotation.Configuration;

// 标记 Spring 配置类，用于注册下方定义的组件。
@Configuration(proxyBeanMethods = false)
// 注册统一时钟、随机数和追踪号生成器，供业务使用并便于测试替换。
public class FoundationConfiguration {

    // 把方法返回的对象注册为 Spring 组件。
    @Bean
    // 提供统一的 UTC 系统时钟。
    Clock applicationClock() {
        // 返回 `Clock.systemUTC()`，作为当前方法的处理结果。
        return Clock.systemUTC();
    }

    // 把方法返回的对象注册为 Spring 组件。
    @Bean
    // 提供密码学安全随机数生成器。
    SecureRandom secureRandom() {
        // 创建并返回 SecureRandom 结果，字段值由当前表达式给出。
        return new SecureRandom();
    }

    // 把方法返回的对象注册为 Spring 组件。
    @Bean
    // 使用统一时钟和随机数创建追踪号生成器。
    TraceIdGenerator traceIdGenerator(Clock applicationClock, SecureRandom secureRandom) {
        // 创建并返回 TraceIdGenerator 结果，字段值由当前表达式给出。
        return new TraceIdGenerator(applicationClock, secureRandom);
    }
}
