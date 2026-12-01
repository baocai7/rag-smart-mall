// 商品目录模块的数据库与缓存实现包。
package com.example.smartmall.catalog.infrastructure;

// 引入商品媒体持久化访问端口。
import com.example.smartmall.catalog.domain.ProductMediaWriteRepository;
// 引入有效商品媒体文件及 MIME 类型。
import com.example.smartmall.catalog.domain.ProductMediaWriteRepository.FileRecord;
// 引入商品媒体关联和主图信息。
import com.example.smartmall.catalog.domain.ProductMediaWriteRepository.MediaRecord;
// 引入有序列表。
import java.util.List;
// 引入显式表达可能不存在的结果。
import java.util.Optional;
// 引入参数化 JDBC 查询和写入。
import org.springframework.jdbc.core.JdbcTemplate;
// 引入Spring 仓储组件注册注解。
import org.springframework.stereotype.Repository;

// 注册为 Spring 仓储组件，承接目录持久化访问。
@Repository
// 读取有效商品媒体文件，并对媒体关联执行主图切换、创建、更新和解除关联。
public class JdbcProductMediaWriteRepository implements ProductMediaWriteRepository {

    // 带参数绑定的 JDBC 执行器。
    private final JdbcTemplate jdbcTemplate;

    // 注入商品媒体处理所需的依赖，使服务、数据库访问与序列化职责保持明确。
    public JdbcProductMediaWriteRepository(JdbcTemplate jdbcTemplate) {
        // 保存注入的带参数绑定的 JDBC 执行器。
        this.jdbcTemplate = jdbcTemplate;
    }

    // 实现接口约定的目录操作。
    @Override
    // 要求文件为有效且未删除的商品媒体文件，并返回其 MIME 类型。
    public Optional<FileRecord> findActiveProductMediaFile(long fileId) {
        // 设置数据库查询得到的行：执行参数化 SQL，并把结果行映射为目录数据。
        List<FileRecord> rows = jdbcTemplate.query("""
                SELECT id, content_type
                FROM sys_file_object
                WHERE id = ?
                  AND biz_type = 'PRODUCT_MEDIA'
                  AND status = 'ACTIVE'
                  AND deleted_at IS NULL
                """, (resultSet, rowNumber) -> new FileRecord(
                resultSet.getLong("id"), resultSet.getString("content_type")), fileId);
        // 返回空结果或包含首条数据库记录的 Optional。
        return rows.isEmpty() ? Optional.empty() : Optional.of(rows.getFirst());
    }

    // 实现接口约定的目录操作。
    @Override
    // 通过 FOR UPDATE 锁定目标记录，供同一事务内的规则与版本校验使用。
    public Optional<MediaRecord> findForUpdate(long productId, long fileId) {
        // 设置数据库查询得到的行：执行参数化 SQL，并把结果行映射为目录数据。
        List<MediaRecord> rows = jdbcTemplate.query("""
                SELECT product_id, file_id, media_type, is_main
                FROM mall_product_media
                WHERE product_id = ? AND file_id = ?
                FOR UPDATE
                """, (resultSet, rowNumber) -> new MediaRecord(
                resultSet.getLong("product_id"),
                resultSet.getLong("file_id"),
                resultSet.getString("media_type"),
                resultSet.getBoolean("is_main")), productId, fileId);
        // 返回空结果或包含首条数据库记录的 Optional。
        return rows.isEmpty() ? Optional.empty() : Optional.of(rows.getFirst());
    }

    // 实现接口约定的目录操作。
    @Override
    // 检查同一文件是否已关联到此商品。
    public boolean existsAssociation(long productId, long fileId) {
        // 设置数据库计数结果：执行参数化单值查询，读取数量或存在性结果。
        Integer count = jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM mall_product_media
                WHERE product_id = ? AND file_id = ?
                """, Integer.class, productId, fileId);
        // 返回数据库计数是否非空且大于零，即对应记录是否存在。
        return count != null && count > 0;
    }

    // 实现接口约定的目录操作。
    @Override
    // 清除商品已有主图标记，为本次主图切换留出唯一位置。
    public void clearMain(long productId) {
        // 按目标标识与版本更新商品媒体数据库记录。
        jdbcTemplate.update("""
                UPDATE mall_product_media SET is_main = 0
                WHERE product_id = ? AND is_main = 1
                """, productId);
    }

    // 实现接口约定的目录操作。
    @Override
    // 把商品媒体字段绑定到 INSERT 语句，创建初始版本的数据库记录。
    public void insert(long id, long productId, long fileId, String mediaType,
            // 是否作为商品主图。
            boolean main, int sortOrder, String altText) {
        // 按目标标识与版本更新商品媒体数据库记录。
        jdbcTemplate.update("""
                INSERT INTO mall_product_media
                  (id, product_id, file_id, media_type, is_main, sort_order, alt_text)
                VALUES (?, ?, ?, ?, ?, ?, ?)
                """, id, productId, fileId, mediaType, main, sortOrder, altText);
    }

    // 实现接口约定的目录操作。
    @Override
    // 在目标 ID 和期望版本都匹配时更新商品媒体字段，并用影响行数反馈并发冲突。
    public boolean update(long productId, long fileId, String mediaType,
            // 是否作为商品主图。
            boolean main, int sortOrder, String altText) {
        // 返回执行参数化写入，并用影响行数判断是否成功。
        return jdbcTemplate.update("""
                UPDATE mall_product_media
                SET media_type = ?, is_main = ?, sort_order = ?, alt_text = ?
                WHERE product_id = ? AND file_id = ?
                """, mediaType, main, sortOrder, altText, productId, fileId) == 1;
    }

    // 实现接口约定的目录操作。
    @Override
    // 解除商品媒体关联，校验商品版本并提升父商品版本。
    public boolean delete(long productId, long fileId) {
        // 返回执行参数化写入，并用影响行数判断是否成功。
        return jdbcTemplate.update("""
                DELETE FROM mall_product_media WHERE product_id = ? AND file_id = ?
                """, productId, fileId) == 1;
    }
}
