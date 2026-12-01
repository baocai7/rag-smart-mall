// 商品目录模块的数据库与缓存实现包。
package com.example.smartmall.catalog.infrastructure;

// 引入缓存有效时长。
import java.time.Duration;
// 引入外部配置绑定。
import org.springframework.boot.context.properties.ConfigurationProperties;

// 绑定目录相关的外部配置项。
@ConfigurationProperties(prefix = "smart-mall.catalog.dictionary")
// 绑定字典缓存有效期配置，并要求有效期为正时长。
public record DictionaryCacheProperties(Duration cacheTtl) {

    // 在记录构造入口校验字段与版本一致性，拒绝无法安全传递的目录数据。
    public DictionaryCacheProperties {
        // 缓存有效期缺失、为零或为负，拒绝启动无效配置。
        if (cacheTtl == null || cacheTtl.isZero() || cacheTtl.isNegative()) {
            // 抛出错误：缓存有效期必须为正时长。
            throw new IllegalArgumentException("Dictionary cache TTL must be positive");
        }
    }
}
