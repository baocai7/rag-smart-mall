// 商品目录模块的业务流程与应用服务包。
package com.example.smartmall.catalog.application;

// 引入品牌持久化访问端口。
import com.example.smartmall.catalog.domain.BrandRepository;
// 引入有序列表。
import java.util.List;
// 引入Spring 应用服务注册注解。
import org.springframework.stereotype.Service;
// 引入Spring 事务边界。
import org.springframework.transaction.annotation.Transactional;

// 注册为 Spring 应用服务，负责组合目录业务规则。
@Service
// 为公开目录提供可用品牌名称，并对名称进行去重。
public class BrandDirectoryService {

    // 目录数据访问端口。
    private final BrandRepository repository;

    // 注入品牌处理所需的依赖，使服务、数据库访问与序列化职责保持明确。
    public BrandDirectoryService(BrandRepository repository) {
        // 保存注入的目录数据访问端口。
        this.repository = repository;
    }

    // 使用只读事务，由 Spring 管理提交与回滚。
    @Transactional(readOnly = true)
    // 读取可公开使用的品牌名称，并去除重复名称。
    public List<String> listAvailableNames() {
        // 返回把已转换的元素收集为结果列表。
        return repository.findPublicNames().stream().distinct().toList();
    }
}
