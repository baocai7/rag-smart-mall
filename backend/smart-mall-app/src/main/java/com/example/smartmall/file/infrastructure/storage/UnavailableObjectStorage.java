// 文件管理模块：MinIO 对象存储适配。
package com.example.smartmall.file.infrastructure.storage;

// 引入 ObjectStorage：按存储桶和对象路径读写私有文件的端口，读取流由调用者关闭。
import com.example.smartmall.file.domain.ObjectStorage;
// 引入 ApiException：统一业务错误与对外错误码。
import com.example.smartmall.shared.error.ApiException;
// 引入 ErrorCode：统一业务错误与对外错误码。
import com.example.smartmall.shared.error.ErrorCode;
// 引入 InputStream：文件内容流式读写与 IO 异常。
import java.io.InputStream;
// 引入 Path：本地临时文件、字符编码及字节处理。
import java.nio.file.Path;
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
// 在对象存储未启用时提供明确失败的实现，避免把读写请求误报为成功。
public class UnavailableObjectStorage implements ObjectStorage {

    // 实现或覆盖接口约定，保持调用方契约一致。
    @Override
    // 将本地文件上传到指定私有对象位置。
    public void put(String bucket, String objectKey, Path source, String contentType) {
        // 依赖暂时不可用的稳定错误，避免透传底层异常。
        throw unavailable();
    }

    // 实现或覆盖接口约定，保持调用方契约一致。
    @Override
    // 打开私有对象输入流，调用者负责关闭。
    public InputStream get(String bucket, String objectKey) {
        // 依赖暂时不可用的稳定错误，避免透传底层异常。
        throw unavailable();
    }

    // 实现或覆盖接口约定，保持调用方契约一致。
    @Override
    // 删除精确指定的对象或标记文件元数据已删除。
    public void delete(String bucket, String objectKey) {
        // 依赖暂时不可用的稳定错误，避免透传底层异常。
        throw unavailable();
    }

    // 构造依赖暂时不可用的稳定错误，避免透传底层异常。
    private ApiException unavailable() {
        // 依赖故障，返回固定消息避免暴露内部细节。
        return new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE,
                "File storage is temporarily unavailable.");
    }
}
