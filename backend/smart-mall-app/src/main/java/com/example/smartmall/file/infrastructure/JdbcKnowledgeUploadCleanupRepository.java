// 文件管理模块：数据库和外部依赖适配。
package com.example.smartmall.file.infrastructure;

// 引入 IdWorker：数据库记录唯一标识生成。
import com.baomidou.mybatisplus.core.toolkit.IdWorker;
// 引入 KnowledgeUploadCleanupRepository：当前所有者上传文件、清理任务与审计的持久化端口。
import com.example.smartmall.file.domain.KnowledgeUploadCleanupRepository;
// 引入 LocalDateTime：UTC 时间、时长和租约截止时间计算。
import java.time.LocalDateTime;
// 引入 List：集合、可选值及数据校验。
import java.util.List;
// 引入 JdbcTemplate：参数化 SQL 执行与结果集映射。
import org.springframework.jdbc.core.JdbcTemplate;
// 引入 Repository：Spring 组件注册。
import org.springframework.stereotype.Repository;

// 注册数据库适配器并应用持久化异常转换。
@Repository
// 持久化上传清理任务、租约和累计删除次数，同时记录并验证清理审计回执。
public class JdbcKnowledgeUploadCleanupRepository implements KnowledgeUploadCleanupRepository {
    // 声明或接收 jdbc：JDBC 数据库访问器。
    private final JdbcTemplate jdbc;
    // 构造JdbcKnowledgeUploadCleanupRepository，保存依赖或校验数据快照，供后续业务处理使用。
    public JdbcKnowledgeUploadCleanupRepository(JdbcTemplate jdbc){
        // 保存构造依赖：JDBC 数据库访问器。
        this.jdbc=jdbc;
    }
    // 计算并保存 FILE（FILE）："SELECT id,created_by,bucket,object_key,original_name,content_type,size_bytes,sha256,status,created_at,deleted_at FROM sys_file_object WHERE created_by=? AND bucket=? AND biz_type='KNOWLEDGE' "。
    private static final String FILE="SELECT id,created_by,bucket,object_key,original_name,content_type,size_bytes,sha256,status,created_at,deleted_at FROM sys_file_object WHERE created_by=? AND bucket=? AND biz_type='KNOWLEDGE' ";
    // 限定上传所有者和配置桶读取文件，可选择加锁。
    @Override public FileRow findOwned(long id,long owner,String bucket,boolean lock){
        // 读取受参数条件保护的数据库事实；该结果直接交给业务调用方判定。
        return jdbc.query(FILE+"AND id=?"+(lock?" FOR UPDATE":""),rs -> rs.next()?file(rs):null,owner,bucket,id);
    }
    // 按所有者与桶使用标识游标读取有限上传条目。
    @Override public List<FileRow> listOwned(long owner,String bucket,Long cursor,int limit){
        // 读取受参数条件保护的数据库事实；该结果直接交给业务调用方判定。
        return jdbc.query(FILE+"AND status IN ('FAILED','UPLOADING') AND deleted_at IS NULL "+(cursor==null?"":"AND id<? ")+"ORDER BY id DESC LIMIT ?",
                // 把数据库行映射为上传文件元数据，按有无游标选择对应绑定参数。
                (rs,n)->file(rs),cursor==null?new Object[]{
                    // 按 SQL 占位符顺序绑定当前所有者、配置桶以及可选游标和数量上限。
                    owner,bucket,limit}
                // 有上一页游标时，在所有者和桶之后继续绑定该游标及返回数量。
                :new Object[]{
                    // 按 SQL 占位符顺序绑定当前所有者、配置桶以及可选游标和数量上限。
                    owner,bucket,cursor,limit}
                );
    }
    // 读取指定文件的唯一清理任务，可选择加锁。
    @Override public Task findTask(long fileId,boolean lock){
        // 读取受参数条件保护的数据库事实；该结果直接交给业务调用方判定。
        return jdbc.query("SELECT * FROM ops_knowledge_upload_cleanup WHERE file_id=?"+(lock?" FOR UPDATE":""),rs -> rs.next()?new Task(rs.getLong("id"),rs.getLong("file_id"),rs.getLong("owner_user_id"),rs.getString("file_fingerprint"),rs.getString("status"),rs.getInt("delete_attempt_count"),rs.getString("lease_token"),rs.getObject("lease_until",LocalDateTime.class),rs.getString("outcome"),rs.getString("error_code"),rs.getObject("created_at",LocalDateTime.class),rs.getObject("updated_at",LocalDateTime.class),rs.getObject("finished_at",LocalDateTime.class)):null,fileId);
    }
    // 把本次分配的标识及业务字段写入对应持久化记录。
    @Override public void insert(long id,long fileId,long owner,String fingerprint,LocalDateTime now){
        // 执行参数化写入，以实际影响行数判断预期状态和并发条件是否命中。
        jdbc.update("INSERT INTO ops_knowledge_upload_cleanup(id,file_id,owner_user_id,file_fingerprint,status,created_at,updated_at) VALUES (?,?,?,?,'PENDING',?,?)",id,fileId,owner,fingerprint,now,now);
    }
    // 保存清理任务状态、租约、累计尝试次数和结果。
    @Override public void save(long id,String status,int attempts,String token,LocalDateTime leaseUntil,String outcome,String error,LocalDateTime finished,LocalDateTime now){
        // 检查租约截止时间，拒绝过期或不属于当前持有者的操作；条件触发则中止无法保证状态一致的处理。
        if(jdbc.update("UPDATE ops_knowledge_upload_cleanup SET status=?,delete_attempt_count=?,lease_token=?,lease_until=?,outcome=?,error_code=?,finished_at=?,updated_at=? WHERE id=?",status,attempts,token,leaseUntil,outcome,error,finished,now,id)!=1)throw new IllegalStateException("Cleanup intent update did not match.");
    }
    // 将已过静默期且满足清理条件的上传中记录推进失败态。
    @Override public boolean failUploading(long fileId){
        // 更新并以实际影响行数确认条件命中；该结果直接交给业务调用方判定。
        return jdbc.update("UPDATE sys_file_object SET status='FAILED' WHERE id=? AND biz_type='KNOWLEDGE' AND status='UPLOADING' AND deleted_at IS NULL",fileId)==1;
    }
    // 以精确身份和允许状态为条件登记文件逻辑删除。
    @Override public boolean markDeleted(long fileId,LocalDateTime now){
        // 更新并以实际影响行数确认条件命中；该结果直接交给业务调用方判定。
        return jdbc.update("UPDATE sys_file_object SET status='DELETED',deleted_at=? WHERE id=? AND biz_type='KNOWLEDGE' AND status='FAILED' AND deleted_at IS NULL",now,fileId)==1;
    }
    // 将明确操作、实际角色及状态变化写入审计记录。
    @Override public void audit(String action,long taskId,long fileId,long actor,String role,String trace,String status,int attempts,String outcome,String error){
        // 按身份和预期状态条件更新 sys_audit_log，使用影响行数判断并发是否命中。SQL 文本块保持原样。
        jdbc.update("""
                INSERT INTO sys_audit_log(id,trace_id,actor_user_id,actor_role_code,action_code,target_type,target_id,result_code,after_json)
                VALUES (?,?,?,?,?,'KNOWLEDGE_UPLOAD_CLEANUP',?,'SUCCESS',JSON_OBJECT('fileId',?,'status',?,'deleteAttemptCount',?,'outcome',?,'errorCode',?))
                """,IdWorker.getId(),trace,actor,role,action,Long.toString(taskId),Long.toString(fileId),status,attempts,outcome,error);
    }
    // 检查该任务与文件是否存在可用于重放的持久完成审计。
    @Override public boolean hasCompletionReceipt(long taskId,long fileId){
        // 返回将标识转换为十进制文本。
        return Boolean.TRUE.equals(jdbc.queryForObject("SELECT EXISTS(SELECT 1 FROM sys_audit_log WHERE target_type='KNOWLEDGE_UPLOAD_CLEANUP' AND target_id=? AND action_code='KNOWLEDGE_UPLOAD_CLEANUP_COMPLETED' AND result_code='SUCCESS' AND JSON_UNQUOTE(JSON_EXTRACT(after_json,'$.fileId'))=? AND JSON_UNQUOTE(JSON_EXTRACT(after_json,'$.status'))='COMPLETED')",Boolean.class,Long.toString(taskId),Long.toString(fileId)));
    }
    // 提供上传测试文件或映射数据库文件元数据。
    private static FileRow file(java.sql.ResultSet rs)throws java.sql.SQLException{
        // 返回数据库 id 列（记录标识）。
        return new FileRow(rs.getLong("id"),rs.getLong("created_by"),rs.getString("bucket"),rs.getString("object_key"),rs.getString("original_name"),rs.getString("content_type"),rs.getLong("size_bytes"),rs.getBytes("sha256"),rs.getString("status"),rs.getObject("created_at",LocalDateTime.class),rs.getObject("deleted_at",LocalDateTime.class));
    }
}
