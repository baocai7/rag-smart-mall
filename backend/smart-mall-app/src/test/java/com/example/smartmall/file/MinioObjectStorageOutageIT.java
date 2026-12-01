// 文件管理模块：模块边界。
package com.example.smartmall.file;

// 引入 assertThat：AssertJ 结果与异常断言。
import static org.assertj.core.api.Assertions.assertThat;
// 引入 assertThatThrownBy：AssertJ 结果与异常断言。
import static org.assertj.core.api.Assertions.assertThatThrownBy;

// 引入 MinioObjectStorage：把私有对象上传、读取和删除委托给 MinIO SDK，统一把存储异常映射为依赖不可用。
import com.example.smartmall.file.infrastructure.storage.MinioObjectStorage;
// 引入 ApiException：统一业务错误与对外错误码。
import com.example.smartmall.shared.error.ApiException;
// 引入 ErrorCode：统一业务错误与对外错误码。
import com.example.smartmall.shared.error.ErrorCode;
// 引入 BucketExistsArgs：MinIO 私有对象操作与签名参数。
import io.minio.BucketExistsArgs;
// 引入 MakeBucketArgs：MinIO 私有对象操作与签名参数。
import io.minio.MakeBucketArgs;
// 引入 MinioClient：MinIO 私有对象操作与签名参数。
import io.minio.MinioClient;
// 引入 Files：本地临时文件、字符编码及字节处理。
import java.nio.file.Files;
// 引入 Path：本地临时文件、字符编码及字节处理。
import java.nio.file.Path;
// 引入 Duration：UTC 时间、时长和租约截止时间计算。
import java.time.Duration;
// 引入 Test：JUnit 测试生命周期与场景标记。
import org.junit.jupiter.api.Test;
// 引入 TempDir：JUnit 测试生命周期与场景标记。
import org.junit.jupiter.api.io.TempDir;
// 引入 GenericContainer：隔离数据库或对象存储测试容器。
import org.testcontainers.containers.GenericContainer;
// 引入 Wait：隔离数据库或对象存储测试容器。
import org.testcontainers.containers.wait.strategy.Wait;

/** Exercises the storage adapter against a real MinIO process and its stop/recovery boundary. */
// 验证MinioObjectStorageOutage的正常路径、边界与失败保护。
class MinioObjectStorageOutageIT {

    // 计算并保存 ACCESS_KEY（ACCESS_KEY）："synthetic-access"。
    private static final String ACCESS_KEY = "synthetic-access";
    // 计算并保存 SECRET_KEY（SECRET_KEY）："synthetic-secret-key"。
    private static final String SECRET_KEY = "synthetic-secret-key";
    // 计算并保存 BUCKET（BUCKET）："integration-test"。
    private static final String BUCKET = "integration-test";

    // 由测试框架分配临时文件目录。
    @TempDir
    // 声明 tempDir，承载当前方法或结果结构的对应业务数据。
    Path tempDir;

