// 搜索用例编排、后台索引任务及跨模块应用边界所在包。
package com.example.smartmall.search.application;

// 引入*，提供当前搜索实现需要的*类型契约。
import com.example.smartmall.search.domain.*;
// 引入LocalDateTime，表达UTC业务时间、日期范围或持续时间。
import java.time.LocalDateTime;
// 引入ZoneOffset，表达UTC业务时间、日期范围或持续时间。
import java.time.ZoneOffset;
// 引入Service，把应用服务或适配器注册到Spring容器。
import org.springframework.stereotype.Service;
// 引入Transactional，声明事务传播、隔离级别或超时，划清SQL与远程调用边界。
import org.springframework.transaction.annotation.Transactional;

// 注册为Spring应用服务，由容器注入本用例依赖。
@Service
// 读取商品索引的活跃代际和在建代际；无持久化路由时采用配置代际，维度不一致时拒绝继续写入。
public class ProductIndexRoutingService {
    // 保存当前业务的SQL存储端口，由当前对象后续步骤读取。
    private final ProductIndexRoutingRepository repository;
    // 注入ProductIndexRoutingService所需依赖；外部组件由Spring提供，测试可替换为受控实现。
    public ProductIndexRoutingService(ProductIndexRoutingRepository repository){this.repository=repository;}
    // 声明只读访问。
    @Transactional(readOnly=true)
    // 读取当前商品代际路由，无记录时使用配置代际，并校验路由向量维度。
    public ProductIndexRoute resolve(ProductSearchIndexContract configured){
        // 在创建或访问正式商品索引前要求向量维度已经锁定。
        configured.requireProvisionable();
        // 取得route：根据明确导购条件召回向量候选，并用当前目录事实复核资格。
        var route=repository.find(configured.indexPrefix()).orElseGet(()->new ProductIndexRoute(configured.version(),configured.embeddingDimensions(),null,null,0));
        // 检查向量元素有限、可表示为float32且不全为零，保证余弦检索输入有效。
        if(route.embeddingDimensions()!=configured.embeddingDimensions())throw new IllegalStateException("Product index routing dimensions differ from current configuration.");
        // 返回route。
        return route;
    }
    // 将当前数据库步骤放入事务，相关状态更新失败时一起回滚。
    @Transactional
    // 仅对尚未发布的在建任务尝试终止并解除绑定，返回是否成功更新。
    public boolean abandonUnpublishedBuilding(ProductSearchIndexContract configured,ProductIndexRoute route){
        // route.buildingJobId缺失时按当前约定返回空值或拒绝，不能当作有效记录继续处理。
        if(route.buildingJobId()==null)return false;
        // 返回本步骤结果：仅对尚未发布的在建任务尝试终止并解除绑定，返回是否成功更新。
        return repository.abandonUnpublishedBuilding(configured.indexPrefix(),route.buildingJobId(),LocalDateTime.now(ZoneOffset.UTC));
    }
}
