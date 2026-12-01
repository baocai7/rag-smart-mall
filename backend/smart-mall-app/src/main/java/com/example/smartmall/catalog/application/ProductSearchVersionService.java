// 商品目录模块的业务流程与应用服务包。
package com.example.smartmall.catalog.application;

// 引入商品持久化访问端口。
import com.example.smartmall.catalog.domain.ProductSearchVersionRepository;
// 引入Spring 应用服务注册注解。
import org.springframework.stereotype.Service;
// 引入事务传播方式。
import org.springframework.transaction.annotation.Propagation;
// 引入Spring 事务边界。
import org.springframework.transaction.annotation.Transactional;

/** Catalog owns its projection version. Callers must join the job confirmation transaction. */
// 注册为 Spring 应用服务，负责组合目录业务规则。
@Service
// 确认索引已经应用的商品版本，委托仓储阻止搜索版本超过商品版本或向后回退。
public class ProductSearchVersionService {
    // 目录数据访问端口。
    private final ProductSearchVersionRepository repository;

    // 注入商品处理所需的依赖，使服务、数据库访问与序列化职责保持明确。
    public ProductSearchVersionService(ProductSearchVersionRepository repository) {
        // 保存注入的目录数据访问端口。
        this.repository = repository;
    }

    // 必须加入调用方已有事务，确保搜索版本确认与索引任务确认一起提交；没有事务则拒绝执行。
    @Transactional(propagation = Propagation.MANDATORY)
    // 确认搜索索引已应用的版本，拒绝超前确认并保证已确认版本不会回退。
    public boolean acknowledge(long productId, long appliedVersion) {
        // 商品 ID 或确认版本不在支持范围内，拒绝搜索版本确认。
        if (productId <= 0 || appliedVersion < 0 || appliedVersion == Long.MAX_VALUE) {
            // 抛出错误：调用参数不满足此数据结构或操作的约束。
            throw new IllegalArgumentException("Product projection identity or version is invalid.");
        }
        // 确认搜索索引已应用的版本，拒绝超前确认并保证已确认版本不会回退。
        return repository.acknowledge(productId, appliedVersion);
    }
}
