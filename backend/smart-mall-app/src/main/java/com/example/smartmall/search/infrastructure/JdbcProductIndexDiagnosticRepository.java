// ES、SQL、Redis适配器和搜索执行配置所在包。
package com.example.smartmall.search.infrastructure;

// 引入ProductIndexDiagnosticRepository，用于诊断所需的SQL事实读取端口。
import com.example.smartmall.search.domain.ProductIndexDiagnosticRepository;
// 引入Timestamp，按JDBC类型读取/绑定SQL数据。
import java.sql.Timestamp;
// 引入LocalDateTime，表达UTC业务时间、日期范围或持续时间。
import java.time.LocalDateTime;
// 引入可选结果，明确区分记录存在和缺失。
import java.util.Optional;
// 引入JdbcTemplate，通过参数化JDBC访问数据库。
import org.springframework.jdbc.core.JdbcTemplate;
// 引入Repository，把应用服务或适配器注册到Spring容器。
import org.springframework.stereotype.Repository;
// 引入Propagation，声明事务传播、隔离级别或超时，划清SQL与远程调用边界。
import org.springframework.transaction.annotation.Propagation;
// 引入Transactional，声明事务传播、隔离级别或超时，划清SQL与远程调用边界。
import org.springframework.transaction.annotation.Transactional;

// 注册为Spring存储适配器，封装ES或SQL访问。
@Repository
// 要求调用方已经开启事务，使相关队列状态一起提交。
@Transactional(propagation = Propagation.MANDATORY)
// 以SQL读取商品诊断权限、业务/已确认投影版本及最近增量成功时间。
public class JdbcProductIndexDiagnosticRepository implements ProductIndexDiagnosticRepository {
    // 保存参数化SQL执行器，由当前对象后续步骤读取。
    private final JdbcTemplate jdbc;

    // 注入JdbcProductIndexDiagnosticRepository所需依赖；外部组件由Spring提供，测试可替换为受控实现。
    public JdbcProductIndexDiagnosticRepository(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    // 实现相应领域端口的约定，保持上层用例与具体存储适配分离。
    @Override
    // 从SQL核验当前用户具备商品索引诊断权限。
    public boolean mayRead(long actor) {
        // 返回本步骤结果：从SQL核验当前用户具备商品索引诊断权限。
        return Boolean.TRUE.equals(jdbc.queryForObject("""
                SELECT EXISTS(SELECT 1 FROM sys_user u
                  JOIN sys_user_role ur ON ur.user_id=u.id
                  JOIN sys_role r ON r.id=ur.role_id AND r.status='ACTIVE'
                  WHERE u.id=? AND u.status='ACTIVE' AND u.deleted_at IS NULL
                    AND r.role_code IN ('PRODUCT_OPERATOR','PLATFORM_ADMIN'))
                AND (SELECT COUNT(DISTINCT p.permission_code) FROM sys_user_role ur
                  JOIN sys_role r ON r.id=ur.role_id AND r.status='ACTIVE'
                  JOIN sys_role_permission rp ON rp.role_id=r.id
                  JOIN sys_permission p ON p.id=rp.permission_id
                  WHERE ur.user_id=? AND p.permission_code IN ('catalog:manage','index-job:manage'))=2
                """, Boolean.class, actor, actor));
    }

    // 实现相应领域端口的约定，保持上层用例与具体存储适配分离。
    @Override
    // 读取商品业务状态与版本事实，保留软删除标记用于诊断。
    public Optional<ProductState> product(long productId) {
        // 返回本步骤结果：读取商品业务状态与版本事实，保留软删除标记用于诊断。
        return jdbc.query("SELECT id,version,search_version,status,deleted_at FROM mall_product WHERE id=?",
                (r,n) -> new ProductState(r.getLong(1),r.getLong(2),r.getLong(3),r.getString(4),
                        // 按当前业务规则转换并收集候选，保持排名和窗口边界。
                        r.getTimestamp(5)!=null), productId).stream().findFirst();
    }

    // 实现相应领域端口的约定，保持上层用例与具体存储适配分离。
    @Override
    // 只统计商品增量索引任务的最近成功时间，不混用重建发布历史。
    public LocalDateTime lastIncrementalSuccessAt(long productId) {
        // The existing (product_id,status) index restricts this aggregate to one product's history.
        // Rebuild publication has a different history and is deliberately not called a sync timestamp here.
        // 执行参数化SQL并映射结果，外部条件通过占位符绑定，保持当前事务和业务范围。
        Timestamp value = jdbc.queryForObject("""
                SELECT MAX(finished_at) FROM ops_index_job
                WHERE product_id=? AND status='SUCCEEDED' AND job_type IN ('PRODUCT_UPSERT','PRODUCT_DELETE')
                """, Timestamp.class, productId);
        // 返回本步骤结果：只统计商品增量索引任务的最近成功时间，不混用重建发布历史。
        return value == null ? null : value.toLocalDateTime();
    }
}
