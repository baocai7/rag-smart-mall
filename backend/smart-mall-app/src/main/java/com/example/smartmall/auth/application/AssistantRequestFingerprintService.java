// 声明AI 助手请求的匿名身份指纹所在的 Java 包，限定该类型在模块中的分层位置。
package com.example.smartmall.auth.application;

// 引入 SensitiveValueHasher：认证、用户和权限模块提供的类型或工具。
import com.example.smartmall.auth.domain.SensitiveValueHasher;
// 引入 HexFormat：使用集合、可选值、编码及文本工具。
import java.util.HexFormat;
// 引入 Service：将实现注册为 Spring 管理的组件。
import org.springframework.stereotype.Service;

/** Purpose-separated opaque identities for the assistant hourly ledger. */
// 将应用服务交给 Spring 管理，供控制器或其他业务服务注入。
@Service
// AI 助手请求的匿名身份指纹：编排业务校验、授权检查与依赖调用。
public class AssistantRequestFingerprintService {
    // 声明敏感值摘要组件依赖，由构造器注入后供业务使用。
    private final SensitiveValueHasher hasher;
    // 通过构造器接收AI 助手请求的匿名身份指纹所需依赖，并保存供后续业务调用。
    public AssistantRequestFingerprintService(SensitiveValueHasher hasher){this.hasher=hasher;}
    // 对匿名客户端地址加用途前缀生成助手请求身份指纹。
    public String forGuestPeer(String peer){return fingerprint("assistant-hourly:guest-peer:"+peer);}
    // 对用户 ID 加用途前缀生成助手请求身份指纹。
    public String forUser(long userId){return fingerprint("assistant-hourly:user:"+userId);}
    // 对带用途隔离的值计算带密钥摘要，并输出十六进制字符串。
    private String fingerprint(String identity){
        // 取得带用途隔离的敏感值摘要，保存为digest供后续使用。
        byte[] digest=hasher.hash(identity);
        // 若解码后的 AES 密钥不是 32 字节，立即返回或拒绝继续处理。
        if(digest==null || digest.length!=32)throw new IllegalStateException("Assistant identity fingerprint is unavailable.");
        // 返回摘要字节的十六进制文本。
        return HexFormat.of().formatHex(digest);
    }
}
