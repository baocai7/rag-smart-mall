// 文件管理模块：数据库和外部依赖适配。
package com.example.smartmall.file.infrastructure;

// 引入 FileObjectWriteRepository：文件上传、激活、失败与逻辑删除元数据写入端口。
import com.example.smartmall.file.domain.FileObjectWriteRepository;
// 引入 JdbcTemplate：参数化 SQL 执行与结果集映射。
import org.springframework.jdbc.core.JdbcTemplate;
// 引入 Repository：Spring 组件注册。
import org.springframework.stereotype.Repository;

// 注册数据库适配器并应用持久化异常转换。
@Repository
// 通过参数化 SQL 实现FileObject的持久化访问契约。
public class JdbcFileObjectWriteRepository implements FileObjectWriteRepository {

    // 声明或接收 jdbcTemplate：测试或生产 JDBC 访问器。
    private final JdbcTemplate jdbcTemplate;

    // 构造JdbcFileObjectWriteRepository，保存依赖或校验数据快照，供后续业务处理使用。
    public JdbcFileObjectWriteRepository(JdbcTemplate jdbcTemplate) {
        // 保存构造依赖：测试或生产 JDBC 访问器。
        this.jdbcTemplate = jdbcTemplate;
    }

    // 实现或覆盖接口约定，保持调用方契约一致。
    @Override
    // 插入尚未激活的文件元数据及上传者信息。
    public void insertUploading(long id, String bucket, String objectKey, String originalName,
            // 声明或接收 contentType：文件 MIME 类型；sizeBytes：文件字节数；sha256：文件内容 SHA-256 摘要；actorUserId：本次操作用户标识。
            String contentType, long sizeBytes, byte[] sha256, long actorUserId) {
        // 插入尚未激活的文件元数据及上传者信息。
        insertUploading(id, bucket, objectKey, originalName, contentType, sizeBytes, sha256,
                // 为当前构造或调用提供本次操作用户标识。
                "PRODUCT_MEDIA", actorUserId);
    }

    // 实现或覆盖接口约定，保持调用方契约一致。
    @Override
    // 插入尚未激活的文件元数据及上传者信息。
    public void insertUploading(long id, String bucket, String objectKey, String originalName,
            // 声明或接收 contentType：文件 MIME 类型；sizeBytes：文件字节数；sha256：文件内容 SHA-256 摘要；bizType：文件业务类型；actorUserId：本次操作用户标识。
            String contentType, long sizeBytes, byte[] sha256, String bizType, long actorUserId) {
        // 按身份和预期状态条件更新 sys_file_object，使用影响行数判断并发是否命中。SQL 文本块保持原样。
        jdbcTemplate.update("""
                INSERT INTO sys_file_object
                  (id, bucket, object_key, original_name, content_type, size_bytes,
                   sha256, biz_type, status, created_by)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, 'UPLOADING', ?)
                """, id, bucket, objectKey, originalName, contentType, sizeBytes, sha256,
                // 声明或接收 actorUserId：本次操作用户标识。
                bizType, actorUserId);
    }

    // 实现或覆盖接口约定，保持调用方契约一致。
    @Override
    // 以预期上传状态为条件将文件激活，返回更新是否命中。
    public boolean markActive(long id) {
        // 按身份和预期状态条件更新 sys_file_object，使用影响行数判断并发是否命中；结合逻辑删除状态限制可见性。SQL 文本块保持原样。
        return jdbcTemplate.update("""
                UPDATE sys_file_object SET status = 'ACTIVE'
                WHERE id = ? AND status = 'UPLOADING' AND deleted_at IS NULL
                """, id) == 1;
    }

    // 实现或覆盖接口约定，保持调用方契约一致。
    @Override
    // 以允许的当前状态为条件标记文件失败。
    public boolean markFailed(long id) {
        // 按身份和预期状态条件更新 sys_file_object，使用影响行数判断并发是否命中；结合逻辑删除状态限制可见性。SQL 文本块保持原样。
        return jdbcTemplate.update("""
                UPDATE sys_file_object SET status = 'FAILED'
                WHERE id = ? AND status = 'UPLOADING' AND deleted_at IS NULL
                """, id) == 1;
    }

    // 实现或覆盖接口约定，保持调用方契约一致。
    @Override
    // 以精确身份和允许状态为条件登记文件逻辑删除。
    public boolean markDeleted(long id) {
        // 按身份和预期状态条件更新 sys_file_object，使用影响行数判断并发是否命中；结合逻辑删除状态限制可见性。SQL 文本块保持原样。
        return jdbcTemplate.update("""
                UPDATE sys_file_object SET status='DELETED', deleted_at=CURRENT_TIMESTAMP(3)
                 WHERE id=? AND status='ACTIVE' AND deleted_at IS NULL
                """, id) == 1;
    }
}
