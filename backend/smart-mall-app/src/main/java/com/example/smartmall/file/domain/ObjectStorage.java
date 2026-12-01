// 文件管理模块：领域数据、业务策略与持久化端口。
package com.example.smartmall.file.domain;

// 引入 InputStream：文件内容流式读写与 IO 异常。
import java.io.InputStream;
// 引入 Path：本地临时文件、字符编码及字节处理。
import java.nio.file.Path;

// 按存储桶和对象路径读写私有文件的端口，读取流由调用者关闭。
public interface ObjectStorage {

    // 将本地文件上传到指定私有对象位置。
    void put(String bucket, String objectKey, Path source, String contentType);

    /** The caller owns and must close the returned stream. */
    // 打开私有对象输入流，调用者负责关闭。
    InputStream get(String bucket, String objectKey);

    // 删除精确指定的对象或标记文件元数据已删除。
    void delete(String bucket, String objectKey);
}
