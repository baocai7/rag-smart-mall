// 声明公开搜索的客户端地址指纹所在的 Java 包，限定该类型在模块中的分层位置。
package com.example.smartmall.auth.application;

// 引入 SensitiveValueHasher：认证、用户和权限模块提供的类型或工具。
import com.example.smartmall.auth.domain.SensitiveValueHasher;
// 引入 HexFormat：使用集合、可选值、编码及文本工具。
import java.util.HexFormat;
// 引入 Service：将实现注册为 Spring 管理的组件。
import org.springframework.stereotype.Service;

/** Exposes a purpose-separated address fingerprint without exposing the HMAC adapter. */
// 将应用服务交给 Spring 管理，供控制器或其他业务服务注入。
@Service
// 公开搜索的客户端地址指纹：编排业务校验、授权检查与依赖调用。
public class ClientAddressFingerprintService {
    // 声明敏感值摘要组件依赖，由构造器注入后供业务使用。
    private final SensitiveValueHasher hasher;

    // 通过构造器接收公开搜索的客户端地址指纹所需依赖，并保存供后续业务调用。
    public ClientAddressFingerprintService(SensitiveValueHasher hasher) { this.hasher = hasher; }

    // 对公开搜索的客户端地址生成不可逆指纹。
    public String forPublicSearch(String clientAddress) {
        // 返回带用途隔离的敏感值摘要。
        return HexFormat.of().formatHex(hasher.hash("public-search-ip:" + clientAddress));
    }
}
