// 商品目录模块的领域数据及访问契约包。
package com.example.smartmall.catalog.domain;

// 定义商品媒体主键生成端口，由基础设施层实现具体分配策略。
public interface ProductMediaIdGenerator {

    // 使用 MyBatis-Plus 的 ID 生成器分配业务主键。
    long nextId();
}
