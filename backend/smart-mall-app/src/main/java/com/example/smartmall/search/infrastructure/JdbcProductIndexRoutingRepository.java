// ES、SQL、Redis适配器和搜索执行配置所在包。
package com.example.smartmall.search.infrastructure;

// 引入ProductIndexRoute，用于商品索引当前活跃代际、向量维度、可选在建代际/任务及路由修订号。
import com.example.smartmall.search.domain.ProductIndexRoute;
// 引入ProductIndexRoutingRepository，用于商品索引路由读取及放弃尚未发布在建代际的SQL端口。
import com.example.smartmall.search.domain.ProductIndexRoutingRepository;
// 引入LocalDateTime，表达UTC业务时间、日期范围或持续时间。
import java.time.LocalDateTime;
// 引入可选结果，明确区分记录存在和缺失。
import java.util.Optional;
// 引入JdbcTemplate，通过参数化JDBC访问数据库。
import org.springframework.jdbc.core.JdbcTemplate;
// 引入Repository，把应用服务或适配器注册到Spring容器。
import org.springframework.stereotype.Repository;

// 注册为Spring存储适配器，封装ES或SQL访问。
@Repository
// 读取路由并校验在建任务绑定；放弃未发布新代时原子结束任务并解除路由绑定。
public class JdbcProductIndexRoutingRepository implements ProductIndexRoutingRepository {
    // 保存参数化SQL执行器，由当前对象后续步骤读取。
    private final JdbcTemplate jdbc;
    // 注入JdbcProductIndexRoutingRepository所需依赖；外部组件由Spring提供，测试可替换为受控实现。
    public JdbcProductIndexRoutingRepository(JdbcTemplate jdbc){this.jdbc=jdbc;}
    // 按当前索引命名空间与业务标识读取持久化记录，避免跨部署查阅任务。
    @Override public Optional<ProductIndexRoute> find(String namespace){
        // 返回本步骤结果：根据明确导购条件召回向量候选，并用当前目录事实复核资格。
        return jdbc.query("""
                SELECT s.active_generation,s.embedding_dimensions,s.revision,s.building_job_id,
                       j.target_generation,j.namespace AS job_namespace,j.status
                FROM ops_product_index_state s LEFT JOIN ops_product_index_rebuild j ON j.id=s.building_job_id
                WHERE s.namespace=?
                """,(r,n)->{
                    // 计算并保存当前已读取的重建任务快照，供当前步骤的后续校验或结果组装使用。
                    Long job=r.getObject("building_job_id",Long.class);
            // 初始化索引代际为null，后续仅在对应步骤得到确认后更新。
            Integer generation=null;
                    // 已提供当前已读取的重建任务快照时才执行该可选分支，不把缺省值当作有效条件。
                    if(job!=null){
                        // 按持久化状态判断当前阶段是否允许操作，防止越过任务生命周期约束。
                        if(!namespace.equals(r.getString("job_namespace")) || !java.util.Set.of("PENDING","BUILDING","READY","PUBLISHING").contains(r.getString("status")))throw new IllegalStateException("Product index routing state is inconsistent.");
                        // 计算并保存索引代际，供当前步骤的后续校验或结果组装使用。
                        generation=r.getInt("target_generation");
                    }
                    // 返回商品索引当前活跃代际、向量维度、可选在建代际/任务及路由修订号对象。
                    return new ProductIndexRoute(r.getInt("active_generation"),r.getInt("embedding_dimensions"),generation,job,r.getLong("revision"));
                // 按当前业务规则转换并收集候选，保持排名和窗口边界。
                },namespace).stream().findFirst();
    }
    // 仅对尚未发布的在建任务尝试终止并解除绑定，返回是否成功更新。
    @Override public boolean abandonUnpublishedBuilding(String namespace,long jobId,LocalDateTime now){
        // 返回本步骤结果：仅对尚未发布的在建任务尝试终止并解除绑定，返回是否成功更新。
        return jdbc.update("""
                UPDATE ops_product_index_state s JOIN ops_product_index_rebuild j ON j.id=s.building_job_id
                SET j.status='FAILED',j.error_code='BUILDING_INDEX_UNAVAILABLE',j.finished_at=?,j.updated_at=?,
                    j.lease_owner=NULL,j.lease_token=NULL,j.lease_until=NULL,j.heartbeat_at=NULL,
                    s.building_job_id=NULL,s.revision=s.revision+1,s.updated_at=?
                WHERE s.namespace=? AND j.namespace=? AND j.id=? AND j.status IN ('PENDING','BUILDING','READY')
                """,now,now,now,namespace,namespace,jobId)>0;
    }
}
