// 声明搜索词与品牌条件的匿名指纹所在的 Java 包，限定该类型在模块中的分层位置。
package com.example.smartmall.auth.application;

// 引入 SensitiveValueHasher：认证、用户和权限模块提供的类型或工具。
import com.example.smartmall.auth.domain.SensitiveValueHasher;
// 引入 Normalizer，用于本文件的类型声明与实现依赖。
import java.text.Normalizer;
// 引入 HexFormat：使用集合、可选值、编码及文本工具。
import java.util.HexFormat;
// 引入 Locale：使用集合、可选值、编码及文本工具。
import java.util.Locale;
// 引入 Service：将实现注册为 Spring 管理的组件。
import org.springframework.stereotype.Service;

/** Purpose-separated, non-reversible grouping identifiers; never returns the query or brand text. */
// 将应用服务交给 Spring 管理，供控制器或其他业务服务注入。
@Service
// 搜索词与品牌条件的匿名指纹：编排业务校验、授权检查与依赖调用。
public class SearchQueryFingerprintService {
    // 声明敏感值摘要组件依赖，由构造器注入后供业务使用。
    private final SensitiveValueHasher hasher;

    // 通过构造器接收搜索词与品牌条件的匿名指纹所需依赖，并保存供后续业务调用。
    public SearchQueryFingerprintService(SensitiveValueHasher hasher) { this.hasher = hasher; }

    // 构造并校验查询条件，限定筛选范围及读取上限。
    public String query(String text) {
        // 取得Normalizer经 normalize 处理得到的业务值，保存为标准化后的值供后续使用。
        String normalized = Normalizer.normalize(text, Normalizer.Form.NFKC)
                // 去除首尾空白、统一小写并折叠连续空白，使搜索指纹对格式差异稳定。
                .strip().toLowerCase(Locale.ROOT).replaceAll("\\s+", " ");
        // 返回对带用途隔离的值计算带密钥摘要，并输出十六进制字符串的结果。
        return fingerprint("search-query-v1:", normalized);
    }

    // brand。
    public String brand(String text) {
        // 返回当前格式、状态、成员或数量检查的布尔判定。
        return text == null ? null : fingerprint("search-brand-v1:", text);
    }

    // 对带用途隔离的值计算带密钥摘要，并输出十六进制字符串。
    private String fingerprint(String purpose, String value) {
        // 返回带用途隔离的敏感值摘要。
        return "hmac:v1:" + HexFormat.of().formatHex(hasher.hash(purpose + value));
    }
}
