// 文件管理模块：数据库和外部依赖适配。
package com.example.smartmall.file.infrastructure;

// 引入 FailedProductMediaRepository：失败商品媒体的所有权、引用及状态检查端口。
import com.example.smartmall.file.domain.FailedProductMediaRepository;
// 引入 ZoneOffset：UTC 时间、时长和租约截止时间计算。
import java.time.ZoneOffset;
// 引入 Optional：集合、可选值及数据校验。
import java.util.Optional;
// 引入 JdbcTemplate：参数化 SQL 执行与结果集映射。
import org.springframework.jdbc.core.JdbcTemplate;
// 引入 Repository：Spring 组件注册。
import org.springframework.stereotype.Repository;

// 注册数据库适配器并应用持久化异常转换。
@Repository
// 限定当前创建者和配置桶查询失败媒体，检查跨业务引用并对精确失败记录执行条件删除标记。
public class JdbcFailedProductMediaRepository implements FailedProductMediaRepository {
    // 声明或接收 jdbc：JDBC 数据库访问器。
    private final JdbcTemplate jdbc;
    // 构造JdbcFailedProductMediaRepository，保存依赖或校验数据快照，供后续业务处理使用。
    public JdbcFailedProductMediaRepository(JdbcTemplate jdbc){
        // 保存构造依赖：JDBC 数据库访问器。
        this.jdbc=jdbc;
    }

    // 只筛选指定创建者、指定桶、商品媒体类型且未删除的失败记录。
    private static final String OWNED_FAILED="created_by=? AND bucket=? AND biz_type='PRODUCT_MEDIA' AND status='FAILED' AND deleted_at IS NULL";
    // 统计指定创建者与桶中的未删除失败商品媒体。
    @Override public long countOwnedFailed(long creator,String bucket){
        // 读取受参数条件保护的数据库事实；该结果直接交给业务调用方判定。
        return jdbc.queryForObject("SELECT COUNT(*) FROM sys_file_object WHERE "+OWNED_FAILED,Long.class,creator,bucket);
    }
    // 按创建时间和标识倒序分页读取当前所有者失败媒体元数据。
    @Override public java.util.List<FailedSummary> findOwnedFailed(long creator,String bucket,int page,int size){
        // 读取受参数条件保护的数据库事实；该结果直接交给业务调用方判定。
        return jdbc.query("SELECT id,created_at,size_bytes,content_type FROM sys_file_object WHERE "+OWNED_FAILED+
                // 从 JDBC 结果集读取指定列值并保留所需 Java 类型，供领域快照映射使用。
                " ORDER BY created_at DESC,id DESC LIMIT ? OFFSET ?",(r,n)->new FailedSummary(r.getLong("id"),
                // 从 JDBC 结果集读取指定列值并保留所需 Java 类型，供领域快照映射使用。
                r.getObject("created_at",java.time.LocalDateTime.class).toInstant(ZoneOffset.UTC),r.getLong("size_bytes"),r.getString("content_type")),creator,bucket,size,(page-1)*size);
    }
    // 从当前有效用户、角色和权限关联检查商品管理授权。
    @Override public boolean canManageCatalog(long actorId){
        // 从 sys_user、sys_user_role、sys_role、sys_role_permission 查询当前业务事实，使用占位符限定目标范围；结合逻辑删除状态限制可见性。SQL 文本块保持原样。
        return Boolean.TRUE.equals(jdbc.queryForObject("""
                SELECT EXISTS(SELECT 1 FROM sys_user u
                    JOIN sys_user_role ur ON ur.user_id=u.id
                    JOIN sys_role r ON r.id=ur.role_id AND r.status='ACTIVE'
                    JOIN sys_role_permission rp ON rp.role_id=r.id
                    JOIN sys_permission p ON p.id=rp.permission_id AND p.permission_code='catalog:manage'
                    WHERE u.id=? AND u.status='ACTIVE' AND u.deleted_at IS NULL)
                """,Boolean.class,actorId));
    }
    // 只返回指定创建者在配置桶内的商品媒体对象路径。
    @Override public Optional<String> findOwnedKey(long id,long creator,String bucket){
        // 从 sys_file_object 查询当前业务事实，使用占位符限定目标范围。SQL 文本块保持原样。
        return jdbc.query("""
                SELECT object_key FROM sys_file_object
                 WHERE id=? AND created_by=? AND bucket=? AND biz_type='PRODUCT_MEDIA'
                """,(r,n)->r.getString("object_key"),id,creator,bucket).stream().findFirst();
    }
    // 按文件身份限定并加行锁读取待恢复媒体。
    @Override public Optional<Candidate> lock(long id,long creator,String bucket){
        // 从 sys_file_object 查询当前业务事实，使用占位符限定目标范围；此次 SELECT 仅读取并加行锁，不修改数据，锁保护后续状态变更，结合逻辑删除状态限制可见性。SQL 文本块保持原样。
        return jdbc.query("""
                SELECT id,created_by,bucket,object_key,status,created_at,deleted_at FROM sys_file_object
                WHERE id=? AND created_by=? AND bucket=? AND biz_type='PRODUCT_MEDIA' FOR UPDATE
                """,(r,n)->new Candidate(r.getLong("id"),r.getLong("created_by"),r.getString("bucket"),
                // 从 JDBC 结果集读取指定列值并保留所需 Java 类型，供领域快照映射使用。
                r.getString("object_key"),r.getString("status"),r.getObject("created_at",java.time.LocalDateTime.class).toInstant(ZoneOffset.UTC),r.getTimestamp("deleted_at")!=null),id,creator,bucket).stream().findFirst();
    }
    // 检查文件标识或对象路径是否已被任一业务引用，存在引用时禁止清理。
    @Override public boolean hasReferences(long id,String key){
        // 从 sys_user、mall_brand、mall_product_media、mall_after_sale_attachment 查询当前业务事实，使用占位符限定目标范围。SQL 文本块保持原样。
        return Boolean.TRUE.equals(jdbc.queryForObject("""
                SELECT EXISTS(SELECT 1 FROM sys_user WHERE avatar_file_id=?)
                    OR EXISTS(SELECT 1 FROM mall_brand WHERE logo_file_id=?)
                    OR EXISTS(SELECT 1 FROM mall_product_media WHERE file_id=?)
                    OR EXISTS(SELECT 1 FROM mall_after_sale_attachment WHERE file_id=?)
                    OR EXISTS(SELECT 1 FROM mall_review_media WHERE file_id=?)
                    OR EXISTS(SELECT 1 FROM ai_knowledge_version WHERE file_id=?)
                    OR EXISTS(SELECT 1 FROM ops_maintenance_job WHERE result_file_id=?)
                    OR EXISTS(SELECT 1 FROM mall_order_item WHERE image_object_key_snapshot=?)
                """,Boolean.class,id,id,id,id,id,id,id,key));
    }
    // 以精确身份和允许状态为条件登记文件逻辑删除。
    @Override public boolean markDeleted(Candidate file){
        // 按身份和预期状态条件更新 sys_file_object，使用影响行数判断并发是否命中；结合逻辑删除状态限制可见性。SQL 文本块保持原样。
        return jdbc.update("""
                UPDATE sys_file_object SET status='DELETED',deleted_at=UTC_TIMESTAMP(3)
                 WHERE id=? AND created_by=? AND bucket=? AND object_key=? AND biz_type='PRODUCT_MEDIA'
                   AND status='FAILED' AND deleted_at IS NULL
                """,file.id(),file.creatorId(),file.bucket(),file.objectKey())==1;
    }
}
