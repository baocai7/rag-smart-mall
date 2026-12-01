// 文件管理模块：数据库和外部依赖适配。
package com.example.smartmall.file.infrastructure;

// 引入 KnowledgeUploadFileRepository：知识上传文件状态及跨业务引用检查端口。
import com.example.smartmall.file.domain.KnowledgeUploadFileRepository;
// 引入 JdbcTemplate：参数化 SQL 执行与结果集映射。
import org.springframework.jdbc.core.JdbcTemplate;
// 引入 Repository：Spring 组件注册。
import org.springframework.stereotype.Repository;

// 注册数据库适配器并应用持久化异常转换。
@Repository
// 通过参数化 SQL 实现KnowledgeUploadFile的持久化访问契约。
public class JdbcKnowledgeUploadFileRepository implements KnowledgeUploadFileRepository {
    // 声明或接收 jdbc：JDBC 数据库访问器。
    private final JdbcTemplate jdbc;
    // 构造JdbcKnowledgeUploadFileRepository，保存依赖或校验数据快照，供后续业务处理使用。
    public JdbcKnowledgeUploadFileRepository(JdbcTemplate jdbc){
        // 保存构造依赖：JDBC 数据库访问器。
        this.jdbc=jdbc;
    }
    // 读取知识上传文件状态，可选择对记录加行锁。
    @Override public State find(long fileId,boolean lock){
        // 从 sys_file_object 查询当前业务事实，使用占位符限定目标范围；结合逻辑删除状态限制可见性。SQL 文本块保持原样。
        return jdbc.query("""
                SELECT id,created_by,bucket,object_key,original_name,content_type,size_bytes,sha256,status,biz_type,deleted_at
                  FROM sys_file_object WHERE id=?
                """+(lock ? " FOR UPDATE" : ""),rs -> rs.next() ? new State(rs.getLong("id"),rs.getLong("created_by"),
                // 从 JDBC 结果集读取指定列值并保留所需 Java 类型，供领域快照映射使用。
                rs.getString("bucket"),rs.getString("object_key"),rs.getString("original_name"),rs.getString("content_type"),
                // 从 JDBC 结果集读取指定列值并保留所需 Java 类型，供领域快照映射使用。
                rs.getLong("size_bytes"),rs.getBytes("sha256"),rs.getString("status"),rs.getString("biz_type"),rs.getTimestamp("deleted_at")!=null) : null,fileId);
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
    // 以预期上传状态为条件将文件激活，返回更新是否命中。
    @Override public boolean markActive(long id){
        // 更新并以实际影响行数确认条件命中；该结果直接交给业务调用方判定。
        return jdbc.update("UPDATE sys_file_object SET status='ACTIVE' WHERE id=? AND biz_type='KNOWLEDGE' AND status='UPLOADING' AND deleted_at IS NULL",id)==1;
    }
    // 以允许的当前状态为条件标记文件失败。
    @Override public boolean markFailed(long id){
        // 更新并以实际影响行数确认条件命中；该结果直接交给业务调用方判定。
        return jdbc.update("UPDATE sys_file_object SET status='FAILED' WHERE id=? AND biz_type='KNOWLEDGE' AND status='UPLOADING' AND deleted_at IS NULL",id)==1;
    }
}
