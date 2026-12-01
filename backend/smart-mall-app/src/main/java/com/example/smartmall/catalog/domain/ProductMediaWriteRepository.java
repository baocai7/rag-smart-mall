// 商品目录模块的领域数据及访问契约包。
package com.example.smartmall.catalog.domain;

// 引入显式表达可能不存在的结果。
import java.util.Optional;

// 定义商品媒体持久化访问契约，将业务规则与具体 JDBC 实现分离。
public interface ProductMediaWriteRepository {

    // 要求文件为有效且未删除的商品媒体文件，并返回其 MIME 类型。
    Optional<FileRecord> findActiveProductMediaFile(long fileId);

    // 通过 FOR UPDATE 锁定目标记录，供同一事务内的规则与版本校验使用。
    Optional<MediaRecord> findForUpdate(long productId, long fileId);

    // 检查同一文件是否已关联到此商品。
    boolean existsAssociation(long productId, long fileId);

    // 清除商品已有主图标记，为本次主图切换留出唯一位置。
    void clearMain(long productId);

    // 把商品媒体字段绑定到 INSERT 语句，创建初始版本的数据库记录。
    void insert(
            // 记录标识。
            long id,
            // 商品 ID。
            long productId,
            // 文件 ID。
            long fileId,
            // 媒体类型。
            String mediaType,
            // 是否作为商品主图。
            boolean main,
            // 显示排序值。
            int sortOrder,
            // 媒体替代说明。
            String altText);

    // 在目标 ID 和期望版本都匹配时更新商品媒体字段，并用影响行数反馈并发冲突。
    boolean update(
            // 商品 ID。
            long productId,
            // 文件 ID。
            long fileId,
            // 媒体类型。
            String mediaType,
            // 是否作为商品主图。
            boolean main,
            // 显示排序值。
            int sortOrder,
            // 媒体替代说明。
            String altText);

    // 解除商品媒体关联，校验商品版本并提升父商品版本。
    boolean delete(long productId, long fileId);

    // 定义已上传文件的标识和 MIME 类型。
    record FileRecord(long id, String contentType) {
    }

    // 定义商品媒体关联、类型和主图标记。
    record MediaRecord(long productId, long fileId, String mediaType, boolean main) {
    }
}
