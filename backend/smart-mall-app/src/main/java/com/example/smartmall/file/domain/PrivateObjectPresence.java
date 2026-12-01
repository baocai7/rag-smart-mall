// 文件管理模块：领域数据、业务策略与持久化端口。
package com.example.smartmall.file.domain;

/** Only object presence; never returns private URLs or contents. */
// 仅查询私有对象是否存在的端口，不返回正文和私有地址。
public interface PrivateObjectPresence {
    // 探测对象是否存在，仅明确的不存在结果返回 false。
    boolean exists(String bucket,String objectKey);
}
