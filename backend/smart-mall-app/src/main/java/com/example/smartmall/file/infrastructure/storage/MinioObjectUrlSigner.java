// 文件管理模块：MinIO 对象存储适配。
package com.example.smartmall.file.infrastructure.storage;

// 引入 ObjectUrlSigner：为私有对象生成限时访问地址的端口。
import com.example.smartmall.file.domain.ObjectUrlSigner;
// 引入 ApiException：统一业务错误与对外错误码。
import com.example.smartmall.shared.error.ApiException;
// 引入 ErrorCode：统一业务错误与对外错误码。
import com.example.smartmall.shared.error.ErrorCode;
// 引入 GetPresignedObjectUrlArgs：MinIO 私有对象操作与签名参数。
import io.minio.GetPresignedObjectUrlArgs;
// 引入 MinioClient：MinIO 私有对象操作与签名参数。
import io.minio.MinioClient;
// 引入 Method：MinIO 私有对象操作与签名参数。
import io.minio.http.Method;
// 引入 URI：URI 提供的类型或方法支持。
import java.net.URI;
// 引入 Duration：UTC 时间、时长和租约截止时间计算。
import java.time.Duration;
// 引入 TimeUnit：线程调度、心跳与并发控制。
import java.util.concurrent.TimeUnit;
// 引入 ConditionalOnProperty：按配置开关选择组件实现。
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
// 引入 Component：Spring 组件注册。
import org.springframework.stereotype.Component;

// 注册当前模块组件。
@Component
// 只在指定配置开关匹配时启用当前实现。
@ConditionalOnProperty(prefix = "smart-mall.infrastructure.minio", name = "enabled", havingValue = "true")
// 生成指定私有对象的限时 GET 签名地址，签名失败时返回稳定依赖错误。
public class MinioObjectUrlSigner implements ObjectUrlSigner {

    // 声明或接收 client：外部服务客户端。
    private final MinioClient client;

    // 构造MinioObjectUrlSigner，保存依赖或校验数据快照，供后续业务处理使用。
    public MinioObjectUrlSigner(MinioClient client) {
        // 保存构造依赖：外部服务客户端。
        this.client = client;
    }

    // 实现或覆盖接口约定，保持调用方契约一致。
    @Override
    // 按给定有效期生成私有对象 GET 签名地址。
    public URI signGet(String bucket, String objectKey, Duration validity) {
        // 进入本阶段可失败的业务操作，异常由下面的分类处理或收尾逻辑接管。
        try {
            // 计算并保存 url（url）：client.getPresignedObjectUrl(GetPresignedObjectUrlArgs.builder()（外部服务客户端）。
            String url = client.getPresignedObjectUrl(GetPresignedObjectUrlArgs.builder()
                    // 为当前构造或调用提供反射查询的方法。
                    .method(Method.GET)
                    // 限定本次 MinIO 操作的私有存储桶。
                    .bucket(bucket)
                    // 限定本次 MinIO 操作的精确对象路径。
                    .object(objectKey)
                    // 按秒设置签名有效期，下载地址到期后失效。
                    .expiry(Math.toIntExact(validity.toSeconds()), TimeUnit.SECONDS)
                    // 完成当前请求参数或 HTTP 响应对象的构造。
                    .build());
            // 返回校验基础字段和当前权限后创建知识源并写审计。
            return URI.create(url);
        }
        // 捕获当前阶段失败，按下面的状态恢复、回查或错误映射规则处理。
        catch (Exception exception) {
            // 依赖故障，返回固定消息避免暴露内部细节。
            throw new ApiException(ErrorCode.DEPENDENCY_UNAVAILABLE,
                    "File storage is temporarily unavailable.");
        }
    }
}
