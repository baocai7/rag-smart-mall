// 文件管理模块：用例编排与事务边界。
package com.example.smartmall.file.application;

// 引入 FileObjectIdGenerator：文件元数据唯一标识生成端口。
import com.example.smartmall.file.domain.FileObjectIdGenerator;
// 引入 ObjectStorage：按存储桶和对象路径读写私有文件的端口，读取流由调用者关闭。
import com.example.smartmall.file.domain.ObjectStorage;
// 引入 MinioProperties：绑定对象存储配置，给连接、写入和读取设置有限超时，并在启用时检查必需字段。
import com.example.smartmall.file.infrastructure.storage.MinioProperties;
// 引入 InputStream：文件内容流式读写与 IO 异常。
import java.io.InputStream;
// 引入 Path：本地临时文件、字符编码及字节处理。
import java.nio.file.Path;
// 引入 Service：Spring 组件注册。
import org.springframework.stereotype.Service;

// 注册由 Spring 注入的业务服务。
@Service
// 统一使用配置桶调用对象存储，并把文件元数据状态委托给生命周期服务。
public class FileObjectStorageService {

    // 声明或接收 idGenerator：文件标识生成器。
    private final FileObjectIdGenerator idGenerator;
    // 声明或接收 lifecycle：文件状态迁移服务。
    private final FileObjectLifecycleService lifecycle;
    // 声明或接收 storage：私有对象存储接口。
    private final ObjectStorage storage;
    // 声明或接收 properties：模块运行配置。
    private final MinioProperties properties;

    // 构造FileObjectStorageService，保存依赖或校验数据快照，供后续业务处理使用。
    public FileObjectStorageService(
            // 声明或接收 idGenerator：文件标识生成器。
            FileObjectIdGenerator idGenerator,
            // 声明或接收 lifecycle：文件状态迁移服务。
            FileObjectLifecycleService lifecycle,
            // 声明或接收 storage：私有对象存储接口。
            ObjectStorage storage,
            // 声明或接收 properties：模块运行配置。
            MinioProperties properties) {
        // 保存构造依赖：文件标识生成器。
        this.idGenerator = idGenerator;
        // 保存构造依赖：文件状态迁移服务。
        this.lifecycle = lifecycle;
        // 保存构造依赖：私有对象存储接口。
        this.storage = storage;
        // 保存构造依赖：模块运行配置。
        this.properties = properties;
    }

    // 生成新的文件元数据唯一标识。
    public long nextId() {
        // 返回生成新的文件元数据唯一标识。
        return idGenerator.nextId();
    }

    // 读取当前配置的私有存储桶。
    public String bucket() {
        // 返回模块运行配置的私有对象存储桶。
        return properties.bucket();
    }

    // 先保存 UPLOADING 文件元数据，记录对象身份、摘要及操作用户。
    public void createUploading(long id, String objectKey, String originalName,
            // 声明或接收 contentType：文件 MIME 类型；sizeBytes：文件字节数；sha256：文件内容 SHA-256 摘要；bizType：文件业务类型；actorUserId：本次操作用户标识。
            String contentType, long sizeBytes, byte[] sha256, String bizType, long actorUserId) {
        // 先保存 UPLOADING 文件元数据，记录对象身份、摘要及操作用户。
        lifecycle.createUploading(id, properties.bucket(), objectKey, originalName,
                // 声明或接收 sizeBytes：文件字节数；bizType：文件业务类型。
                contentType, sizeBytes, sha256, bizType, actorUserId);
    }

    // 将本地文件上传到指定私有对象位置。
    public void put(String objectKey, Path source, String contentType) {
        // 将本地文件上传到指定私有对象位置。
        storage.put(properties.bucket(), objectKey, source, contentType);
    }

    // 打开私有对象输入流，调用者负责关闭。
    public InputStream get(String objectKey) {
        // 返回打开私有对象输入流，调用者负责关闭。
        return storage.get(properties.bucket(), objectKey);
    }

    // 核对当前状态后激活目标记录。
    public void activate(long id) {
        // 核对当前状态后激活目标记录。
        lifecycle.activate(id);
    }

    // 在当前状态和租约约束下登记处理失败。
    public void fail(long id) {
        // 在当前状态和租约约束下登记处理失败。
        lifecycle.fail(id);
    }

    // 删除精确指定的对象或标记文件元数据已删除。
    public void delete(String objectKey) {
        // 删除精确指定的对象或标记文件元数据已删除。
        storage.delete(properties.bucket(), objectKey);
    }

    // 将文件元数据推进为逻辑删除状态。
    public void deleteMetadata(long id) {
        // 删除精确指定的对象或标记文件元数据已删除。
        lifecycle.delete(id);
    }
}
