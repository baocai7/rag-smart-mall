// 本文件属于履约模块的数据库和 Redis 等外部适配包。
package com.example.smartmall.fulfillment.infrastructure;

// 引入 IdWorker，供本文件的业务数据访问或测试协作使用。
import com.baomidou.mybatisplus.core.toolkit.IdWorker;
// 引入 FulfillmentIdGenerator，用于为履约持久化记录提供全局编号的端口。
import com.example.smartmall.fulfillment.domain.FulfillmentIdGenerator;
// 引入 Component，供本文件的业务数据访问或测试协作使用。
import org.springframework.stereotype.Component;

// 将该任务组件注册到 Spring 容器。
@Component
// 复用 MyBatis-Plus 编号生成器为履约业务分配记录编号。
public class MybatisFulfillmentIdGenerator implements FulfillmentIdGenerator {

    // 实现父接口契约或替换记录的默认方法。
    @Override
    // 生成新的业务记录编号。
    public long nextId() {
        // 复用 MyBatis-Plus 的 ID 生成器，为当前业务记录生成编号。
        return IdWorker.getId();
    }
}
