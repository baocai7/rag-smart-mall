// 声明 com.example.smartmall.bootstrap.security 包，归属安全配置与认证适配。
package com.example.smartmall.bootstrap.security;

// 引入 ConfigurationProperties，用于Spring 框架组件与集成接口。
import org.springframework.boot.context.properties.ConfigurationProperties;

// 将指定前缀下的配置绑定到当前类型。
@ConfigurationProperties(prefix = "smart-mall.security.secrets")
// 声明安全配置的绑定结构；这里只保存注入值，密钥的解析和使用由对应安全组件负责。
public record SecuritySecretsProperties(
        // 定义记录字段 jwtPrivateKey（jwtPrivateKey），类型为 String。
        String jwtPrivateKey,
        // 定义记录字段 jwtPublicKey（jwtPublicKey），类型为 String。
        String jwtPublicKey,
        // 定义记录字段 piiEncryptionKey（piiEncryptionKey），类型为 String。
        String piiEncryptionKey,
        // 定义记录字段 piiHmacKey（piiHmacKey），类型为 String。
        String piiHmacKey) {
}
