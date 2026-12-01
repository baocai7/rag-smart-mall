// 声明 com.example.smartmall.bootstrap.config 包，归属部署与组件配置。
package com.example.smartmall.bootstrap.config;

// 引入 ConfigurationProperties，用于Spring 框架组件与集成接口。
import org.springframework.boot.context.properties.ConfigurationProperties;

// 将指定前缀下的配置绑定到当前类型。
@ConfigurationProperties(prefix = "smart-mall.deployment")
// 承载部署环境的数据库名、对象存储桶和检索索引前缀，用于环境隔离检查。
public record DeploymentResourceProperties(
        // 定义记录字段 environmentName（environmentName），类型为 String。
        String environmentName,
        // 定义记录字段 databaseName（数据库名），类型为 String。
        String databaseName,
        // 定义记录字段 minioBucket（minioBucket），类型为 String。
        String minioBucket,
        // 定义记录字段 elasticsearchIndexPrefix（elasticsearchIndexPrefix），类型为 String。
        String elasticsearchIndexPrefix) {
}
