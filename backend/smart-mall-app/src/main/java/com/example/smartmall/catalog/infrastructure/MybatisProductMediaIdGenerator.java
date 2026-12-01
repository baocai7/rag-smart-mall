// 商品目录模块的数据库与缓存实现包。
package com.example.smartmall.catalog.infrastructure;

// 引入MyBatis-Plus 业务主键生成器。
import com.baomidou.mybatisplus.core.toolkit.IdWorker;
// 引入商品媒体主键分配端口。
import com.example.smartmall.catalog.domain.ProductMediaIdGenerator;
// 引入Spring 基础组件注册注解。
import org.springframework.stereotype.Component;

// 注册为 Spring 组件，供目录服务注入主键分配能力。
@Component
// 使用 MyBatis-Plus 生成商品媒体主键，隔离业务代码与具体 ID 分配实现。
public class MybatisProductMediaIdGenerator implements ProductMediaIdGenerator {

    // 实现接口约定的目录操作。
    @Override
    // 使用 MyBatis-Plus 的 ID 生成器分配业务主键。
    public long nextId() {
        // 返回由 MyBatis-Plus 分配的新业务主键。
        return IdWorker.getId();
    }
}
