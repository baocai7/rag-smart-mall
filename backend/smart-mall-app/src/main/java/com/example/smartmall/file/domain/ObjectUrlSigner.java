// 文件管理模块：领域数据、业务策略与持久化端口。
package com.example.smartmall.file.domain;

// 引入 URI：URI 提供的类型或方法支持。
import java.net.URI;
// 引入 Duration：UTC 时间、时长和租约截止时间计算。
import java.time.Duration;

// 为私有对象生成限时访问地址的端口。
public interface ObjectUrlSigner {

    // 按给定有效期生成私有对象 GET 签名地址。
    URI signGet(String bucket, String objectKey, Duration validity);
}