    // 标记独立业务场景测试。
    @Test
    // 验证MinIO 进程故障映射为依赖不可用，恢复后适配器可重新读写。
    void unavailableProcessMapsToDependencyErrorAndAdapterWorksAfterRecovery() throws Exception {
        // 使用 try-with-resources 管理本次输入输出流，结束时自动关闭。
        try (GenericContainer<?> minio = new GenericContainer<>("minio/minio:RELEASE.2025-09-07T16-13-09Z")
                // 向隔离 MinIO 测试容器传入本用例样本配置。
                .withEnv("MINIO_ROOT_USER", ACCESS_KEY)
                // 向隔离 MinIO 测试容器传入本用例样本配置。
                .withEnv("MINIO_ROOT_PASSWORD", SECRET_KEY)
                // 指定隔离测试容器启动时需要的服务参数。
                .withCommand("server", "/data")
                // 补充当前映射的固定值或格式文本，保持接口及存储约定一致。
                .withExposedPorts(9000)
                // 使用 Wait 的 forHttp 处理当前参数，结果用于本段业务约束校验。
                .waitingFor(Wait.forHttp("/minio/health/live").forStatusCode(200)
                        // 使用 Duration 的 ofMinutes 处理当前参数，结果用于本段业务约束校验。
                        .withStartupTimeout(Duration.ofMinutes(2)))) {
            // 传入测试 MinIO 容器的当前分块起点，供当前对象映射或边界校验使用。
            minio.start();
            // 计算并保存 client（外部服务客户端）：client(minio)（外部服务客户端、测试 MinIO 容器）。
            MinioClient client = client(minio);
            // 计算并保存 initialClient（initialClient）：外部服务客户端。
            MinioClient initialClient = client;
            // 使用 外部服务客户端 的 makeBucket 处理当前参数，结果用于本段业务约束校验。
            client.makeBucket(MakeBucketArgs.builder().bucket(BUCKET).build());
            // 建立 storage（私有对象存储接口）：MinioObjectStorage 数据。
            MinioObjectStorage storage = new MinioObjectStorage(client);
            // 计算并保存 object（object）：tempDir.resolve("synthetic.txt")。
            Path object = tempDir.resolve("synthetic.txt");
            // 使用 Files 的 writeString 处理当前参数，结果用于本段业务约束校验。
            Files.writeString(object, "synthetic payload");

            // 将本地文件上传到指定私有对象位置。
            storage.put(BUCKET, "probe.txt", object, "text/plain");
            // 使用 try-with-resources 管理本次输入输出流，结束时自动关闭。
            try (var input = storage.get(BUCKET, "probe.txt")) {
                // 检查String 数据；要求精确等于 "synthetic payload"。
                assertThat(new String(input.readAllBytes())).isEqualTo("synthetic payload");
            }

            // 使用 测试 MinIO 容器 的 stop 处理当前参数，结果用于本段业务约束校验。
            minio.stop();
            // 执行应失败的业务动作，断言其异常类型和稳定错误分类。
            assertThatThrownBy(() -> storage.get(BUCKET, "probe.txt"))
                    // 断言异常或对象类型为 ApiException.class。
                    .isInstanceOf(ApiException.class)
                    // 对返回对象执行更细的业务断言 error -> assertThat(((ApiException) error).errorCode(（稳定失败分类、稳定业务错误码）。
                    .satisfies(error -> assertThat(((ApiException) error).errorCode())
                            // 断言实际值精确等于 ErrorCode.DEPENDENCY_UNAVAILABLE。
                            .isEqualTo(ErrorCode.DEPENDENCY_UNAVAILABLE))
                    // 断言固定错误消息为 "File storage is temporarily unavailable."。
                    .hasMessage("File storage is temporarily unavailable.");
            // 执行应失败的业务动作，断言其异常类型和稳定错误分类。
            assertThatThrownBy(() -> initialClient.bucketExists(BucketExistsArgs.builder().bucket(BUCKET).build()))
                    // 断言异常或对象类型为 Exception.class。
                    .isInstanceOf(Exception.class);

            // 传入测试 MinIO 容器的当前分块起点，供当前对象映射或边界校验使用。
            minio.start();
            // Testcontainers creates a replacement container on start, so reconnect to its mapped port.
            // 更新 client（外部服务客户端）为client(minio)（外部服务客户端、测试 MinIO 容器）。
            client = client(minio);
            // 计算并保存 recoveredClient（recoveredClient）：外部服务客户端。
            MinioClient recoveredClient = client;
            // 检查recoveredClient.bucketExists(BucketExistsArgs.builder().bucket(BUCKET).build())（私有对象存储桶），下方断言限定预期状态或数据。
            assertThat(recoveredClient.bucketExists(BucketExistsArgs.builder().bucket(BUCKET).build())).isFalse();
            // 使用 recoveredClient 的 makeBucket 处理当前参数，结果用于本段业务约束校验。
            recoveredClient.makeBucket(MakeBucketArgs.builder().bucket(BUCKET).build());
            // 建立 recoveredStorage（recoveredStorage）：MinioObjectStorage 数据。
            MinioObjectStorage recoveredStorage = new MinioObjectStorage(recoveredClient);
            // 将本地文件上传到指定私有对象位置。
            recoveredStorage.put(BUCKET, "recovered.txt", object, "text/plain");
            // 使用 try-with-resources 管理本次输入输出流，结束时自动关闭。
            try (var input = recoveredStorage.get(BUCKET, "recovered.txt")) {
                // 检查String 数据；要求精确等于 "synthetic payload"。
                assertThat(new String(input.readAllBytes())).isEqualTo("synthetic payload");
            }
        }
    }

    // 创建指向隔离测试 MinIO 容器的客户端。
    private MinioClient client(GenericContainer<?> minio) {
        // 返回MinioClient.builder()。
        return MinioClient.builder()
                // 指定 MinIO 服务端地址。
                .endpoint("http://" + minio.getHost() + ":" + minio.getMappedPort(9000))
                // 从已注入配置设置 MinIO 认证参数；此处不记录参数值。
                .credentials(ACCESS_KEY, SECRET_KEY)
                // 完成当前请求参数或 HTTP 响应对象的构造。
                .build();
    }
}
