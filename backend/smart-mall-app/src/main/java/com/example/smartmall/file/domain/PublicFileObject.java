// 文件管理模块：领域数据、业务策略与持久化端口。
package com.example.smartmall.file.domain;

// 符合业务访问条件的文件存储桶与对象路径。
public record PublicFileObject(
        // 声明或接收 id：记录标识。
        long id,
        // 声明或接收 bucket：私有对象存储桶。
        String bucket,
        // 声明或接收 objectKey：桶内对象路径。
        String objectKey) {
}
