// 声明知识检索阈值与召回数量配置所在的 Java 包，限定该类型在模块中的分层位置。
package com.example.smartmall.admin.infrastructure;

// 引入 IdWorker：生成分布式业务主键或使用持久化工具。
import com.baomidou.mybatisplus.core.toolkit.IdWorker;
// 引入 KnowledgeRetrievalSettingsRepository：管理配置与审计模块提供的类型或工具。
import com.example.smartmall.admin.domain.KnowledgeRetrievalSettingsRepository;
// 引入 LocalDateTime：处理业务时间、时区及有效期。
import java.time.LocalDateTime;
// 引入 ZoneOffset：处理业务时间、时区及有效期。
import java.time.ZoneOffset;
// 引入 *：使用集合、可选值、编码及文本工具。
import java.util.*;
// 引入 JdbcTemplate：使用参数化 JDBC 查询与更新。
import org.springframework.jdbc.core.JdbcTemplate;
// 引入 Repository：将实现注册为 Spring 管理的组件。
import org.springframework.stereotype.Repository;

// 注册持久化适配器，并使用 Spring 的数据访问异常体系。
@Repository
// 知识检索阈值与召回数量配置：实现数据库、缓存或密码学等基础设施适配。
public class JdbcKnowledgeRetrievalSettingsRepository implements KnowledgeRetrievalSettingsRepository {
    // One public policy document and three exact legacy reference keys; never read arbitrary keys/value_cipher.
    // 约定 KEY：知识检索阈值与召回数量配置使用的固定参数，集中约束 KEY 的取值。
    private static final String KEY="rag.knowledge-retrieval-policy";
    // 约定 COLUMNS：知识检索阈值与召回数量配置使用的固定参数，集中约束 COLUMNS 的取值。
    private static final String COLUMNS="id,version_no,value_json,is_sensitive,status,effective_at";
    // 声明JDBC 数据库访问器依赖，由构造器注入后供业务使用。
    private final JdbcTemplate jdbc;
    // 通过构造器接收知识检索阈值与召回数量配置所需依赖，并保存供后续业务调用。
    public JdbcKnowledgeRetrievalSettingsRepository(JdbcTemplate jdbc){this.jdbc=jdbc;}
    // 实现接口或父类约定的方法，保持调用方使用统一契约。
    @Override public boolean mayManage(long actor) {
        // 查询用户、用户角色关联、角色、角色权限关联、权限；以有效用户、角色和权限关系作为实时授权依据，动态值通过参数绑定传入。
        return Boolean.TRUE.equals(jdbc.queryForObject("""
                SELECT EXISTS(SELECT 1 FROM sys_user u
                  JOIN sys_user_role ur ON ur.user_id=u.id
                  JOIN sys_role r ON r.id=ur.role_id AND r.status='ACTIVE' AND r.role_code='PLATFORM_ADMIN'
                  JOIN sys_role_permission rp ON rp.role_id=r.id
                  JOIN sys_permission p ON p.id=rp.permission_id AND p.permission_code='config:manage'
                  WHERE u.id=? AND u.status='ACTIVE' AND u.deleted_at IS NULL)
                """,Boolean.class,actor));
    }
    // 实现接口或父类约定的方法，保持调用方使用统一契约。
    @Override public Optional<Version> active() {
        // 返回按映射、过滤或排序规则处理后的集合。
        return jdbc.query("SELECT "+COLUMNS+" FROM sys_config WHERE config_key=? AND status='ACTIVE'",this::row,KEY).stream().findFirst();
    }
    // 实现接口或父类约定的方法，保持调用方使用统一契约。
    @Override public List<LegacyValue> legacy() {
        // 返回JDBC 数据库访问器经 query 处理得到的业务值。
        return jdbc.query("SELECT config_key,version_no,value_json,is_sensitive,status,effective_at FROM sys_config WHERE config_key IN ('rag.similarity_threshold','rag.bm25_top_k','rag.knn_top_k') AND status='ACTIVE' ORDER BY config_key",
                // 传入LegacyValue对象，对应上方调用或结果构造中的参数。
                (r,i)->{var at=r.getObject("effective_at",LocalDateTime.class);return new LegacyValue(r.getString("config_key"),r.getInt("version_no"),r.getString("value_json"),r.getBoolean("is_sensitive"),r.getString("status"),at==null?null:at.toInstant(ZoneOffset.UTC));});
    }
    // 实现接口或父类约定的方法，保持调用方使用统一契约。
    @Override public List<Version> history() {
        // 返回根据按当前业务参数计算或拼接得到的值选择当前表达式确定的业务值或当前表达式确定的业务值。
        return jdbc.query("SELECT "+COLUMNS+" FROM sys_config WHERE config_key=? AND status IN ('ACTIVE','RETIRED') ORDER BY version_no DESC LIMIT 20",this::row,KEY);
    }
    // 实现接口或父类约定的方法，保持调用方使用统一契约。
    @Override public boolean retire(int expected) {
        // 返回JDBC 数据库访问器经 update 处理得到的业务值。
        return jdbc.update("UPDATE sys_config SET status='RETIRED' WHERE config_key=? AND version_no=? AND status='ACTIVE'",KEY,expected)==1;
    }
    // 实现接口或父类约定的方法，保持调用方使用统一契约。
    @Override public int nextVersion() {
        // 取得JDBC 数据库访问器经 queryForObject 处理得到的业务值，保存为允许的最大长度或数值供后续使用。
        Long max=jdbc.queryForObject("SELECT COALESCE(MAX(version_no),0) FROM sys_config WHERE config_key=?",Long.class,KEY);
        // 返回根据允许的最大长度或数值为空选择按当前业务参数计算或拼接得到的值或按当前业务参数计算或拼接得到的值。
        return max==null || max>=Integer.MAX_VALUE ? -1 : max.intValue()+1;
    }
    // 实现接口或父类约定的方法，保持调用方使用统一契约。
    @Override public Version insert(int version,String json,long actor) {
        // 取得MyBatis-Plus 生成的唯一主键，保存为记录 ID供后续使用。
        long id=IdWorker.getId();
        // 向系统配置写入记录；动态值通过参数绑定传入。
        jdbc.update("INSERT INTO sys_config(id,config_key,version_no,value_json,is_sensitive,status,effective_at,created_by) VALUES (?,?,?,CAST(? AS JSON),0,'ACTIVE',UTC_TIMESTAMP(3),?)",id,KEY,version,json,actor);
        // 返回已确认非空的集合首条或末条记录。
        return jdbc.query("SELECT "+COLUMNS+" FROM sys_config WHERE id=? AND config_key=?",this::row,id,KEY).getFirst();
    }
    // 实现接口或父类约定的方法，保持调用方使用统一契约。
    @Override public void audit(long actor,String trace,long id,String before,String after) {
        // 向审计日志写入记录；动态值通过参数绑定传入。
        jdbc.update("""
                INSERT INTO sys_audit_log(id,trace_id,actor_user_id,actor_role_code,action_code,target_type,target_id,result_code,before_json,after_json)
                VALUES (?,? ,?,'PLATFORM_ADMIN','SYS_CONFIG_UPDATE','KNOWLEDGE_RETRIEVAL_SETTINGS',?,'SUCCESS',CAST(? AS JSON),CAST(? AS JSON))
                """,IdWorker.getId(),trace,actor,Long.toString(id),before,after);
    }
    // row。
    private Version row(java.sql.ResultSet r,int index)throws java.sql.SQLException {
        // 取得r经 getObject 处理得到的业务值，保存为at供后续使用。
        LocalDateTime at=r.getObject("effective_at",LocalDateTime.class);
        // 构造并返回Version对象，字段按下方实参组织。
        return new Version(r.getLong("id"),r.getInt("version_no"),r.getString("value_json"),r.getBoolean("is_sensitive"),r.getString("status"),at==null?null:at.toInstant(ZoneOffset.UTC));
    }
}
