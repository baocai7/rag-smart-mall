// 文件管理模块：领域数据、业务策略与持久化端口。
package com.example.smartmall.file.domain;

// 文件元数据唯一标识生成端口。
public interface FileObjectIdGenerator {

    // 生成新的文件元数据唯一标识。
    long nextId();
}
