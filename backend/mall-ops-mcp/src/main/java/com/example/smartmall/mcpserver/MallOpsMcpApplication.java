// 声明 com.example.smartmall.mcpserver 包，归属当前模块的共享类型或启动入口。
package com.example.smartmall.mcpserver;

// 引入 SpringApplication，用于Spring 框架组件与集成接口。
import org.springframework.boot.SpringApplication;
// 引入 SpringBootApplication，用于Spring 框架组件与集成接口。
import org.springframework.boot.autoconfigure.SpringBootApplication;
// 引入 ConfigurationPropertiesScan，用于Spring 框架组件与集成接口。
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

// 标记 Spring Boot 启动配置，启用自动配置和当前包下的组件扫描。
@SpringBootApplication
// 扫描并注册配置属性类型，把配置文件映射到强类型对象。
@ConfigurationPropertiesScan
// 启动独立的 MCP 服务进程，并扫描该服务的配置属性；具体工具开关与访问策略由配置类控制。
public class MallOpsMcpApplication {

    // 启动当前程序；具体启动参数由 args 传入。
    public static void main(String[] args) {
        // 启动 Spring 应用上下文并加载命令行参数。
        SpringApplication.run(MallOpsMcpApplication.class, args);
    }
}
