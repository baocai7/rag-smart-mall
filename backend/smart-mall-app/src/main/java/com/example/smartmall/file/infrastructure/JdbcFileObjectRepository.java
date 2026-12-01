// 文件管理模块：数据库和外部依赖适配。
package com.example.smartmall.file.infrastructure;

// 引入 FileObjectRepository：按前后台业务可见性读取商品媒体位置的端口。
import com.example.smartmall.file.domain.FileObjectRepository;
// 引入 PublicFileObject：符合业务访问条件的文件存储桶与对象路径。
import com.example.smartmall.file.domain.PublicFileObject;
// 引入 List：集合、可选值及数据校验。
import java.util.List;
// 引入 Optional：集合、可选值及数据校验。
import java.util.Optional;
// 引入 JdbcTemplate：参数化 SQL 执行与结果集映射。
import org.springframework.jdbc.core.JdbcTemplate;
// 引入 Repository：Spring 组件注册。
import org.springframework.stereotype.Repository;

// 注册数据库适配器并应用持久化异常转换。
@Repository
// 按公开在售商品或后台管理范围筛选有效商品媒体，避免暴露无引用或已删除文件。
public class JdbcFileObjectRepository implements FileObjectRepository {

    // 声明或接收 jdbcTemplate：测试或生产 JDBC 访问器。
    private final JdbcTemplate jdbcTemplate;

    // 构造JdbcFileObjectRepository，保存依赖或校验数据快照，供后续业务处理使用。
    public JdbcFileObjectRepository(JdbcTemplate jdbcTemplate) {
        // 保存构造依赖：测试或生产 JDBC 访问器。
        this.jdbcTemplate = jdbcTemplate;
    }

    // 实现或覆盖接口约定，保持调用方契约一致。
    @Override
    // 读取被未删除在售商品引用的有效商品媒体。
    public Optional<PublicFileObject> findPublicProductMedia(long fileId) {
        // 从 sys_file_object、mall_product_media、mall_product 查询当前业务事实，使用占位符限定目标范围；结合逻辑删除状态限制可见性。SQL 文本块保持原样。
        List<PublicFileObject> rows = jdbcTemplate.query("""
                SELECT f.id, f.bucket, f.object_key
                FROM sys_file_object f
                WHERE f.id = ?
                  AND f.biz_type = 'PRODUCT_MEDIA'
                  AND f.status = 'ACTIVE'
                  AND f.deleted_at IS NULL
                  AND EXISTS (
                    SELECT 1
                    FROM mall_product_media pm
                    JOIN mall_product p ON p.id = pm.product_id
                    WHERE pm.file_id = f.id
                      AND p.status = 'ON_SALE'
                      AND p.deleted_at IS NULL
                  )
                """, (resultSet, rowNumber) -> new PublicFileObject(
                // 从 JDBC 结果集读取指定列值并保留所需 Java 类型，供领域快照映射使用。
                resultSet.getLong("id"),
                // 从 JDBC 结果集读取指定列值并保留所需 Java 类型，供领域快照映射使用。
                resultSet.getString("bucket"),
                // 从 JDBC 结果集读取指定列值并保留所需 Java 类型，供领域快照映射使用。
                resultSet.getString("object_key")), fileId);
        // 返回空内容检查（rows.isEmpty() ? Optional.empty() : Optional.of(rows.getFirst())）。
        return rows.isEmpty() ? Optional.empty() : Optional.of(rows.getFirst());
    }

    // 实现或覆盖接口约定，保持调用方契约一致。
    @Override
    // 读取被未删除商品引用且可供后台管理的有效媒体。
    public Optional<PublicFileObject> findManagedProductMedia(long fileId) {
        // 从 sys_file_object、mall_product_media、mall_product 查询当前业务事实，使用占位符限定目标范围；结合逻辑删除状态限制可见性。SQL 文本块保持原样。
        List<PublicFileObject> rows = jdbcTemplate.query("""
                SELECT f.id, f.bucket, f.object_key
                FROM sys_file_object f
                WHERE f.id = ?
                  AND f.biz_type = 'PRODUCT_MEDIA'
                  AND f.status = 'ACTIVE'
                  AND f.deleted_at IS NULL
                  AND EXISTS (
                    SELECT 1
                    FROM mall_product_media pm
                    JOIN mall_product p ON p.id = pm.product_id
                    WHERE pm.file_id = f.id AND p.deleted_at IS NULL
                  )
                """, (resultSet, rowNumber) -> new PublicFileObject(
                // 从 JDBC 结果集读取指定列值并保留所需 Java 类型，供领域快照映射使用。
                resultSet.getLong("id"),
                // 从 JDBC 结果集读取指定列值并保留所需 Java 类型，供领域快照映射使用。
                resultSet.getString("bucket"),
                // 从 JDBC 结果集读取指定列值并保留所需 Java 类型，供领域快照映射使用。
                resultSet.getString("object_key")), fileId);
        // 返回空内容检查（rows.isEmpty() ? Optional.empty() : Optional.of(rows.getFirst())）。
        return rows.isEmpty() ? Optional.empty() : Optional.of(rows.getFirst());
    }
}
