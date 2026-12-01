// 本文件属于交易模块的数据库和 Redis 等外部适配包。
package com.example.smartmall.trade.infrastructure;

// 引入 CheckoutPreviewTokenGenerator，用于生成随机结算预览凭证的端口。
import com.example.smartmall.trade.domain.CheckoutPreviewTokenGenerator;
// 使用 SecureRandom 生成安全随机凭证或计算请求摘要。
import java.security.SecureRandom;
// 使用 Base64 保存集合可选结果或处理编码。
import java.util.Base64;
// 引入 Component，供本文件的业务数据访问或测试协作使用。
import org.springframework.stereotype.Component;

// 将该任务组件注册到 Spring 容器。
@Component
// 通过安全随机数和 URL 安全编码生成难以猜测的结算预览凭证。
public class SecureCheckoutPreviewTokenGenerator implements CheckoutPreviewTokenGenerator {

    // 准备预览凭证使用的安全随机字节数：32 这一固定数值。
    private static final int TOKEN_BYTES = 32;

    // 保存安全随机字节生成器依赖或数据，供本类方法复用。
    private final SecureRandom secureRandom;

    // 通过构造参数准备本类所需依赖；字段保存供后续业务方法使用。
    public SecureCheckoutPreviewTokenGenerator(SecureRandom secureRandom) {
        // 保存构造注入的安全随机字节生成器，供后续业务步骤复用。
        this.secureRandom = secureRandom;
    }

    // 实现父接口契约或替换记录的默认方法。
    @Override
    // 以安全随机字节生成 URL 安全的结算预览凭证。
    public String nextToken() {
        // 创建待处理的输入值：固定长度字节数组，存放随机凭证原料或测试密文。
        byte[] value = new byte[TOKEN_BYTES];
        // 填充安全随机字节，作为不可预测的结算预览凭证原料。
        secureRandom.nextBytes(value);
        // 返回将字节编码为字符串供凭证或测试配置使用所得结果。
        return Base64.getUrlEncoder().withoutPadding().encodeToString(value);
    }
}
