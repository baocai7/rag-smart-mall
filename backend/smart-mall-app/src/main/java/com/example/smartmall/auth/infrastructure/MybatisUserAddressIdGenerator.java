// 声明收货地址主键所在的 Java 包，限定该类型在模块中的分层位置。
package com.example.smartmall.auth.infrastructure;

// 引入 IdWorker：生成分布式业务主键或使用持久化工具。
import com.baomidou.mybatisplus.core.toolkit.IdWorker;
// 引入 UserAddressIdGenerator：认证、用户和权限模块提供的类型或工具。
import com.example.smartmall.auth.domain.UserAddressIdGenerator;
// 引入 Component：将实现注册为 Spring 管理的组件。
import org.springframework.stereotype.Component;

// 注册可注入的基础设施或后台任务组件。
@Component
// 收货地址主键：实现数据库、缓存或密码学等基础设施适配。
public class MybatisUserAddressIdGenerator implements UserAddressIdGenerator {

    // 实现接口或父类约定的方法，保持调用方使用统一契约。
    @Override
    // 生成业务记录使用的唯一主键。
    public long nextId() {
        // 返回MyBatis-Plus 生成的唯一主键。
        return IdWorker.getId();
    }
}
