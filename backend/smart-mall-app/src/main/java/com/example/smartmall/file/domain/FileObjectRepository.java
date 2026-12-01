// 文件管理模块：领域数据、业务策略与持久化端口。
package com.example.smartmall.file.domain;

// 引入 Optional：集合、可选值及数据校验。
import java.util.Optional;

// 按前后台业务可见性读取商品媒体位置的端口。
public interface FileObjectRepository {

    // 读取被未删除在售商品引用的有效商品媒体。
    Optional<PublicFileObject> findPublicProductMedia(long fileId);

    // 读取被未删除商品引用且可供后台管理的有效媒体。
    Optional<PublicFileObject> findManagedProductMedia(long fileId);
}
