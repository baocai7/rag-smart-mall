// 文件管理模块：MinIO 对象存储适配。
package com.example.smartmall.file.infrastructure.storage;

// 引入 ObjectStorage：按存储桶和对象路径读写私有文件的端口，读取流由调用者关闭。
import com.example.smartmall.file.domain.ObjectStorage;
// 引入 ApiException：统一业务错误与对外错误码。
import com.example.smartmall.shared.error.ApiException;
// 引入 ErrorCode：统一业务错误与对外错误码。
import com.example.smartmall.shared.error.ErrorCode;
// 引入 MinioClient：MinIO 私有对象操作与签名参数。
import io.minio.MinioClient;
// 引入 GetObjectArgs：MinIO 私有对象操作与签名参数。
import io.minio.GetObjectArgs;
// 引入 RemoveObjectArgs：MinIO 私有对象操作与签名参数。
import io.minio.RemoveObjectArgs;
// 引入 UploadObjectArgs：MinIO 私有对象操作与签名参数。
import io.minio.UploadObjectArgs;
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
@ConditionalOnProperty(prefix = "smart-mall.infrastructure.minio", name = "enabled", havingValue = "true")
// 把私有对象上传、读取和删除委托给 MinIO SDK，统一把存储异常映射为依赖不可用。
public class MinioObjectStorage implements ObjectStorage {

    // 声明或接收 client：外部服务客户端。
    private final MinioClient client;

    // 构造MinioObjectStorage，保存依赖或校验数据快照，供后续业务处理使用。
    public MinioObjectStorage(MinioClient client) {
        // 保存构造依赖：外部服务客户端。
        this.client = client;
    }

    // 实现或覆盖接口约定，保持调用方契约一致。
    @Override
    // 将本地文件上传到指定私有对象位置。
    public void put(String bucket, String objectKey, Path source, String contentType) {
        // 进入本阶段可失败的业务操作，异常由下面的分类处理或收尾逻辑接管。
        try {
            // 调用 MinIO 将已校验临时文件写入私有桶。
            client.uploadObject(UploadObjectArgs.builder()
                    // 限定本次 MinIO 操作的私有存储桶。
                    .bucket(bucket)
                    // 限定本次 MinIO 操作的精确对象路径。
                    .object(objectKey)
                    // 将校验后的本地临时文件作为上传数据来源。
                    .filename(source.toString())
                    // 为对象保存与已验证格式一致的 MIME 类型。
                    .contentType(contentType)
                    // 完成当前请求参数或 HTTP 响应对象的构造。
                    .build());
        }
        // 捕获当前阶段失败，按下面的状态恢复、回查或错误映射规则处理。
        catch (Exception exception) {
            // 依赖暂时不可用的稳定错误，避免透传底层异常。
            throw unavailable();
        }
    }

    // 实现或覆盖接口约定，保持调用方契约一致。
    @Override
    // 打开私有对象输入流，调用者负责关闭。
    public InputStream get(String bucket, String objectKey) {
        // 进入本阶段可失败的业务操作，异常由下面的分类处理或收尾逻辑接管。
        try {
            // 返回client.getObject(GetObjectArgs.builder()（外部服务客户端）。
            return client.getObject(GetObjectArgs.builder()
                    // 限定本次 MinIO 操作的私有存储桶。
                    .bucket(bucket)
                    // 限定本次 MinIO 操作的精确对象路径。
                    .object(objectKey)
                    // 完成当前请求参数或 HTTP 响应对象的构造。
                    .build());
        }
        // 捕获当前阶段失败，按下面的状态恢复、回查或错误映射规则处理。
        catch (Exception exception) {
            // 依赖暂时不可用的稳定错误，避免透传底层异常。
            throw unavailable();
        }
    }

    // 实现或覆盖接口约定，保持调用方契约一致。
    @Override
    // 删除精确指定的对象或标记文件元数据已删除。
    public void delete(String bucket, String objectKey) {
        // 进入本阶段可失败的业务操作，异常由下面的分类处理或收尾逻辑接管。
        try {
            // 调用 MinIO 删除精确桶与键指定的私有对象。
            client.removeObject(RemoveObjectArgs.builder()
                    // 限定本次 MinIO 操作的私有存储桶。
                    .bucket(bucket)
                    // 限定本次 MinIO 操作的精确对象路径。
                    .object(objectKey)
                    // 完成当前请求参数或 HTTP 响应对象的构造。
                    .build());
        }
        // 捕获当前阶段失败，按下面的状态恢复、回查或错误映射规则处理。
        catch (Exception exception) {
            // 依赖暂时不可用的稳定错误，避免透传底层异常。
            throw unavailable();
        }
    }

    // 构造依赖暂时不可用的稳定错误，避免透传底层异常。
    private ApiException unavailable() {
        // 依赖故障，返回固定消息避免暴露内部细节。
        return new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE,
                "File storage is temporarily unavailable.");
    }
}
