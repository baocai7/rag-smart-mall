// 文件管理模块：MinIO 对象存储适配。
package com.example.smartmall.file.infrastructure.storage;

// 引入 ObjectUrlSigner：为私有对象生成限时访问地址的端口。
import com.example.smartmall.file.domain.ObjectUrlSigner;
// 引入 ApiException：统一业务错误与对外错误码。
import com.example.smartmall.shared.error.ApiException;
// 引入 ErrorCode：统一业务错误与对外错误码。
import com.example.smartmall.shared.error.ErrorCode;
// 引入 URI：URI 提供的类型或方法支持。
import java.net.URI;
// 引入 Duration：UTC 时间、时长和租约截止时间计算。
import java.time.Duration;
// 引入 ConditionalOnProperty：按配置开关选择组件实现。
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
// 引入 Component：Spring 组件注册。
import org.springframework.stereotype.Component;

// 注册当前模块组件。
@Component
// 只在指定配置开关匹配时启用当前实现。
@ConditionalOnProperty(
        // 更新 prefix（预期文件头前缀）为"smart-mall.infrastructure.minio"。
        prefix = "smart-mall.infrastructure.minio",
        // 更新 name（待校验名称）为"enabled"。
        name = "enabled",
        // 更新 havingValue（having原始请求值）为"false"。
        havingValue = "false",
        // 更新 matchIfMissing（matchIfMissing）为true)。
        matchIfMissing = true)
// 在对象存储未启用时拒绝生成可用下载地址。
public class UnavailableObjectUrlSigner implements ObjectUrlSigner {

    // 实现或覆盖接口约定，保持调用方契约一致。
    @Override
    // 按给定有效期生成私有对象 GET 签名地址。
    public URI signGet(String bucket, String objectKey, Duration validity) {
        // 依赖故障，返回固定消息避免暴露内部细节。
        throw new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE,
                "File storage is temporarily unavailable.");
    }
}
