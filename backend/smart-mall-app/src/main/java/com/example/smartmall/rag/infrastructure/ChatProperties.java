// 归入 RAG 基础设施包，承接领域接口到数据库、Redis 与外部聊天协议的适配。
package com.example.smartmall.rag.infrastructure;

// 引入时长或日期时间类型，表达过期、超时和持久化时间。
import java.time.Duration;
// 引入配置绑定能力，把配置值映射到受校验的类型。
import org.springframework.boot.context.properties.ConfigurationProperties;
// 引入配置绑定能力，把配置值映射到受校验的类型。
import org.springframework.boot.context.properties.bind.ConstructorBinding;
// 引入配置绑定能力，把配置值映射到受校验的类型。
import org.springframework.boot.context.properties.bind.DefaultValue;

// 绑定 smart-mall.chat 下的外部配置。
@ConfigurationProperties(prefix = "smart-mall.chat")
// 绑定聊天模型连接、超时、重试和生成参数，构造时拒绝无效配置并在日志中隐藏敏感值。
public record ChatProperties(
        // 供应商基础地址，endpoint 会进一步校验协议与主机。
        String baseUrl,
        // 供应商鉴权密钥，只用于 HTTP 请求头，toString 始终脱敏。
        String apiKey,
        // 实际请求使用的模型名称。
        String modelName,
        // HTTP 连接和默认请求超时时长。
        Duration requestTimeout,
        // 最多额外重试次数，默认 2；构造时限制在 0 到 3。
        @DefaultValue("2") int maxRetries,
        // 默认最大生成 token 数为 1024，构造时限制在 1 到 8192。
        @DefaultValue("1024") int maxTokens,
        // 默认生成温度；构造时要求有限且位于 0 到 2。
        double temperature) {

    // 通过规范构造器绑定配置，并在构造阶段校验参数。
    @ConstructorBinding
    // 规范构造器统一整理空配置并校验所有数值边界。
    public ChatProperties {
        // 去除地址两侧空白，空配置统一为空字符串。
        baseUrl = baseUrl == null ? "" : baseUrl.trim();
        // 去除密钥两侧空白，避免配置中的额外空格破坏鉴权。
        apiKey = apiKey == null ? "" : apiKey.trim();
        // 去除模型名称两侧空白，空值统一为空字符串供 configured 判断。
        modelName = modelName == null ? "" : modelName.trim();
        // 未指定超时时使用 15 秒，后续仍检查是否为正时长。
        requestTimeout = requestTimeout == null ? Duration.ofSeconds(15) : requestTimeout;
        // 仅允许 0 到 3 次重试，避免无限或过量重复请求。
        if (maxRetries < 0 || maxRetries > 3) {
            // 重试配置越界即拒绝创建配置对象。
            throw new IllegalArgumentException("maxRetries must be between 0 and 3");
        }
        // 限制生成 token 上限在 1 到 8192 范围。
        if (maxTokens < 1 || maxTokens > 8_192) {
            // 输出 token 限制越界即拒绝创建配置对象。
            throw new IllegalArgumentException("maxTokens must be between 1 and 8192");
        }
        // 要求温度为有限数且位于 0 到 2，拒绝 NaN 或无穷值。
        if (!Double.isFinite(temperature) || temperature < 0 || temperature > 2) {
            // 拒绝无效温度，避免请求到达供应商后才失败。
            throw new IllegalArgumentException("temperature must be between 0 and 2");
        }
        // 零或负超时无法用于 HTTP 调用，启动时立即拒绝。
        if (requestTimeout.isZero() || requestTimeout.isNegative()) {
            // 拒绝不可用的非正超时值。
            throw new IllegalArgumentException("requestTimeout must be positive");
        }
    }

    // 构造默认未配置供应商的聊天参数，交由规范构造器统一校验。
    public ChatProperties() {
        // 无参构造采用未配置供应商、15 秒超时、2 次重试及 1024 token 的默认值。
        this("", "", "", Duration.ofSeconds(15), 2, 1_024, 0);
    }

    // 只有地址、密钥和模型名均非空时，才认定聊天供应商已配置。
    public boolean configured() {
        // 地址、密钥和模型名全部存在才可发起模型调用。
        return !baseUrl.isBlank() && !apiKey.isBlank() && !modelName.isBlank();
    }

    // 实现领域或应用层约定的适配方法。
    @Override
    // 提供配置诊断文本，隐藏 API 密钥及具体模型名称，避免日志泄露。
    public String toString() {
        // 输出可诊断的配置摘要；模型名称使用占位符，密钥始终脱敏。
        return "ChatProperties[configured=" + configured() + ", modelName="
                // 仅区分模型未配置或已配置，不输出具体模型名。
                + (modelName.isBlank() ? "<unset>" : "<configured>") + ", requestTimeout="
                // 输出超时、重试与 token 上限便于诊断。
                + requestTimeout + ", maxRetries=" + maxRetries + ", maxTokens=" + maxTokens
                // 输出温度并用固定脱敏标记替代密钥。
                + ", temperature=" + temperature + ", apiKey=<redacted>]";
    }
}
